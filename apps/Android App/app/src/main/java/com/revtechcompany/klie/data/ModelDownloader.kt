package com.revtechcompany.klie.data

import android.app.ActivityManager
import android.content.Context
import android.os.StatFs
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Real on-device model downloader (HuggingFace, public repos — no login).
 *
 * RAM rule: <= 6 GB -> Gemma 4 E2B GPU .litertlm (~2.01 GB);
 * >= 6 GB -> Gemma 4 E4B GPU .litertlm (~2.97 GB). Official
 * litert-community builds (LiteRT-LM, GPU backend with CPU fallback).
 *
 * Resume accounting lives in a sidecar (*.part.json), NOT in the part file's
 * length: the part file is pre-allocated sparse, so its length always reads
 * full size and can never be used as progress. A download only counts as
 * complete when every byte is accounted in the sidecar.
 */
/** Total device RAM in GB — top-level so every layer can use it. */
fun Context.deviceRamGb(): Double {
    val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val info = ActivityManager.MemoryInfo()
    am.getMemoryInfo(info)
    return info.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
}

object ModelDownloader {

    /** R2 mirror (Cloudflare, no egress fees, unthrottled). Owner setup:
     *  bucket `klie-models` + custom domain models.revtechcompany.com.
     *  Currently unused: all downloads go HF-only until the mirror is
     *  deployed (see [download]). */
    const val R2_BASE = "https://pub-c1cbc8590abc48a6b6e6eef7bccbe8f8.r2.dev"

    data class ModelSpec(val repo: String, val file: String, val bytes: Long, val mirror: String)

    val E2B = ModelSpec(
        repo = "litert-community/gemma-4-E2B-it-litert-lm",
        file = "gemma-4-E2B-it.litertlm",
        bytes = 2_588_147_712L,
        mirror = "$R2_BASE/gemma-4-E2B-it.litertlm"
    )
    val E4B = ModelSpec(
        repo = "litert-community/gemma-4-E4B-it-litert-lm",
        file = "gemma-4-E4B-it.litertlm",
        bytes = 3_659_530_240L,
        mirror = "$R2_BASE/gemma-4-E4B-it.litertlm"
    )

    /**
     * Main on-device chat GGUF for the llama.cpp runtime (LlamaEngine):
     * Qwen2.5-3B RP i1 Q4_K_M (~2.1 GB, mradermacher imatrix quant).
     * 3B roleplay-tuned — replaces the 5B Gemma 4 E2B: much better
     * character roleplay at a size that also fits 4 GB phones.
     * Text-only path: vision/audio inputs are never sent to this engine.
     *
     * Size verified via HF resolve HEAD (Content-Length 2104934784).
     */
    val GGUF_RT1_NANO_3B = ModelSpec(
        repo = "revtech/RT1-Nano-3B-GGUF",
        file = "RT1-Nano-3B-Q4_K_M.gguf",
        bytes = 2_146_532_128L,
        mirror = "$R2_BASE/RT1-Nano-3B-Q4_K_M.gguf"
    )

    val GGUF_QWEN_RP = ModelSpec(
        repo = "mradermacher/Qwen-2.5-3b-RP-i1-GGUF",
        file = "Qwen-2.5-3b-RP.i1-Q4_K_M.gguf",
        bytes = 2_104_934_784L,
        mirror = "$R2_BASE/Qwen-2.5-3b-RP.i1-Q4_K_M.gguf"
    )

    val GGUF_NANO_1B = ModelSpec(
        repo = "SicariusSicariiStuff/Nano_Imp_1B_GGUF",
        file = "SicariusSicariiStuff_Nano_Imp_1B-Q4_K_M.gguf",
        bytes = 955_441_440L,
        mirror = "$R2_BASE/SicariusSicariiStuff_Nano_Imp_1B-Q4_K_M.gguf"
    )

    /** All live llama.cpp GGUF tiers (oldest-first for sweeps). */
    val ALL_GGUF = listOf(GGUF_RT1_NANO_3B, GGUF_NANO_1B, GGUF_QWEN_RP)

    /**
     * llama.cpp model for this device: RT1-Nano-3B-Q4_K_M bundled in assets.
     */
    fun ggufSpecForRam(ramGb: Double): ModelSpec = GGUF_RT1_NANO_3B

