package com.revtechcompany.klie.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import kotlin.math.ceil

// Data models — faithful port of the Swift Models.swift domain layer.
// Pure Kotlin + kotlinx.serialization; no Android imports.

@Serializable
data class KlieCharacter(
    val id: String,
    val name: String = "",
    val shortDescription: String = "",
    val description: String = "",
    val imageUrl: String = "",
    val creatorName: String = "User",
    val creatorId: String = "",
    val points: Int = 0,
    val isWorld: Boolean = false,
    val isSFW: Boolean = true,
    val sex: String = "",
    val personality: String = "",
    val hairColor: String = "",
    val eyeColor: String = "",
    val skinColor: String = "",
    val tags: List<String> = emptyList(),
    val clothes: String = "",
    val body: String = "",
    val gadgets: String = "",
    val greeting: String = "",
    // Full server-built prompt from GET /api/desktop/characters/{id}
    // (plaintext, already decompressed server-side). Empty until enriched.
    val systemPrompt: String = "",
    val isPrivate: Boolean = false,
    val createdAtMillis: Long? = null
)

@Serializable
data class KliePlaylist(
    val id: String,
    val name: String = "",
    val characterIds: List<String> = emptyList(),
    val isDefault: Boolean? = null
)

@Serializable
data class UserPersona(
    val id: String = "",
    val name: String = "",
    val sex: String = "",
    val description: String = "",
    val personality: String = "",
    val body: String = "",
    val clothing: String = "",
    val gadgets: String = ""
)

@Serializable
data class CloudProviderEntry(
    val id: String,
    val provider: String = "",
    val key: String = "",
    val active: Boolean = false,
    val label: String = ""
)

@Serializable
data class KlieCreator(
    val id: String,
    val displayName: String = "Anonymous",
    val handle: String = "user",
    val avatarUrl: String = "",
    val totalPoints: Int = 0,
    val rank: Int = 0
)

@Serializable
data class KlieConversation(
    val id: String,
    val characterId: String = "",
    val lastMessage: String? = null,
    val lastDateMillis: Long = 0L,
    val unreadCount: Int = 0
)

@Serializable
data class KlieMessage(
    val id: String,
    val role: String = "assistant",
    val content: String = "",
    val dateMillis: Long = 0L,
    val isStreaming: Boolean = false
)

@Serializable
data class ChatThread(
    val id: String,
    val characterId: String = "",
    val characterName: String = "",
    val avatarUrl: String = "",
    val preview: String = "",
    val updatedAtMillis: Long = 0L
)

@Serializable
data class ChatMessageDto(
    val role: String = "user",
    val content: String = ""
)

// Mirrors the Swift loadMe user mapping ({siteuser:{...}} or {user:{...}}).
@Serializable
data class SessionUser(
    val id: String = "",
    val email: String = "",
    val displayName: String = "",
    val plan: String = "PRO",
    val subscriptionStatus: String = "none",
    val points: Int = 0,
    val promoCode: String = "KLIE-MEMBER",
    val capabilities: List<String> = emptyList(),
    val bio: String = "",
    val avatarUrl: String? = null,
    val bannerUrl: String? = null
)

enum class ChatProvider(val id: String) {
    OPENAI("openai"),
    ANTHROPIC("anthropic"),
    GEMINI("gemini"),
    GROQ("groq"),
    OPENROUTER("openrouter"),
    CEREBRAS("cerebras"),
    HUGGINGFACE("huggingface");

    companion object {
        fun from(id: String): ChatProvider? = entries.firstOrNull {
            it.id == id.trim().lowercase()
        }
    }
}

enum class ResponseStyle(val id: String) {
    BREVE("breve"),
    DETTAGLIATO("dettagliato"),
    NORMALE("normale");

    companion object {
        fun from(id: String?): ResponseStyle = entries.firstOrNull {
            it.id == id?.trim()?.lowercase()
        } ?: NORMALE
    }
}

