package com.revtechcompany.klie.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException

/** Thrown when the GGUF file itself is missing (download it to chat). */
class MissingGgufException :
    IOException("llama.cpp model file missing — download it to chat on-device.")

/**
 * Default llama.cpp context window (tokens): the Qwen 3B RP tier.
 * Prefill past n_ctx is the native memory spike that kills pressured
 * phones at conversation setup — 2048 keeps prompt (~1500) + reply inside
 * the window with headroom. Quality stays in the weights — only the
 * window shrinks.
 */
// Crash-safe point on-device: Q8_0 KV cache ≈ ~120KB/token (~250MB at
// full window for the 3B model) + mmap'd weights paged in on demand,
// far from the multi-GB prefill spike of larger windows.
const val LLAMA_CTX = 4096

/**
 * Prefill chunk (tokens per llama_decode call). 512 keeps each forward
 * pass's activation peak small on phone CPUs; larger batches halve
 * time-to-first-token on desktop but spike native memory on-device and
 * get the process LMK-killed. Must match the native n_batch.
 */
const val LLAMA_N_BATCH = 512

/**
 * On-device inference via llama.cpp (CPU-only JNI, maximum compatibility).
 *
 * Second local runtime next to LiteRT-LM: plain portable ARM64 kernels with
 * runtime CPU-feature detection, no GPU delegates, no OpenCL. Tried (or
 * chosen) when LiteRT dies natively on a given SoC.
 *
 * Model: Qwen2.5-3B RP i1 Q4_K_M GGUF (~2.1 GB, roleplay-tuned).
 * KV cache is Q8_0-quantized natively (see klie_llama.cpp) — halves the
 * cache bandwidth that bottlenecks decode on phone CPUs with negligible
 * quality impact. Text-only path: vision/audio encoders are not loaded.
 */
object LlamaEngine {

    private var appCtx: Context? = null
    private val mutex = Mutex()

    @Volatile
    private var handle: Long = 0

    @Volatile
    private var loadedPath: String? = null

    @Volatile
    private var loadedNctx: Int = 0

    /** Last engine failure, for on-screen diagnosis. */
    @Volatile
    var lastError: String? = null
        private set

    @Volatile
    private var libLoaded: Boolean? = null

    interface TokenCallback {
        fun onToken(text: String)
    }

    private external fun nativeSetLogPath(path: String)
    private external fun nativeLoad(modelPath: String, nCtx: Int, nThreads: Int): Long
    private external fun nativeUnload(handle: Long)
    private external fun nativeCancel(handle: Long)
    private external fun nativeGenerate(
        handle: Long,
        system: String,
        roles: Array<String>,
        texts: Array<String>,
        userMessage: String,
        maxTokens: Int,
        callback: TokenCallback
    ): Int

    fun init(context: Context) {
        appCtx = context.applicationContext
    }

    fun appContext(): Context? = appCtx

    fun isLibLoaded(): Boolean {
        libLoaded?.let { return it }
        val ok = runCatching { System.loadLibrary("klie-llama") }.isSuccess
        libLoaded = ok
        return ok
    }

    fun preload(scope: CoroutineScope = CoroutineScope(Dispatchers.IO)) {
        val ctx = appCtx ?: return
        if (!isModelReady() || !isLibLoaded()) return
        scope.launch(Dispatchers.IO) {
            runCatching { ensureLoaded() }
        }
    }

    fun stop() {
        val h = handle
        if (h != 0L) runCatching { nativeCancel(h) }
    }

    fun unload() {
        val h = handle
        handle = 0L
        loadedPath = null
        loadedNctx = 0
        if (h != 0L) runCatching { nativeUnload(h) }
    }

    /** True only when the verified GGUF file is on disk. */
    /**
     * Performance-core count for thread sizing (pure, unit-tested): spreading
     * work onto LITTLE cores slows barriers on big.LITTLE phones — size the
     * pool to the big cluster (cores at >= 85% of max frequency).
     */
    fun bigCoreCount(freqs: List<Long>): Int {
        if (freqs.isEmpty()) return 4
        val max = freqs.maxOrNull() ?: return 4
        if (max <= 0) return 4
        return freqs.count { it * 20 >= max * 17 }.coerceIn(2, 8)
    }

