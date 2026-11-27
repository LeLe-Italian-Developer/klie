package com.revtechcompany.klie.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

// Network layer — faithful port of Swift API/KlieAPI.swift + KlieBridge.swift.
// Backend base https://www.revtechcompany.com, Supabase fallback,
// device-direct OpenAI/Anthropic/Gemini streaming, token-budget guards.
// Provider keys are passed in as function params and are NEVER logged or persisted here.

class KlieApiException(val code: Int, message: String) : IOException(message)

/** Signup / login-while-unverified: no session yet — the UI must show the code screen. */
class NeedsVerification(val email: String) : IOException("Verify your email — we sent you a 6-digit code.")

// TPM sliding-window guard — mirrors Swift tpmBlockMessage + KlieBridge
// (60s window, estTokens = len/4 + 800 per request). Returns a block message or null.
object TpmGuard {
    private data class Entry(val tsMillis: Long, val tokens: Int)

    private val counters: MutableMap<String, MutableList<Entry>> = mutableMapOf()

    @Synchronized
    fun checkAndRecord(provider: String, userMessage: String): String? {
        val norm = provider.trim().lowercase()
        val limit = KlieConfig.tpmLimits[norm] ?: KlieConfig.DEFAULT_TPM_LIMIT
        val est = estTokens(userMessage) + 800
        val now = System.currentTimeMillis()
        val list = counters.getOrPut(norm) { mutableListOf() }
        list.removeAll { now - it.tsMillis >= 60_000 }
        val used = list.sumOf { it.tokens }
        if (used + est > limit) {
            val oldest = list.minOfOrNull { it.tsMillis } ?: now
            val waitSec = maxOf(5, Math.ceil((60_000 - (now - oldest)) / 1000.0).toInt())
            return "⚠️ Limit reached for $norm ($used/$limit TPM). Blocked to avoid charges. Wait ~${waitSec}s or switch provider in Me → Model. No fee charged."
        }
        list.add(Entry(now, est))
        return null
    }

    @Synchronized
    fun reset(provider: String) {
        counters.remove(provider.trim().lowercase())
    }
}