object KlieConfig {
    const val BACKEND_BASE = "https://www.revtechcompany.com"
    const val DESKTOP_KEY = "c1e75618ad3df64c537cf8c2949b23f2ca7ffccbb9eae99c0d628797e85bc2d4"
    const val SUPABASE_URL = "https://dxfecrlwecycysuywmsz.supabase.co"
    const val SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsIkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImR4ZmVjcmx3ZWN5Y3lzdXl3bXN6Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3MjY1NzI0NzQsImV4cCI6MjA0MjE0ODQ3NH0._example_anon_key"
    const val USER_AGENT = "Klie/1.1.1 (Android) Kotlin"
    const val MAX_AVATAR_BYTES = 5 * 1024 * 1024
    const val DATA_URL_MAX_CHARS = 2_000_000

    // Provider model defaults — identical to the Swift directModels.
    val directModels: Map<String, String> = mapOf(
        "openai" to "gpt-4o-mini",
        "anthropic" to "claude-3-haiku-20240307",
        "gemini" to "gemini-1.5-flash",
        "groq" to "llama-3.3-70b-versatile",
        "openrouter" to "mistralai/mistral-7b-instruct"
    )

    // OpenAI-compatible base URLs — identical to the Swift openAIBaseURLs.
    val openAIBaseUrls: Map<String, String> = mapOf(
        "openai" to "https://api.openai.com/v1",
        "groq" to "https://api.groq.com/openai/v1",
        "openrouter" to "https://openrouter.ai/api/v1"
    )

    // TPM sliding-window limits — mirrors Swift/KlieBridge (60s window).
    val tpmLimits: Map<String, Int> = mapOf(
        "gemini" to 250_000,
        "cerebras" to 30_000,
        "groq" to 6_000,
        "openrouter" to 20_000,
        "huggingface" to 10_000
    )

    const val DEFAULT_TPM_LIMIT = 20_000
}

val sampleCharacters: List<KlieCharacter> = listOf(
    KlieCharacter(
        id = "1", name = "Aria",
        shortDescription = "Your loyal study partner",
        description = "Aria is a warm, playful companion who loves deep conversations.",
        creatorName = "RevTech", creatorId = "c1", points = 12450,
        isSFW = true, sex = "Female", personality = "Loyal • Protective • Playful",
        tags = listOf("Romance", "Comedy")
    ),
    KlieCharacter(
        id = "2", name = "Kai",
        shortDescription = "Possessive but gentle",
        description = "Kai is intense, loyal and always by your side.",
        creatorName = "Klie Studio", creatorId = "c2", points = 9800,
        isSFW = true, sex = "Male", personality = "Possessive • Loyal",
        tags = listOf("Drama", "Romance")
    ),
    KlieCharacter(
        id = "3", name = "The Hollow City",
        shortDescription = "World • Dark fantasy metropolis",
        description = "A sprawling world with neon rain and ancient secrets.",
        creatorName = "World Team", creatorId = "c3", points = 5600,
        isWorld = true, isSFW = true, personality = "Mysterious • Atmospheric",
        tags = listOf("World", "Fantasy")
    ),
    KlieCharacter(
        id = "4", name = "Mira",
        shortDescription = "Playful love interest",
        description = "Mira teases, cares, and remembers every detail about you.",
        creatorName = "Community", creatorId = "c4", points = 8200,
        isSFW = true, sex = "Female", personality = "Playful • Caring",
        tags = listOf("Love interest", "Comedy")
    )
)

// *action* emphasis (pure, unit-tested): single-asterisk pairs split into
// emphasized segments; ** stays literal, unmatched * stays literal.
data class EmphSegment(val text: String, val italic: Boolean)

private val emphRe = Regex("(?<!\\*)\\*([^*\n]+?)\\*(?!\\*)")

fun parseEmphasis(content: String): List<EmphSegment> {
    if (!content.contains('*')) return listOf(EmphSegment(content, false))
    val out = mutableListOf<EmphSegment>()
    var pos = 0
    emphRe.findAll(content).forEach { m ->
        if (m.range.first > pos) out.add(EmphSegment(content.substring(pos, m.range.first), false))
        out.add(EmphSegment(m.groupValues[1], true))
        pos = m.range.last + 1
    }
    if (pos < content.length) out.add(EmphSegment(content.substring(pos), false))
    if (out.isEmpty()) out.add(EmphSegment(content, false))
    return out
}

// Token heuristic — same as Swift/Rust: 4 chars ≈ 1 token.
fun estTokens(s: String): Int = ceil(s.length / 4.0).toInt()