    /**
     * Context window per GGUF tier: 4096 tokens for RT1-Nano-3B.
     */
    fun ggufCtxFor(spec: ModelSpec): Int = 4096

    /**
     * Minimum free RAM to attempt a load.
     */
    fun ggufMinFreeBytes(spec: ModelSpec): Long = 500_000_000L

    // R2 is unthrottled: 2 workers minimize Class B (GET/HEAD) operations while saturating bandwidth.
    private const val WORKERS = 2

    fun specForRam(ramGb: Double): ModelSpec = if (ramGb >= 6.0) E4B else E2B

    fun modelFile(context: Context, spec: ModelSpec): File =
        File(File(context.filesDir, "models"), spec.file)

    fun isComplete(context: Context, spec: ModelSpec): Boolean {
        val dir = File(context.filesDir, "models")
        val f = File(dir, spec.file)
        if (f.exists() && f.length() > 0) return true

        // Check if bundled in APK assets and extract if needed
        try {
            val assetPath = "models/${spec.file}"
            val afd = context.assets.openFd(assetPath)
            if (afd.length > 0) {
                dir.mkdirs()
                context.assets.open(assetPath).use { input ->
                    java.io.FileOutputStream(f).use { output ->
                        input.copyTo(output)
                    }
                }
                return f.exists() && f.length() > 0
            }
        } catch (_: Exception) {
            try {
                val assetPath = "models/${spec.file}"
                dir.mkdirs()
                context.assets.open(assetPath).use { input ->
                    java.io.FileOutputStream(f).use { output ->
                        input.copyTo(output)
                    }
                }
                return f.exists() && f.length() > 0
            } catch (_: Exception) {
                // Not in assets
            }
        }

        if (!f.exists() || f.length() != spec.bytes) return false
        return sidecarDone(dir, spec) == spec.bytes
    }