    private fun performanceCores(): Int = runCatching {
        val freqs = (0..15).mapNotNull { i ->
            runCatching {
                java.io.File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq")
                    .takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull()
            }.getOrNull()
        }
        bigCoreCount(freqs)
    }.getOrDefault(4)

    fun isModelReady(): Boolean {
        val ctx = appCtx ?: return false
        return ModelDownloader.isComplete(ctx, tierSpec(ctx))
    }

    /** GGUF magic + version check (pure Kotlin, no native code). */
    fun isGgufHeaderValid(ctx: Context): Boolean {
        return runCatching {
            java.io.RandomAccessFile(ModelDownloader.modelFile(ctx, tierSpec(ctx)), "r").use { raf ->
                if (raf.length() < 24) return@runCatching false
                val magic = ByteArray(4)
                raf.readFully(magic)
                if (String(magic, Charsets.US_ASCII) != "GGUF") return@runCatching false
                val v = ByteArray(4)
                raf.readFully(v)
                val version = (v[0].toInt() and 0xff) or
                    ((v[1].toInt() and 0xff) shl 8) or
                    ((v[2].toInt() and 0xff) shl 16) or
                    ((v[3].toInt() and 0xff) shl 24)
                version in 2..3
            }
        }.getOrDefault(false)
    }

    /** Re-fetches the GGUF (resumes). Emits downloader states for UI progress. */
    fun redownload(): Flow<ModelDownloader.DownloadState> {
        val ctx = appCtx ?: return flow { }
        return ModelDownloader.download(ctx, tierSpec(ctx))
    }

    /**
     * This device's GGUF tier (RAM rule). Stable per device, so the loaded
     * model only ever changes after an app update that re-tiers.
     */
    private fun tierSpec(ctx: Context): ModelDownloader.ModelSpec =
        ModelDownloader.ggufSpecForRam(ctx.deviceRamGb())

    /** False on 32-bit devices (2017 low-end): the runtime ships ARM64
     *  native code only, and the .so won't load there. Fail with a clear
     *  message so the UI falls back to cloud instead of a native crash. */
    private fun isArm64(): Boolean =
        android.os.Build.SUPPORTED_ABIS.contains("arm64-v8a")