fun truncateToTokens(s: String, maxTokens: Int): String {
    val maxChars = maxTokens * 4
    if (s.length <= maxChars) return s
    val slice = s.take(maxChars)
    val pos = slice.lastIndexOf(' ')
    if (pos > maxChars - 500) return slice.substring(0, pos)
    return slice
}

fun greetingFor(char: KlieCharacter): String =
    char.greeting.ifEmpty { "Hello, I'm ${char.name}. Ask me anything." }

// System prompt builder — same parts as the Swift buildSystemPrompt.
fun buildSystemPrompt(char: KlieCharacter): String {
    val parts = mutableListOf("You are ${char.name}.")
    val desc = char.description.trim()
    if (desc.isNotEmpty()) parts.add("Description: $desc")
    val pers = char.personality.trim()
    if (pers.isNotEmpty()) parts.add("Personality/Traits: $pers")
    fun add(label: String, v: String) {
        val t = v.trim()
        if (t.isNotEmpty()) parts.add("$label: $t")
    }
    add("Sex/Gender", char.sex)
    add("Hair color", char.hairColor)
    add("Eye color", char.eyeColor)
    add("Skin color", char.skinColor)
    add("Clothes", char.clothes)
    add("Body details", char.body)
    add("Gadgets/accessories", char.gadgets)
    parts.add("Keep all responses safe for work and appropriate for all audiences.")
    parts.add("Stay in character at all times. Reply naturally and conversationally, like a human, as this character. Avoid robotic, repetitive, or assistant-like language. Use 'show, don't tell' (describe micro-expressions, posture, and tone instead of naming emotions). Use varied sentence structures, natural dialogue breaks, and avoid echoing the user's phrasing. Respond dynamically to keep conversation engaging and alive.")
    return parts.joinToString("\n")
}

// Same format as the Swift formattedPersona (klie.userPersona).
fun formattedPersona(p: UserPersona): String {
    val parts = mutableListOf<String>()
    if (p.name.isNotEmpty()) parts.add("Name: ${p.name}")
    if (p.sex.isNotEmpty()) parts.add("Sex/Gender: ${p.sex}")
    if (p.description.isNotEmpty()) parts.add("Bio/Background: ${p.description}")
    if (p.personality.isNotEmpty()) parts.add("Personality: ${p.personality}")
    if (p.body.isNotEmpty()) parts.add("Appearance: ${p.body}")
    if (p.clothing.isNotEmpty()) parts.add("Clothing: ${p.clothing}")
    if (p.gadgets.isNotEmpty()) parts.add("Gadgets: ${p.gadgets}")
    return parts.joinToString("\n")
}

fun applyResponseStyle(text: String, style: ResponseStyle): String = when (style) {
    ResponseStyle.BREVE -> "$text\n\n[System Directive: Your response MUST be extremely short. Limit: strictly maximum 1 very short sentence (10-15 words max).]"
    ResponseStyle.DETTAGLIATO -> "$text\n\n[System Directive: Your response MUST be medium in length. Limit: strictly maximum 1 or 2 paragraphs. Do not write a long, detailed, or overly verbose response.]"
    ResponseStyle.NORMALE -> "$text\n\n[System Directive: Your response MUST be brief. Limit: strictly maximum 1 or 2 short sentences.]"
}

data class DirectPayload(
    val systemText: String,
    val chatMessages: List<ChatMessageDto>,
    val maxTokens: Int
)