    /**
     * Deletes model files that are not the current spec (e.g. GGUF/.part
     * leftovers from older builds). Returns bytes freed. Never touches the
     * current spec's file, part, or sidecar — and never touches the other
     * live runtime's file (LiteRT .litertlm vs llama.cpp .gguf coexist).
     */
    fun cleanupStale(context: Context, current: ModelSpec): Long {
        val dir = File(context.filesDir, "models")
        if (!dir.isDirectory) return 0L
        // Both runtimes are live: always preserve the known-good model files
        // even when the caller only asked about one of them (otherwise the
        // onboarding LiteRT sweep would wipe the llama.cpp GGUF and vice
        // versa, forcing a multi-GB re-download).
        val keep = mutableSetOf(
            current.file, current.file + ".part", current.file + ".part.json",
            E2B.file, E2B.file + ".part", E2B.file + ".part.json",
            E4B.file, E4B.file + ".part", E4B.file + ".part.json",
        )
        ALL_GGUF.forEach { spec ->
            keep.add(spec.file)
            keep.add(spec.file + ".part")
            keep.add(spec.file + ".part.json")
        }
        var freed = 0L
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.name !in keep) {
                freed += f.length()
                runCatching { f.delete() }
            }
        }
        return freed
    }

    /**
     * Removes pre-Gemma on-device leftovers (the Nano 1B GGUF era, whose
     * exact filename never shipped in a spec, plus any stray *.gguf that is
     * not the current Gemma file). Called at llama.cpp load time so a stale
     * ~1 GB file can never fill storage mid-chat. Never touches E2B/E4B
     * .litertlm files or the current GGUF (file, part, sidecar).
     */
    fun deleteLegacyGguf(context: Context): Long {
        val dir = File(context.filesDir, "models")
        if (!dir.isDirectory) return 0L
        val liveFiles = ALL_GGUF.map { it.file }.toSet()
        val keep = mutableSetOf<String>()
        ALL_GGUF.forEach { spec ->
            keep.add(spec.file)
            keep.add(spec.file + ".part")
            keep.add(spec.file + ".part.json")
        }
        // Known retired filenames (best-effort; the generic *.gguf sweep
        // below covers anything else — including the retired Gemma E2B
        // files, which free 2.5–3.2 GB when the Qwen tier takes over).
        val legacyNames = setOf(
            "nano-imp-1b-Q4_K_M.gguf",
            "nano-imp-1B-Q4_K_M.gguf",
            "nano-1b-Q4_K_M.gguf",
            "klie-nano-1b.gguf",
            "model-nano-1b.gguf",
            "gemma-4-E2B-it-UD-Q4_K_XL.gguf",
            "gemma-4-E2B-it-Q3_K_M.gguf",
        )
        var freed = 0L
        dir.listFiles()?.forEach { f ->
            if (!f.isFile || f.name in keep) return@forEach
            val isLegacy = f.name in legacyNames ||
                (f.name.endsWith(".gguf") && f.name !in liveFiles) ||
                (f.name.endsWith(".gguf.part") && !liveFiles.any { f.name.startsWith(it) }) ||
                (f.name.endsWith(".part.json") && !liveFiles.any { f.name.startsWith(it) })
            if (isLegacy) {
                freed += f.length()
                runCatching { f.delete() }
            }
        }
        return freed
    }

    /** Accounted bytes already fetched for the current spec (resume offset). */
    fun partSize(context: Context, spec: ModelSpec): Long =
        sidecarDone(File(context.filesDir, "models"), spec)

    sealed interface DownloadState {
        data class Downloading(val done: Long, val total: Long, val speedBps: Double) : DownloadState
        data object Verifying : DownloadState
        data class Failed(val message: String) : DownloadState
    }

    fun download(context: Context, spec: ModelSpec): Flow<DownloadState> = channelFlow {
        if (context.deviceRamGb() < 5.5) {
            send(DownloadState.Failed("This app does not support devices with less than 6GB of RAM due to Android and Google Play Store restrictions."))
            return@channelFlow
        }
        // Use Cloudflare R2 mirror primary (unthrottled, 12 parallel range workers).
        val url = spec.mirror.ifBlank { hfUrl(spec) }
        downloadFrom(context, spec, url).collect { send(it) }
    }.buffer(Channel.UNLIMITED)

    private fun hfUrl(spec: ModelSpec): String =
        "https://huggingface.co/${spec.repo}/resolve/main/${spec.file}"

    private fun downloadFrom(context: Context, spec: ModelSpec, baseUrl: String): Flow<DownloadState> = callbackFlow {
        val appCtx = context.applicationContext
        val dir = File(appCtx.filesDir, "models").apply { mkdirs() }
        val part = File(dir, spec.file + ".part")
        val final = File(dir, spec.file)

        // Poison from the old length-based accounting: a full-size file with
        // no proof is a pre-allocated shell, not a model. Delete once so a
        // clean, accounted download replaces it.
        if (final.exists() && final.length() == spec.bytes && sidecarDone(dir, spec) != spec.bytes) {
            runCatching { final.delete() }
            runCatching { sidecarFile(dir, spec).delete() }
            runCatching { if (part.exists()) part.delete() }
        }
        if (isComplete(appCtx, spec)) {
            close()
            return@callbackFlow
        }

        // Fixed slots [start, end] — identical every launch, so the sidecar
        // stays valid across kills. progress[i] = absolute offset of the next
        // byte to fetch in slot i.
        val slots = fixedSlots(spec.bytes, WORKERS)
        val progress = Array(WORKERS) { AtomicLong(0L) }
        loadSlots(dir, spec, slots).forEachIndexed { i, v -> progress[i].set(v) }
        fun completed(): Long = slots.indices.sumOf { progress[it].get() - slots[it].first }

        val free = StatFs(dir.path).let { it.availableBlocksLong * it.blockSizeLong }
        if (free < (spec.bytes - completed()) + 256L * 1024L * 1024L) {
            trySend(DownloadState.Failed("Not enough storage (need ${fmtGb(spec.bytes - completed())} free)"))
            close()
            return@callbackFlow
        }

        val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
        val url = baseUrl
        val totalDone = AtomicLong(completed())

        try {
            RandomAccessFile(part, "rw").use { it.setLength(spec.bytes) }
        } catch (e: Exception) {
            trySend(DownloadState.Failed("Cannot write storage: ${e.message}"))
            close()
            return@callbackFlow
        }

        val reporter = launch(Dispatchers.Default) {
            var last = totalDone.get()
            var lastT = SystemClock.elapsedRealtime()
            var tick = 0
            while (true) {
                delay(400)
                val now = SystemClock.elapsedRealtime()
                val d = totalDone.get()
                val speed = if (now > lastT) (d - last) * 1000.0 / (now - lastT) else 0.0
                last = d
                lastT = now
                trySend(DownloadState.Downloading(d, spec.bytes, speed))
                if (++tick % 5 == 0) saveSlots(dir, spec, progress)
            }
        }
        try {
            coroutineScope {
                slots.mapIndexed { i, (a, b) ->
                    async(Dispatchers.IO) { downloadRange(client, url, i, a, b, part, progress, totalDone) }
                }.forEach { it.await() }
            }
            reporter.cancel()
            saveSlots(dir, spec, progress)
            trySend(DownloadState.Verifying)
            if (completed() == spec.bytes && part.length() == spec.bytes &&
                (final.exists() || part.renameTo(final)) &&
                final.exists() && final.length() == spec.bytes
            ) {
                // Sidecar is kept as proof of a clean download.
            } else {
                throw IOException("size mismatch after download")
            }
        } catch (e: CancellationException) {
            reporter.cancel()
            saveSlots(dir, spec, progress)
            throw e
        } catch (e: Exception) {
            reporter.cancel()
            saveSlots(dir, spec, progress)
            trySend(DownloadState.Failed(e.message ?: "download failed"))
        }
        close()
    }.buffer(Channel.UNLIMITED)

    private fun fixedSlots(total: Long, n: Int): List<Pair<Long, Long>> {
        val out = ArrayList<Pair<Long, Long>>(n)
        val chunk = (total + n - 1) / n
        var a = 0L
        while (a < total) {
            out.add(a to minOf(a + chunk - 1, total - 1))
            a += chunk
        }
        return out
    }

    private fun sidecarFile(dir: File, spec: ModelSpec): File =
        File(dir, spec.file + ".part.json")

    /**
     * Proven absolute offsets per slot; zeros when the sidecar is missing or
     * invalid (safe direction: re-fetch, never holes).
     */
    private fun loadSlots(dir: File, spec: ModelSpec, slots: List<Pair<Long, Long>>): LongArray {
        val zero = LongArray(WORKERS) { i -> slots[i].first }
        val text = runCatching { sidecarFile(dir, spec).readText() }.getOrNull() ?: return zero
        val parts = text.split("|")
        if (parts.size != 3 || parts[0] != spec.file || parts[1].toLongOrNull() != spec.bytes) return zero
        val offs = parts[2].split(",").map { it.toLongOrNull() ?: return zero }
        if (offs.size != WORKERS) return zero
        return LongArray(WORKERS) { i -> offs[i].coerceIn(slots[i].first, slots[i].second + 1) }
    }

    private fun sidecarDone(dir: File, spec: ModelSpec): Long {
        val slots = fixedSlots(spec.bytes, WORKERS)
        val offs = loadSlots(dir, spec, slots)
        return offs.indices.sumOf { offs[it] - slots[it].first }
    }

    private fun saveSlots(dir: File, spec: ModelSpec, progress: Array<AtomicLong>) {
        val body = spec.file + "|" + spec.bytes + "|" + progress.joinToString(",") { it.get().toString() }
        runCatching { sidecarFile(dir, spec).writeText(body) }
    }

    private suspend fun downloadRange(
        client: OkHttpClient,
        url: String,
        slot: Int,
        a: Long,
        b: Long,
        part: File,
        progress: Array<AtomicLong>,
        totalDone: AtomicLong
    ) = withContext(Dispatchers.IO) {
        val from = maxOf(a, progress[slot].get())
        if (from > b) return@withContext
        val req = Request.Builder()
            .url(url)
            .header("Range", "bytes=$from-$b")
            .header("User-Agent", "Klie-Android/1.1.3")
            .build()
        client.newCall(req).execute().use { resp ->
            if (resp.code != 206) throw IOException("server refused range request (${resp.code})")
            val body = resp.body ?: throw IOException("empty response body")
            RandomAccessFile(part, "rw").use { raf ->
                val buf = ByteArray(256 * 1024)
                var off = from
                val stream = body.byteStream()
                while (off <= b) {
                    val n = stream.read(buf)
                    if (n <= 0) break
                    raf.seek(off)
                    raf.write(buf, 0, n)
                    off += n
                    progress[slot].set(off)
                    totalDone.addAndGet(n.toLong())
                }
                if (off - 1 < b) throw IOException("range truncated ($from-$b)")
            }
        }
    }

    fun fmtGb(bytes: Long): String = String.format("%.2f GB", bytes / 1e9)
}