    suspend fun ensureLoaded(): Boolean {
        val ctx = appCtx ?: return false
        if (!isArm64()) {
            lastError = "on-device chat needs a 64-bit (ARM64) phone — this device is 32-bit"
            return false
        }
        if (!isLibLoaded()) {
            lastError = "llama.cpp native library missing on this device/ABI"
            return false
        }
        if (ctx.deviceRamGb() < 5.5) {
            lastError = "On-device AI requires at least 6GB RAM (device has ${ctx.deviceRamGb().toInt()}GB)."
            return false
        }
        val spec = tierSpec(ctx)
        if (!hasHeadroom(ctx, spec)) {
            lastError = "not enough free memory for the on-device model — close other apps and retry"
            return false
        }
        ModelDownloader.deleteLegacyGguf(ctx)
        if (!ModelDownloader.isComplete(ctx, spec)) return false
        // GGUF header pre-check in safe code: a truncated/garbage file makes
        // the native loader die (or exit()) with no trace. Fail cleanly here
        // instead — the fix is delete & redownload.
        if (!isGgufHeaderValid(ctx)) {
            lastError = "model file failed validation (corrupt?) — delete it and redownload"
            return false
        }
        val path = ModelDownloader.modelFile(ctx, spec).absolutePath
        val nCtx = ModelDownloader.ggufCtxFor(spec)
        if (handle != 0L && loadedPath == path && loadedNctx == nCtx) return true
        CrashReporter.breadcrumb(ctx, "llama_load")
        // Point the native death-note writer at the shared engine log so a
        // SIGILL/SIGSEGV inside the loader leaves a trace after death.
        runCatching {
            val log = java.io.File(java.io.File(ctx.filesDir, "crashes"), "engine_log.txt")
            log.parentFile?.mkdirs()
            nativeSetLogPath(log.absolutePath)
        }
        CrashReporter.event(ctx, "llama", "nativeLoad start ${spec.file} ctx=$nCtx")
        return mutex.withLock {
            if (handle != 0L && loadedPath == path && loadedNctx == nCtx) return@withLock true
            unload()
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    // Big cluster only: 8 threads incl. LITTLE cores was
                    // slower than 4 pinned-by-scheduler big ones. Old
                    // big.LITTLE chips (2017 Snapdragon 835 class) report
                    // 4 big cores here and stay off the LITTLE cluster.
                    val threads = performanceCores()
                    nativeLoad(path, nCtx, threads)
                }
            }
            val h = loaded.getOrNull() ?: 0L
            if (h == 0L) {
                lastError = loaded.exceptionOrNull()?.message ?: "llama.cpp load failed"
                CrashReporter.event(ctx, "llama", "nativeLoad FAILED: $lastError")
                return@withLock false
            }
            CrashReporter.event(ctx, "llama", "nativeLoad done")
            lastError = null
            handle = h
            loadedPath = path
            loadedNctx = nCtx
            true
        }
    }

    private fun hasHeadroom(ctx: Context, spec: ModelDownloader.ModelSpec): Boolean = runCatching {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val info = android.app.ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        info.availMem >= ModelDownloader.ggufMinFreeBytes(spec)
    }.getOrDefault(true)

    fun chat(
        systemPrompt: String,
        history: List<ChatMessageDto>,
        userMessage: String,
        maxTokens: Int = 512,
        characterId: String = "",
        checkpointId: String = "",
        contentMode: String = "sfw"
    ): Flow<String> = callbackFlow {
        val ctx = appCtx
        if (!isLibLoaded()) {
            close(IOException("llama.cpp engine not built for this device."))
            return@callbackFlow
        }
        if (!ensureLoaded()) {
            if (!isModelReady()) close(MissingGgufException())
            else close(
                IOException(
                    "llama.cpp failed to start" +
                        (lastError?.let { ": $it" } ?: ".")
                )
            )
            return@callbackFlow
        }
        val h = handle
        if (h == 0L) {
            close(IOException("llama.cpp engine isn't ready."))
            return@callbackFlow
        }
        val nCtx = if (loadedNctx > 0) loadedNctx else LLAMA_CTX
        val budgets = llamaBudgets(nCtx)
        val minimal = ctx != null && CrashReporter.nativeCrashCount(ctx) >= 2

        // Build RT1-Nano prompt with Agentic RAG integration if context is available
        val effectiveCheckpointId = checkpointId.ifBlank { characterId.ifBlank { "cp_default" } }
        val (sysText, roles, texts, userCapped) = if (ctx != null) {
            val rt1Prompt = Rt1PromptBuilder.build(
                context = ctx,
                systemDirective = systemPrompt,
                contentMode = contentMode,
                checkpointId = effectiveCheckpointId,
                locationFallback = "",
                userMessage = userMessage,
                history = history.takeLast(budgets.histCount)
            )
            // sysText starts with <|sys_anchor|>, triggering raw prompt mode in nativeGenerate
            Quadruple(rt1Prompt, emptyArray<String>(), emptyArray<String>(), "")
        } else {
            val (sysText0, trimmedHistory0) = capLocalContext(systemPrompt, history, minimal, nCtx)
            var sText = truncateToTokens(sysText0, budgets.sysCap)
            val trimmedHistory = trimmedHistory0.takeLast(budgets.histCount).map {
                if (estTokens(it.content) > budgets.histEach) it.copy(content = truncateToTokens(it.content, budgets.histEach)) else it
            }
            val uCapped = truncateToTokens(userMessage, budgets.userCap)
            val rList = trimmedHistory.map { if (it.role == "assistant") "assistant" else "user" }.toTypedArray()
            val tList = trimmedHistory.map { it.content }.toTypedArray()
            Quadruple(sText, rList, tList, uCapped)
        }
        if (ctx != null) CrashReporter.breadcrumb(ctx, "llama_chat")
        // Generation blocks its thread; the native side pushes pieces through
        // the callback synchronously (same pattern as the SSE streamer).
        val job = launch(Dispatchers.IO) {
            try {
                // A stalled model must surface an error, never freeze the chat.
                withTimeout(240_000) {
                    var emitted = false
                    var repetitionCount = 0
                    var lastToken = ""
                    if (ctx != null) CrashReporter.breadcrumb(ctx, "llama_stream")
                    android.util.Log.d("LlamaEngine", "Calling nativeGenerate with maxTokens=${maxTokens.coerceIn(64, budgets.outCap)}")
                    val genCount = nativeGenerate(h, sysText, roles, texts, userCapped, maxTokens.coerceIn(64, budgets.outCap),
                        object : TokenCallback {
                            override fun onToken(text: String) {
                                android.util.Log.d("LlamaEngine", "onToken: '$text'")
                                if (text.isNotEmpty()) {
                                    emitted = true
                                    // Detect repetition loops in small on-device models
                                    if (text == lastToken) {
                                        repetitionCount++
                                    } else {
                                        repetitionCount = 0
                                    }
                                    lastToken = text
                                    
                                    // If we detect excessive repetition (or repeated control tag), stop cleanly without throwing
                                    val limit = if (text.startsWith("<|")) 4 else 15
                                    if (repetitionCount > limit) {
                                        runCatching { nativeCancel(h) }
                                        return
                                    }
                                    trySend(text)
                                }
                            }
                        })
                    android.util.Log.d("LlamaEngine", "nativeGenerate returned genCount=$genCount, emitted=$emitted")
                    if (!emitted) throw IOException("llama.cpp returned an empty response (genCount=$genCount).")
                    if (ctx != null) CrashReporter.resetNativeCrashCount(ctx)
                    if (ctx != null) CrashReporter.breadcrumb(ctx, "idle")
                }
                close()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                close(e)
            }
        }
        awaitClose {
            runCatching { nativeCancel(h) }
            job.cancel()
        }
    }.buffer(Channel.UNLIMITED).flowOn(Dispatchers.IO)
}