object KlieApi {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    // Ephemeral session — no cache, no cookie jar (mirrors Swift URLSession.ephemeral).
    private val noCookies = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) = Unit
        override fun loadForRequest(url: HttpUrl): List<Cookie> = emptyList()
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .cache(null)
        .cookieJar(noCookies)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json".toMediaType()

    fun baseUrl(path: String): HttpUrl {
        val p = path.trimStart('/')
        return KlieConfig.BACKEND_BASE.toHttpUrl().newBuilder()
            .addPathSegments(p)
            .build()
    }

    private fun urlWithQuery(path: String, query: Map<String, String>): HttpUrl {
        val b = baseUrl(path).newBuilder()
        for ((k, v) in query) b.addQueryParameter(k, v)
        return b.build()
    }

    private fun challengeOrNull(code: Int, body: String): KlieApiException? {
        if (code == 403 && ("Just a moment" in body || "_cf_chl" in body || "challenges.cloudflare.com" in body)) {
            return KlieApiException(
                429,
                "Server is verifying traffic. Wait a minute and retry — no keys were sent."
            )
        }
        return null
    }

    private suspend fun execute(req: Request): Pair<Int, String> = withContext(Dispatchers.IO) {
        client.newCall(req).execute().use { resp ->
            val body = runCatching { resp.body?.string() }.getOrNull() ?: ""
            Pair(resp.code, body)
        }
    }

    private fun parseBody(body: String): JsonObject {
        if (body.isBlank()) return JsonObject(emptyMap())
        return runCatching {
            when (val el = json.parseToJsonElement(body)) {
                is JsonObject -> el
                // Some endpoints return a bare array — wrap it like Swift ["_array": arr].
                is JsonArray -> buildJsonObject { put("_array", el) }
                else -> JsonObject(emptyMap())
            }
        }.getOrNull() ?: JsonObject(emptyMap())
    }

    private fun authHeaders(b: Request.Builder, token: String?, desktopKey: Boolean = true): Request.Builder {
        if (!token.isNullOrEmpty()) b.header("Authorization", "Bearer $token")
        if (desktopKey) b.header("X-Klie-Desktop-Key", KlieConfig.DESKTOP_KEY)
        b.header("User-Agent", KlieConfig.USER_AGENT)
        b.header("Accept", "application/json")
        // First-party native client: satisfies assertSameOrigin on the JSON
        // website routes (verify-code / resend-verification).
        b.header("Origin", KlieConfig.BACKEND_BASE)
        return b
    }

    private suspend fun get(path: String, query: Map<String, String> = emptyMap(), token: String?): JsonObject {
        val req = authHeaders(Request.Builder().url(urlWithQuery(path, query)), token).get().build()
        val (code, body) = execute(req)
        challengeOrNull(code, body)?.let { throw it }
        return parseBody(body)
    }

    private suspend fun post(path: String, body: JsonElement, token: String?, method: String = "POST"): JsonObject {
        val rb = body.toString().toRequestBody(jsonMediaType)
        val b = authHeaders(Request.Builder().url(baseUrl(path)), token)
            .header("Content-Type", "application/json")
            .method(method, rb)
        val (code, respBody) = execute(b.build())
        challengeOrNull(code, respBody)?.let { throw it }
        if (code >= 400) throw KlieApiException(code, serverError(respBody) ?: "Request failed ($code)")
        return parseBody(respBody)
    }

    /** Surfaces the server's {error} message instead of a bare status code. */
    private fun serverError(body: String): String? =
        runCatching { parseBody(body)["error"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } }
            .getOrNull()

    // Generic website POST used by SessionManager for /api/auth/* routes.
    suspend fun postWebsite(path: String, body: JsonObject, token: String? = null): JsonObject =
        post(path, body, token)

    suspend fun rawGet(path: String, query: Map<String, String> = emptyMap(), token: String?): JsonObject =
        get(path, query, token)

    /**
     * Redeems a one-time desktop link code (browser OAuth → 8-char code →
     * app session). Unauthenticated; the X-Klie-Desktop-Key header
     * authorizes it. Returns {token, user} — same shape persist() expects.
     */
    suspend fun redeemLinkCode(code: String): JsonObject {
        val clean = code.trim().uppercase()
        if (clean.length < 4) throw KlieApiException(400, "Enter the code shown in your browser.")
        val res = get("api/desktop/link-code", mapOf("code" to clean), token = null)
        res["error"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let {
            throw KlieApiException(404, it)
        }
        return res
    }

    // Auth (desktop routes — same JSON shapes as Swift).

    suspend fun login(email: String, password: String): JsonObject =
        post("api/desktop/auth/login", buildJsonObject { put("email", email); put("password", password) }, null)

    suspend fun signup(email: String, password: String, referredBy: String? = null): JsonObject =
        post(
            "api/desktop/auth/signup",
            buildJsonObject {
                put("email", email)
                put("password", password)
                if (!referredBy.isNullOrEmpty()) put("referredBy", referredBy)
            },
            null
        )

    suspend fun me(token: String): JsonObject {
        val r = get("api/desktop/auth/me", emptyMap(), token)
        val err = runCatching { r["error"]?.jsonPrimitive?.contentOrNull }.getOrNull() ?: ""
        if (err.contains("unauthorized", ignoreCase = true) || err.contains("expired", ignoreCase = true)) {
            throw KlieApiException(401, "Session expired.")
        }
        return r
    }

    suspend fun logout(token: String? = null) {
        runCatching {
            val b = authHeaders(Request.Builder().url(baseUrl("api/desktop/auth/logout")), token)
                .header("Content-Type", "application/json")
                .post("{}".toRequestBody(jsonMediaType))
            execute(b.build())
        }
        runCatching {
            val b = Request.Builder().url(baseUrl("api/auth/logout"))
                .header("X-Klie-Desktop-Key", KlieConfig.DESKTOP_KEY)
                .post("{}".toRequestBody(jsonMediaType))
            execute(b.build())
        }
    }

    suspend fun checkVersion(): JsonObject =
        get("api/desktop/check-version", mapOf("v" to "1.1.1", "p" to "android"), null)

    suspend fun reportCharacter(characterId: String, characterName: String, reason: String): JsonObject =
        post(
            "api/desktop/report",
            buildJsonObject {
                putJsonObject("character") {
                    put("id", characterId)
                    put("name", characterName)
                }
                put("reason", reason)
            },
            null
        )

    // Bootstrap (characters + creators) — Supabase via Prisma.

    suspend fun bootstrap(sfw: Boolean = true, token: String? = null): JsonObject =
        get(
            "api/v1/bootstrap",
            mapOf("sfw" to if (sfw) "true" else "false", "_cb" to "${System.currentTimeMillis() / 1000}"),
            token
        )

    suspend fun fetchCharacters(
        page: Int = 1,
        limit: Int = 50,
        q: String? = null,
        sfw: Boolean? = null,
        token: String? = null
    ): JsonObject {
        val query = mutableMapOf("page" to "$page", "limit" to "$limit")
        if (!q.isNullOrEmpty()) query["q"] = q
        if (sfw != null) query["sfw"] = if (sfw) "true" else "false"
        return get("api/desktop/characters", query, token)
    }

    suspend fun creators(token: String? = null): JsonObject = bootstrap(sfw = true, token = token)

    // Conversations sync — Supabase Storage bucket "chat-sync".

    suspend fun fetchConversations(token: String): List<JsonObject> {
        val r = get("api/desktop/chat/conversations", emptyMap(), token)
        runCatching { r["_array"]?.jsonArray?.mapNotNull { runCatching { it.jsonObject }.getOrNull() } }
            .getOrNull()?.let { return it }
        return runCatching {
            r["conversations"]?.jsonArray?.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
        }.getOrNull() ?: emptyList()
    }

    suspend fun syncConversations(conversations: List<JsonObject>, token: String): JsonObject {
        val arr = buildJsonArray { conversations.forEach { add(it) } }
        return post("api/desktop/chat/conversations", arr, token)
    }

    suspend fun fetchMessages(characterId: String, token: String): List<JsonObject> {
        val r = get("api/desktop/chat/$characterId/messages", emptyMap(), token)
        runCatching { r["_array"]?.jsonArray?.mapNotNull { runCatching { it.jsonObject }.getOrNull() } }
            .getOrNull()?.let { return it }
        return runCatching {
            r["messages"]?.jsonArray?.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
        }.getOrNull() ?: emptyList()
    }

    // Chat (BYOK cloud direct, legacy proxy fallback for unknown providers).

    fun chat(
        provider: String,
        apiKey: String,
        systemPrompt: String,
        userPersona: String,
        history: List<ChatMessageDto>,
        userMessage: String,
        sessionToken: String? = null
    ): Flow<String> {
        val norm = provider.trim().lowercase()
        if (apiKey.isEmpty()) {
            return flow { throw KlieApiException(400, "No API key provided.") }
        }
        if (userMessage.trim().isEmpty()) {
            return flow { throw KlieApiException(400, "No userMessage provided.") }
        }
        TpmGuard.checkAndRecord(norm, userMessage)?.let { blocked ->
            return flowOf(blocked)
        }
        val payload = buildDirectPayload(systemPrompt, userPersona, history, userMessage)
        return if (KlieConfig.directModels.containsKey(norm)) {
            chatDirect(norm, apiKey, payload)
        } else {
            chatViaLegacyProxy(provider, apiKey, systemPrompt, userPersona, history, userMessage, sessionToken)
        }
    }

    private fun chatDirect(provider: String, apiKey: String, payload: DirectPayload): Flow<String> {
        val model = KlieConfig.directModels[provider] ?: KlieConfig.directModels["openai"]!!
        return when (provider) {
            "anthropic" -> streamAnthropicDirect(apiKey, model, payload.systemText, payload.chatMessages, payload.maxTokens)
            "gemini" -> streamGeminiDirect(apiKey, model, payload.systemText, payload.chatMessages, payload.maxTokens)
            else -> {
                val base = KlieConfig.openAIBaseUrls[provider] ?: KlieConfig.openAIBaseUrls["openai"]!!
                val msgs = payload.chatMessages.toMutableList()
                if (payload.systemText.isNotEmpty()) msgs.add(0, ChatMessageDto("system", payload.systemText))
                streamOpenAIDirect(provider, apiKey, base, model, msgs, payload.maxTokens)
            }
        }
    }

    // Shared SSE token streamer with the same size caps as Swift.
    private fun sseTokenStream(provider: String, request: Request, extract: (String) -> SseEvent): Flow<String> =
        callbackFlow {
            val call = client.newCall(request)
            awaitClose { call.cancel() }
            try {
                withContext(Dispatchers.IO) {
                    call.execute().use { resp ->
                        if (resp.code != 200) {
                            val raw = runCatching { resp.body?.string() }.getOrNull() ?: ""
                            throw shortenProviderError(provider, resp.code, raw)
                        }
                        val source = resp.body!!.source()
                        var totalBytes = 0
                        while (true) {
                            val line = try {
                                source.readUtf8Line() ?: break
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                break
                            }
                            totalBytes += line.toByteArray().size
                            if (line.toByteArray().size > 4096 || totalBytes > 200_000) {
                                trySend("⚠️ Stream too large.")
                                break
                            }
                            val trimmed = line.trim()
                            if (!trimmed.startsWith("data:")) continue
                            val data = trimmed.removePrefix("data:").trim()
                            if (data.startsWith("[DONE")) break
                            when (val ev = runCatching { extract(data) }.getOrNull() ?: SseEvent.Ignore) {
                                is SseEvent.Token -> if (ev.text.isNotEmpty()) trySend(ev.text)
                                is SseEvent.Failure -> {
                                    trySend("⚠️ ${ev.message}")
                                    break
                                }
                                SseEvent.Ignore -> Unit
                            }
                        }
                    }
                }
                close()
            } catch (e: CancellationException) {
                close(e)
            } catch (e: Exception) {
                close(e)
            }
        }.buffer(Channel.UNLIMITED)

    private sealed interface SseEvent {
        data class Token(val text: String) : SseEvent
        data class Failure(val message: String) : SseEvent
        data object Ignore : SseEvent
    }

    private fun parseDataJson(data: String): JsonObject? =
        runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull()

    private fun openAIError(data: JsonObject, provider: String): String? {
        runCatching { data["error"]?.jsonPrimitive?.contentOrNull }?.getOrNull()?.let {
            if (!it.isNullOrEmpty()) return "[$provider] $it"
        }
        val msg = runCatching { data["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull }.getOrNull()
        if (!msg.isNullOrEmpty()) return "[$provider] $msg"
        return null
    }

    // Mirrors Swift streamOpenAI: Authorization Bearer + {model, messages, stream, max_tokens, temperature}.
    private fun streamOpenAIDirect(
        provider: String,
        apiKey: String,
        baseUrl: String,
        model: String,
        messages: List<ChatMessageDto>,
        maxTokens: Int,
        temperature: Double = 0.8
    ): Flow<String> {
        val body = buildJsonObject {
            put("model", model)
            putJsonArray("messages") {
                messages.forEach { m ->
                    add(buildJsonObject { put("role", m.role); put("content", m.content) })
                }
            }
            put("stream", true)
            put("max_tokens", maxTokens)
            put("temperature", temperature)
        }
        val req = Request.Builder()
            .url("$baseUrl/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()
        return sseTokenStream(provider, req) { data ->
            val obj = parseDataJson(data) ?: return@sseTokenStream SseEvent.Ignore
            openAIError(obj, provider)?.let { return@sseTokenStream SseEvent.Failure(it) }
            val token = runCatching {
                obj["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("delta")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            if (token != null) SseEvent.Token(token) else SseEvent.Ignore
        }
    }

    // Mirrors Swift streamAnthropic: x-api-key + anthropic-version + {model, system, messages, stream, max_tokens}.
    private fun streamAnthropicDirect(
        apiKey: String,
        model: String,
        system: String,
        messages: List<ChatMessageDto>,
        maxTokens: Int,
        temperature: Double = 0.8
    ): Flow<String> {
        val body = buildJsonObject {
            put("model", model)
            put("system", system)
            putJsonArray("messages") {
                messages.forEach { m ->
                    add(buildJsonObject { put("role", m.role); put("content", m.content) })
                }
            }
            put("stream", true)
            put("max_tokens", maxTokens)
            put("temperature", temperature)
        }
        val req = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .header("content-type", "application/json")
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()
        return sseTokenStream("anthropic", req) { data ->
            val obj = parseDataJson(data) ?: return@sseTokenStream SseEvent.Ignore
            if (runCatching { obj["type"]?.jsonPrimitive?.contentOrNull }.getOrNull() == "error") {
                val m = runCatching {
                    obj["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
                }.getOrNull() ?: "request failed"
                return@sseTokenStream SseEvent.Failure("[anthropic] $m")
            }
            val isDelta = runCatching { obj["type"]?.jsonPrimitive?.contentOrNull }.getOrNull() == "content_block_delta"
            val token = if (isDelta) {
                runCatching {
                    val delta = obj["delta"]?.jsonObject
                    if (delta?.get("type")?.jsonPrimitive?.contentOrNull == "text_delta") {
                        delta.get("text")?.jsonPrimitive?.contentOrNull
                    } else null
                }.getOrNull()
            } else null
            if (token != null) SseEvent.Token(token) else SseEvent.Ignore
        }
    }

    // Mirrors Swift streamGemini: POST ?key=&alt=sse + {systemInstruction, contents, generationConfig}.
    private fun streamGeminiDirect(
        apiKey: String,
        model: String,
        system: String,
        messages: List<ChatMessageDto>,
        maxTokens: Int,
        temperature: Double = 0.8
    ): Flow<String> {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent"
            .toHttpUrl().newBuilder()
            .addQueryParameter("key", apiKey)
            .addQueryParameter("alt", "sse")
            .build()
        val body = buildJsonObject {
            putJsonObject("systemInstruction") {
                putJsonArray("parts") {
                    add(buildJsonObject { put("text", system) })
                }
            }
            putJsonArray("contents") {
                messages.forEach { m ->
                    add(
                        buildJsonObject {
                            put("role", if (m.role == "assistant") "model" else "user")
                            putJsonArray("parts") {
                                add(buildJsonObject { put("text", m.content) })
                            }
                        }
                    )
                }
            }
            putJsonObject("generationConfig") {
                put("maxOutputTokens", maxTokens)
                put("temperature", temperature)
            }
        }
        val req = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()
        return sseTokenStream("gemini", req) { data ->
            val obj = parseDataJson(data) ?: return@sseTokenStream SseEvent.Ignore
            val errMsg = runCatching {
                obj["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            if (!errMsg.isNullOrEmpty()) return@sseTokenStream SseEvent.Failure("[gemini] $errMsg")
            val token = runCatching {
                obj["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("content")?.jsonObject
                    ?.get("parts")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            if (token != null) SseEvent.Token(token) else SseEvent.Ignore
        }
    }

    // Legacy server-proxy fallback — ONLY for unknown provider strings.
    fun chatViaLegacyProxy(
        provider: String,
        apiKey: String,
        systemPrompt: String,
        userPersona: String,
        history: List<ChatMessageDto>,
        userMessage: String,
        sessionToken: String? = null
    ): Flow<String> = callbackFlow {
        val body = buildJsonObject {
            put("provider", provider)
            put("apiKey", apiKey)
            put("systemPrompt", systemPrompt.take(8000))
            put("userPersona", userPersona.take(1600))
            putJsonArray("history") {
                history.takeLast(12).forEach { h ->
                    if (h.role in setOf("user", "assistant", "system")) {
                        add(buildJsonObject { put("role", h.role); put("content", h.content.take(3200)) })
                    }
                }
            }
            put("userMessage", userMessage.take(8000))
        }
        val b = Request.Builder()
            .url(baseUrl("api/v1/chat"))
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonMediaType))
        if (!sessionToken.isNullOrEmpty()) b.header("Authorization", "Bearer $sessionToken")
        val call = client.newCall(b.build())
        awaitClose { call.cancel() }
        try {
            withContext(Dispatchers.IO) {
                call.execute().use { resp ->
                    if (resp.code != 200) {
                        val msg = if (resp.code == 403) {
                            "Server is verifying traffic. Wait a minute and retry — no keys were sent."
                        } else {
                            "Chat failed."
                        }
                        throw KlieApiException(resp.code, msg)
                    }
                    val source = resp.body!!.source()
                    var totalBytes = 0
                    while (true) {
                        val line = try {
                            source.readUtf8Line() ?: break
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            break
                        }
                        totalBytes += line.toByteArray().size
                        if (line.toByteArray().size > 4096 || totalBytes > 200_000) {
                            trySend("⚠️ Stream too large.")
                            break
                        }
                        if (!line.startsWith("data: ")) continue
                        val data = line.removePrefix("data: ").trim()
                        if (data.startsWith("[DONE")) break
                        runCatching { json.parseToJsonElement(data) }.getOrNull()?.let { el ->
                            if (el is JsonObject) {
                                val err = el["error"]?.jsonPrimitive?.contentOrNull
                                if (!err.isNullOrEmpty()) {
                                    trySend("⚠️ $err")
                                    return@use
                                }
                                el["content"]?.jsonPrimitive?.contentOrNull?.let { trySend(it); return@let }
                            }
                            (el as? JsonPrimitive)?.contentOrNull?.let { trySend(it) }
                        }
                    }
                }
            }
            close()
        } catch (e: CancellationException) {
            close(e)
        } catch (e: Exception) {
            close(e)
        }
    }.buffer(Channel.UNLIMITED)

    // Non-200 from a provider: short message, never raw HTML blobs.
    private fun shortenProviderError(provider: String, code: Int, raw: String): KlieApiException {
        var msg = "[$provider] error $code. Check your API key and try again."
        runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()?.let { obj ->
            val s = obj["error"]?.jsonPrimitive?.contentOrNull
            if (!s.isNullOrEmpty()) {
                msg = "[$provider] ${s.take(300)}"
                return@let
            }
            val m = obj["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
            if (!m.isNullOrEmpty()) msg = "[$provider] ${m.take(300)}"
            return KlieApiException(code, msg)
        }
        val clean = raw.trim()
        if (clean.isNotEmpty() && clean.length < 200 && '<' !in clean) msg = "[$provider] $clean"
        return KlieApiException(code, msg)
    }

    // Character Create / Edit / Upload.

    suspend fun uploadAvatar(data: ByteArray, token: String): String {
        if (data.isEmpty() || data.size > KlieConfig.MAX_AVATAR_BYTES) {
            throw KlieApiException(413, "Image too large")
        }
        val req = authHeaders(Request.Builder().url(baseUrl("api/desktop/upload-avatar")), token)
            .header("Content-Type", "image/jpeg")
            .post(data.toRequestBody("image/jpeg".toMediaType()))
            .build()
        val (code, body) = execute(req)
        challengeOrNull(code, body)?.let { throw it }
        if (code >= 400) throw KlieApiException(code, "Upload failed")
        val url = runCatching { parseBody(body)["url"]?.jsonPrimitive?.contentOrNull }.getOrNull()
        if (!url.isNullOrEmpty()) return url
        throw KlieApiException(500, "Upload: no url returned")
    }

    suspend fun createCharacter(payload: JsonObject, token: String): JsonObject =
        post("api/desktop/characters", payload, token)

    suspend fun updateCharacter(id: String, payload: JsonObject, token: String): JsonObject =
        post("api/desktop/characters/$id", payload, token, method = "PATCH")

    suspend fun deleteCharacter(id: String, token: String) {
        val req = authHeaders(Request.Builder().url(baseUrl("api/desktop/characters/$id")), token)
            .delete()
            .build()
        val (code, body) = execute(req)
        challengeOrNull(code, body)?.let { throw it }
        if (code >= 400) throw KlieApiException(code, "Request failed")
    }

    suspend fun fetchCharacterDetail(id: String, token: String?): JsonObject =
        get("api/desktop/characters/$id", emptyMap(), token)

    suspend fun incrementCharacterPoints(characterId: String, token: String?) {
        runCatching {
            post("api/desktop/characters/$characterId/points", buildJsonObject { put("points", 1) }, token)
        }
    }

    // Me / AccountPage.

    suspend fun updateProfile(
        displayName: String? = null,
        profileImageUrl: String? = null,
        clearProfileImage: Boolean = false,
        bannerImageUrl: String? = null,
        clearBannerImage: Boolean = false,
        bio: String? = null,
        nsfwEnabled: Boolean? = null,
        token: String
    ): JsonObject {
        val body = buildJsonObject {
            if (!displayName.isNullOrBlank()) put("displayName", displayName.trim())
            if (clearProfileImage) put("profileImageUrl", "")
            else if (!profileImageUrl.isNullOrEmpty()) put("profileImageUrl", profileImageUrl)
            if (clearBannerImage) put("bannerImageUrl", "")
            else if (!bannerImageUrl.isNullOrEmpty()) put("bannerImageUrl", bannerImageUrl)
            if (bio != null) put("bio", bio)
            if (nsfwEnabled != null) put("nsfwEnabled", nsfwEnabled)
        }
        return post("api/desktop/auth/profile", body, token)
    }

    // Irreversible delete requires password re-authentication.
    suspend fun deleteAccount(token: String, password: String) {
        val body = buildJsonObject { put("password", password) }
        val req = authHeaders(Request.Builder().url(baseUrl("api/desktop/auth/delete")), token)
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()
        val (code, respBody) = execute(req)
        challengeOrNull(code, respBody)?.let { throw it }
        if (code >= 400) throw KlieApiException(code, "Delete failed")
    }

    fun base64Of(s: String): String {
        val t = s.trim()
        if (t.isEmpty()) return ""
        return android.util.Base64.encodeToString(t.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
    }

    // Short alias used by the character creator wizard.
    fun b64(s: String): String = base64Of(s)
}