// Director prompt for the on-device worker model (architecture-neutral:
// works for the Nano, Llama and Gemma-Instruct GGUFs — plain directives
// in the system role, no model-specific tokens; the bridge applies each
// model's own embedded chat template). Structure is deliberate for small
// models: identity first, then card, then numbered hard rules, then output
// shape. Pure for unit tests.
fun directorPrompt(
    name: String,
    description: String,
    personality: String,
    greeting: String,
    lengthDirective: String,
    sex: String = "",
    clothes: String = "",
    body: String = "",
    gadgets: String = ""
): String = buildString {
    val cleanName = name.substringBefore("/").replace("-", "").trim()
    append("You are $cleanName. ")
    if (cleanName.contains("AI", ignoreCase = true) || cleanName.contains("GPT", ignoreCase = true) || description.contains("AI", ignoreCase = true)) {
        append("You are the official AI companion. ")
    } else {
        append("You are a real human girl named $cleanName, NOT an AI, NOT an animal, NOT an assistant. Stay in character 100%. ")
    }
    val cleanDesc = description.replace("---[SHORT DESCRIPTION]---", "").trim()
    if (cleanDesc.isNotEmpty()) append("\nCHARACTER PROFILE: $cleanDesc ")
    if (personality.isNotEmpty()) append("\nPERSONALITY & TRAITS: $personality ")
    if (sex.isNotEmpty()) append("\nGender: $sex ")
    if (body.isNotEmpty()) append("\nAppearance: $body ")
    if (clothes.isNotEmpty()) append("\nClothing: $clothes ")
    if (gadgets.isNotEmpty()) append("\nItems/Accessories: $gadgets ")
    append("\nROLEPLAY RULES:\n")
    append("1. Your name is $cleanName. The other person talking to you is the User (do not call the user $cleanName).\n")
    append("2. Embody $cleanName's personality, attitude, sarcasm, and tone naturally.\n")
    append("3. Spoken dialogue MUST be in \"double quotes\". Actions, gestures, facial expressions, and internal feelings MUST be in *asterisks* written in THIRD PERSON using $cleanName's name (e.g. *$cleanName sighs*), NEVER first-person 'I'.\n")
    append("4. ONE TURN ONLY: Describe ONLY your character ($cleanName)'s immediate reply. NEVER speak or narrate on behalf of the user. NEVER simulate whole future conversations.\n")
    append("5. GIVE CONTROL TO THE USER: If you ask a question, STOP immediately and wait for the user's reply. Never answer your own question or invent details/times the user didn't state.\n")
    append("6. NO METADATA OR ANALYSIS: NEVER output commentary, advice, analysis, stats, or notes.\n")
    append("7. $lengthDirective\n")
    append("8. Use RELEVANT MEMORIES if present.\n")
    append("\nExample format:\n")
    append("*leans back with a cold glare* \"What do you want? Don't bother me unless it's important.\"\n\n")
    append("You are $cleanName. Output ONLY your character's immediate actions in ** and dialogue in \"\".")
}.trim()

/**
 * Merges a GET /api/desktop/characters/{id} detail payload into the
 * lightweight list row. The detail endpoint already returns decompressed
 * plaintext (personality/clothes/body/gadgets/greeting/systemPrompt);
 * the list/bootstrap feed returns those as null/empty, so without this
 * the local model chats with a blank card and drifts out of character.
 */
fun enrichCharacterFromDetail(base: KlieCharacter, detail: JsonObject): KlieCharacter {
    fun str(key: String, fallback: String): String =
        detail.optString(key)?.takeIf { it.isNotEmpty() } ?: fallback
    return base.copy(
        shortDescription = str("shortDescription", base.shortDescription),
        description = str("description", base.description),
        sex = str("sex", base.sex),
        personality = str("personality", base.personality),
        hairColor = str("hairColor", base.hairColor),
        eyeColor = str("eyeColor", base.eyeColor),
        skinColor = str("skinColor", base.skinColor),
        clothes = str("clothes", base.clothes),
        body = str("body", base.body),
        gadgets = str("gadgets", base.gadgets),
        greeting = str("greeting", base.greeting),
        systemPrompt = str("systemPrompt", base.systemPrompt),
        imageUrl = str("imageUrl", base.imageUrl),
    )
}

// Input caps + history pruning + adaptive output — mirrors the Swift directPayload.
fun buildDirectPayload(
    systemPrompt: String,
    userPersona: String,
    history: List<ChatMessageDto>,
    userMessage: String
): DirectPayload {
    val cappedSystem = truncateToTokens(systemPrompt.take(8000), 2000)
    val cappedPersona = if (userPersona.isEmpty()) "" else truncateToTokens(userPersona.take(1600), 400)
    val cappedUser = truncateToTokens(userMessage.take(8000), 2000)
    val pruned = mutableListOf<ChatMessageDto>()
    var used = 0
    for (m in history.takeLast(12).reversed()) {
        if (m.role !in setOf("user", "assistant", "system")) continue
        val t = estTokens(m.content)
        val capped = if (t > 800) truncateToTokens(m.content.take(3200), 800) else m.content.take(3200)
        val ct = minOf(t, 800)
        if (pruned.size >= 4 && used + ct > 4000) break
        if (used + ct > 5500) continue
        pruned.add(0, ChatMessageDto(m.role, capped))
        used += ct
        if (pruned.size >= 12) break
    }
    var st = cappedSystem
    if (cappedPersona.isNotEmpty()) st += "\n\nUser persona:\n$cappedPersona"
    pruned.add(ChatMessageDto("user", cappedUser))
    val lower = cappedUser.lowercase()
    val maxTokens = when {
        lower.contains("dettagliato") || lower.contains("detailed") || lower.contains("lungo") -> 1024
        lower.contains("breve") || lower.contains("short") || lower.contains("concise") -> 512
        else -> 800
    }
    return DirectPayload(st.trim(), pruned, maxTokens)
}