/**
 * Token budget split for one turn, scaled to the tier window (pure, unit-tested).
 * Prompt holds ~3/4 of n_ctx; the rest is headroom for generation.
 */
data class LlamaBudgets(
    val sysCap: Int,
    val histEach: Int,
    val histCount: Int,
    val userCap: Int,
    val outCap: Int,
)

data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

fun llamaBudgets(nCtx: Int): LlamaBudgets {
    val sysCap = (nCtx * 35) / 100
    val histCount = 6
    val histEach = nCtx / 20
    val userCap = nCtx / 8
    val outCap = (nCtx - sysCap - histCount * histEach - userCap - 64).coerceIn(256, 1024)
    return LlamaBudgets(sysCap, histEach, histCount, userCap, outCap)
}

/**
 * Pre-trim of (system, history) before the token-budget caps in [chat].
 * Pure for unit tests.
 *
 * Normal mode keeps the last 10 turns so [chat] can pick the freshest history;
 * minimal mode (device already died natively twice — see CrashReporter)
 * drops to system + 1 turn so prefill stays tiny and the next attempt
 * survives. Bounds here are chars, scaled to the tier window; [chat]
 * applies the token caps after.
 */
fun capLocalContext(
    system: String,
    history: List<ChatMessageDto>,
    minimal: Boolean = false,
    nCtx: Int = LLAMA_CTX,
): Pair<String, List<ChatMessageDto>> {
    if (!minimal) {
        val sys = system.take(nCtx * 3)
        val perMsg = nCtx * 2 / 3
        val hist = history.takeLast(10).map { m ->
            if (m.content.length > perMsg) m.copy(content = m.content.take(perMsg)) else m
        }
        return sys to hist
    }
    val sys = system.take(nCtx * 3 / 4)
    val perMsg = nCtx / 3
    val hist = history.takeLast(1).map { m ->
        if (m.content.length > perMsg) m.copy(content = m.content.take(perMsg)) else m
    }
    return sys to hist
}
