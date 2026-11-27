package com.revtechcompany.klie.data

import android.content.Context
import android.os.Build
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/** Thrown when the model file itself is missing (re-download fixes it). */
class MissingModelException :
    IOException("Model file missing — download it to chat on-device.")

/** Thrown when the device can't run the runtime at all (e.g. no OpenCL). */
class UnsupportedDeviceException :
    IOException("No OpenCL drivers on this device (typical for emulators) — on-device chat needs a physical phone.")

/**
 * On-device inference via LiteRT-LM (official Gemma 4 .litertlm builds,
 * GPU backend with CPU fallback).
 *
 * Model matrix (RAM rule in ModelDownloader): <= 6 GB -> E2B GPU
 * (~2.01 GB), >= 6 GB -> E4B GPU (~2.97 GB). MTP/speculative decoding is a
 * follow-up (experimental opt-in) — GPU decode is already ~50 tok/s on E2B.
 */
object LiteRtEngine {

    @Volatile
    private var appCtx: Context? = null
    private val mutex = Mutex()

    @Volatile
    private var engine: Engine? = null

    @Volatile
    private var loadedSpec: String? = null

    /** Last engine start failure, for on-screen diagnosis. */
    @Volatile
    var lastError: String? = null
        private set

    @Volatile
    private var openClChecked: Boolean? = null

    /** OpenCL presence probe (cached). The runtime's kernels need the
     *  system lib even on the CPU path; emulators typically lack it. */
    fun hasOpenCL(): Boolean {
        openClChecked?.let { return it }
        val ok = runCatching { System.loadLibrary("OpenCL") }.isSuccess
        openClChecked = ok
        return ok
    }

    fun init(context: Context) {
        appCtx = context.applicationContext
    }

    fun stop() {
        // Stateless sends (fresh conversation per turn) — nothing to cancel.
    }

    suspend fun ensureLoaded(): Boolean {
        val ctx = appCtx ?: return false
        // The .litertlm runtime ships ARM64 native code only.
        if (!Build.SUPPORTED_ABIS.contains("arm64-v8a")) {
            lastError = "needs ARM64; this device reports ${Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown ABI"}"
            return false
        }
        val spec = ModelDownloader.specForRam(ctx.deviceRamGb())
        if (!ModelDownloader.isComplete(ctx, spec)) return false
        if (engine != null && loadedSpec == spec.file) return true
        return mutex.withLock {
            if (engine != null && loadedSpec == spec.file) return@withLock true
            runCatching { engine?.close() }
            engine = null
            val path = ModelDownloader.modelFile(ctx, spec).absolutePath
            // Prefer GPU (matches the -gpu model variant); fall back to CPU.
            // Both failures are recorded verbatim for on-screen diagnosis.
            val gpuAttempt = runCatching {
                Engine(
                    EngineConfig(
                        modelPath = path,
                        backend = Backend.GPU(),
                        cacheDir = ctx.cacheDir.path
                    )
                ).also { it.initialize() }
            }
            var created = gpuAttempt.getOrNull()
            var err = gpuAttempt.exceptionOrNull()?.let { "GPU: ${it.message}" }
            if (created == null) {
                val cpuAttempt = runCatching {
                    Engine(
                        EngineConfig(
                            modelPath = path,
                            backend = Backend.CPU(),
                            cacheDir = ctx.cacheDir.path
                        )
                    ).also { it.initialize() }
                }
                cpuAttempt.exceptionOrNull()?.let { cpuEx ->
                    err = ((err?.let { "$it; " } ) ?: "") + "CPU: ${cpuEx.message}"
                }
                created = cpuAttempt.getOrNull()
            }
            if (created == null) {
                lastError = err ?: "unknown engine error"
                return@withLock false
            }
            lastError = null
            engine = created
            loadedSpec = spec.file
            true
        }
    }

    /** True only when the verified model file is on disk. */
    fun isFileReady(): Boolean {
        val ctx = appCtx ?: return false
        return ModelDownloader.isComplete(ctx, ModelDownloader.specForRam(ctx.deviceRamGb()))
    }

    /** Re-fetches the model (resumes). Emits downloader states for UI progress. */
    fun redownload(): Flow<ModelDownloader.DownloadState> {
        val ctx = appCtx ?: return flow { }
        return ModelDownloader.download(ctx, ModelDownloader.specForRam(ctx.deviceRamGb()))
    }

    fun chat(
        systemPrompt: String,
        history: List<ChatMessageDto>,
        userMessage: String
    ): Flow<String> = flow {
        if (!hasOpenCL()) throw UnsupportedDeviceException()
        if (!ensureLoaded()) {
            if (!isFileReady()) throw MissingModelException()
            throw IOException(
                "On-device model failed to start" +
                    (lastError?.let { ": $it" } ?: ".")
            )
        }
        val eng = engine ?: throw IOException("On-device model isn't ready.")
        val initial = history.map {
            if (it.role == "assistant") Message.model(it.content) else Message.user(it.content)
        }
        // Gemma 4 model-card sampling: temperature=1.0, top_p=0.95, top_k=64.
        val config = ConversationConfig(
            systemInstruction = Contents.of(
                systemPrompt.ifBlank { "You are Klie, a helpful AI companion." }
            ),
            initialMessages = initial,
            samplerConfig = SamplerConfig(topK = 64, topP = 0.95, temperature = 1.0)
        )
        val conversation = eng.createConversation(config)
        try {
            conversation.sendMessageAsync(userMessage).collect { emit(it.toString()) }
        } finally {
            runCatching { conversation.close() }
        }
    }.flowOn(Dispatchers.Default)
}