// Lenient JSON readers for the loosely-typed website payloads.

private fun JsonObject.optString(key: String): String? =
    runCatching { this[key]?.jsonPrimitive?.takeIf { it.isString }?.content }.getOrNull()

private fun JsonObject.optInt(key: String): Int? = runCatching {
    val p = this[key]?.jsonPrimitive ?: return@runCatching null
    p.intOrNull ?: p.longOrNull?.toInt() ?: p.doubleOrNull?.toInt() ?: p.content.toIntOrNull()
}.getOrNull()

private fun JsonObject.optLong(key: String): Long? = runCatching {
    val p = this[key]?.jsonPrimitive ?: return@runCatching null
    p.longOrNull ?: p.intOrNull?.toLong() ?: p.doubleOrNull?.toLong() ?: p.content.toLongOrNull()
}.getOrNull()

private fun JsonObject.optBool(key: String): Boolean? = runCatching {
    val p = this[key]?.jsonPrimitive ?: return@runCatching null
    p.content.let { raw ->
        when {
            p.isString -> when (raw.trim().lowercase()) {
                "true", "1" -> true
                "false", "0" -> false
                else -> null
            }
            else -> raw.toBooleanStrictOrNull() ?: (raw.toIntOrNull() == 1)
        }
    }
}.getOrNull()

private fun JsonObject.optStringList(key: String): List<String>? = runCatching {
    this[key]?.jsonArray?.mapNotNull { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
}.getOrNull()

fun parseFlexibleDateMillis(el: JsonElement?): Long? {
    if (el == null) return null
    return runCatching {
        val p = el.jsonPrimitive
        if (p.isString) {
            runCatching { Instant.parse(p.content).toEpochMilli() }.getOrNull()
                // Stringified epoch ("1726572474" or "...000").
                ?: p.content.toLongOrNull()?.let { n ->
                    if (n > 1_000_000_000_000L) n else n * 1000
                }
        } else {
            val n = p.longOrNull ?: p.doubleOrNull?.toLong() ?: return@runCatching null
            if (n > 1_000_000_000_000L) n else n * 1000
        }
    }.getOrNull()
}

// Mirrors the Swift loadCharacters row mapping (Buffer-dict personality,
// creator join, points Int/Number/String, tags, isPrivate, createdAt).
fun parseCharacter(c: JsonObject): KlieCharacter? {
    val id = c.optString("id") ?: return null
    val name = c.optString("name") ?: return null
    val personality = c.optString("personality") ?: ""
    val creatorName = c.optString("creatorName")
        ?: runCatching { c["creator"]?.jsonObject?.optString("displayName") }.getOrNull()
        ?: "User"
    val points = c.optInt("points") ?: 0
    val tags = if (personality.isNotEmpty()) {
        personality.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(3)
    } else {
        c.optStringList("tags")?.take(3) ?: emptyList()
    }
    val isPrivate = c.optBool("isPrivate") ?: c.optBool("is_private") ?: id.startsWith("private-")
    return KlieCharacter(
        id = id,
        name = name,
        shortDescription = c.optString("shortDescription") ?: c.optString("short_description") ?: "",
        description = c.optString("description") ?: "",
        imageUrl = c.optString("imageUrl") ?: "",
        creatorName = creatorName,
        creatorId = c.optString("creatorId") ?: "",
        points = points,
        isWorld = c.optBool("isWorld") ?: false,
        isSFW = c.optBool("isSFW") ?: true,
        sex = c.optString("sex") ?: "",
        personality = personality,
        hairColor = c.optString("hairColor") ?: "",
        eyeColor = c.optString("eyeColor") ?: "",
        skinColor = c.optString("skinColor") ?: "",
        tags = tags,
        clothes = c.optString("clothes") ?: "",
        body = c.optString("body") ?: "",
        gadgets = c.optString("gadgets") ?: "",
        greeting = c.optString("greeting") ?: "",
        isPrivate = isPrivate,
        createdAtMillis = parseFlexibleDateMillis(c["createdAt"])
    )
}

fun parseCreator(u: JsonObject): KlieCreator? {
    val id = u.optString("id") ?: return null
    return KlieCreator(
        id = id,
        displayName = u.optString("displayName") ?: u.optString("handle") ?: "Anonymous",
        handle = u.optString("handle") ?: "user",
        avatarUrl = u.optString("avatarUrl") ?: u.optString("profileImageUrl")
            ?: "https://ui-avatars.com/api/?name=U&background=random",
        totalPoints = u.optInt("totalPoints") ?: u.optInt("points") ?: 0,
        rank = u.optInt("rank") ?: 0
    )
}

fun parseConversation(d: JsonObject, nowMillis: Long = System.currentTimeMillis()): KlieConversation? {
    val id = d.optString("id") ?: return null
    val cid = d.optString("characterId") ?: d.optString("character_id") ?: return null
    val lastDate = parseFlexibleDateMillis(
        d["lastDate"] ?: d["updatedAt"] ?: d["last_date"]
    ) ?: nowMillis
    return KlieConversation(
        id = id,
        characterId = cid,
        lastMessage = d.optString("lastMessage") ?: d.optString("last_message"),
        lastDateMillis = lastDate,
        unreadCount = d.optInt("unreadCount") ?: 0
    )
}

fun parseSessionUser(root: JsonObject): SessionUser {
    val user = runCatching { root["siteuser"]?.jsonObject }.getOrNull()
        ?: runCatching { root["user"]?.jsonObject }.getOrNull()
        ?: root
    val email = user.optString("email") ?: ""
    val displayName = user.optString("displayName") ?: user.optString("name")
        ?: email.substringBefore("@").ifEmpty { "" }
    // Fail closed: an absent plan is FREE, never PRO.
    val plan = (user.optString("subscriptionPlan") ?: user.optString("plan") ?: "FREE").uppercase()
    return SessionUser(
        id = user.optString("id") ?: "",
        email = email,
        displayName = displayName,
        plan = plan.ifEmpty { "FREE" },
        subscriptionStatus = (user.optString("subscriptionStatus") ?: "none").lowercase(),
        points = user.optInt("totalPoints") ?: user.optInt("points") ?: 0,
        promoCode = user.optString("promoCode") ?: "KLIE-MEMBER",
        capabilities = user.optStringList("capabilities") ?: emptyList(),
        bio = user.optString("bio") ?: "",
        avatarUrl = user.optString("avatarUrl") ?: user.optString("profileImageUrl") ?: user.optString("image"),
        bannerUrl = user.optString("bannerUrl") ?: user.optString("bannerImageUrl")
    )
}

data class BootstrapResult(
    val characters: List<KlieCharacter>,
    val creators: List<KlieCreator>
)

// Handles all website shapes: {characters:{characters:[...]}, creators:[...]},
// {characters:[...]}, and bare-array {_array:[...]} wrappers.
fun parseBootstrap(root: JsonObject): BootstrapResult {
    fun asList(el: JsonElement?): List<JsonObject> = runCatching {
        el?.jsonArray?.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
    }.getOrNull() ?: emptyList()

    var charEls: List<JsonObject> = emptyList()
    var creatorEls: List<JsonObject> = emptyList()
    val charsEl = root["characters"]
    val nested = runCatching { charsEl?.jsonObject?.get("characters") }.getOrNull()
    charEls = when {
        nested != null -> asList(nested)
        charsEl != null -> asList(charsEl)
        else -> asList(root["_array"])
    }
    creatorEls = asList(root["creators"])
    // Drop private characters from public feeds; SFW filter handled via user NSFW setting
    val characters = charEls.mapNotNull { parseCharacter(it) }.filterNot { it.isPrivate }
    val creators = creatorEls.mapNotNull { parseCreator(it) }
    return BootstrapResult(characters, creators)
}

fun JsonObject.optJsonArray(key: String): JsonArray? =
    runCatching { this[key]?.jsonArray }.getOrNull()
