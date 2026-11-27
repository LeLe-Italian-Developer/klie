package com.revtechcompany.klie.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Offline memory/lore/checkpoint store for on-device chat. File-backed
 * (filesDir/memories, filesDir/lore, filesDir/checkpoints), bounded, and
 * failure-swallowed: storage errors degrade to empty results, never
 * crashes — a broken disk must not take chat down.
 *
 * Tag protocol (shared with the director prompt): the model appends
 * `<save_memory>fact</save_memory>` or
 * `<save_location>Title: name\nDescription: details</save_location>` at the
 * end of a turn. The chat pipeline extracts them after generation and hides
 * them from display (see [hideTagBlocks] for the streaming path).
 */

@Serializable
data class MemoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val content: String = "",
)

@Serializable
data class LoreEntry(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val description: String = "",
)

@Serializable
data class TurnRecord(
    val user: String = "",
    val assistant: String = "",
    val atMillis: Long = System.currentTimeMillis(),
)

@Serializable
data class CheckpointData(
    val id: String = UUID.randomUUID().toString(),
    val threadId: String = "",
    val characterId: String = "",
    val characterName: String = "",
    val name: String = "Checkpoint",
    val createdAt: Long = System.currentTimeMillis(),
    val messages: List<KlieMessage> = emptyList(),
    val memories: List<MemoryEntry> = emptyList(),
    val lore: List<LoreEntry> = emptyList(),
)

private val storeJson = Json { ignoreUnknownKeys = true }

object MemoryStore {

    private const val MAX_MEMORIES = 100
    private const val MAX_LORE = 50
    private const val MAX_TURNS = 20
    private const val MAX_CHECKPOINTS_PER_THREAD = 10

    // ---- pure tag parsing (unit-tested) ----

    private val openMem = Regex("<save_memory\\s*>")
    private val closeMem = Regex("</save_memory\\s*>")
    private val openLoc = Regex("<save_location\\s*>")
    private val closeLoc = Regex("</save_location\\s*>")

    /**
     * Splits raw model output into display text + saved facts. Closed
     * `<save_memory>…</save_memory>` pairs are extracted; a trailing
     * unclosed opener captures to end-of-text (the model often stops before
     * the closer); stray closers are stripped. Display text never contains
     * tag fragments.
     */
    fun extractSavedMemories(raw: String): Pair<String, List<String>> {
        if (!raw.contains("save_memory")) return raw to emptyList()
        val saved = mutableListOf<String>()
        val sb = StringBuilder()
        var pos = 0
        while (true) {
            val open = openMem.find(raw, pos) ?: break
            sb.append(raw.substring(pos, open.range.first))
            val close = closeMem.find(raw, open.range.last + 1)
            val body = if (close != null) {
                pos = close.range.last + 1
                raw.substring(open.range.last + 1, close.range.first)
            } else {
                // Unclosed trailing opener: everything after it is the fact.
                pos = raw.length
                raw.substring(open.range.last + 1)
            }
            val fact = body.trim()
            if (fact.isNotEmpty()) saved.add(fact.take(500))
            sb.append(' ')
        }
        sb.append(raw.substring(pos))
        val clean = closeMem.replace(sb.toString(), " ")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
        return clean to saved
    }

    /**
     * Splits raw model output into display text + saved (title, desc) lore.
     * Same open/close/trailing rules as [extractSavedMemories]; the body is
     * parsed as `Title: …` / `Description: …` lines (falling back to
     * first-line = title, rest = description).
     */
    fun extractSavedLocations(raw: String): Pair<String, List<Pair<String, String>>> {
        if (!raw.contains("save_location")) return raw to emptyList()
        val saved = mutableListOf<Pair<String, String>>()
        val sb = StringBuilder()
        var pos = 0
        while (true) {
            val open = openLoc.find(raw, pos) ?: break
            sb.append(raw.substring(pos, open.range.first))
            val close = closeLoc.find(raw, open.range.last + 1)
            val body = if (close != null) {
                pos = close.range.last + 1
                raw.substring(open.range.last + 1, close.range.first)
            } else {
                pos = raw.length
                raw.substring(open.range.last + 1)
            }.trim()
            if (body.isNotEmpty()) saved.add(parseLocation(body))
            sb.append(' ')
        }
        sb.append(raw.substring(pos))
        val clean = closeLoc.replace(sb.toString(), " ")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
        return clean to saved
    }

    private fun parseLocation(body: String): Pair<String, String> {
        var title = ""
        val descLines = mutableListOf<String>()
        body.lines().forEach { line ->
            val t = line.trim()
            when {
                t.startsWith("Title:", ignoreCase = true) ->
                    title = t.substringAfter(":").trim()
                t.startsWith("Description:", ignoreCase = true) ->
                    descLines.add(t.substringAfter(":").trim())
                t.isNotEmpty() -> descLines.add(t)
            }
        }
        if (title.isEmpty()) {
            title = descLines.removeFirstOrNull().orEmpty()
        }
        return title.take(120) to descLines.joinToString("\n").take(800)
    }

    /**
     * Streaming display filter: hides tag blocks while tokens arrive (the
     * raw stream is kept for the end-of-turn extract above). Complete blocks
     * are removed; a trailing unclosed opener cuts to end-of-text (more
     * content is still arriving); stray closers are stripped.
     * Also strips internal leaks: diff markers, System Notes, [INST], etc.
     */
    fun hideTagBlocks(streamed: String): String {
        var out = streamed
        if (out.contains("save_memory") || out.contains("save_location")) {
            out = Regex("<save_memory\\s*>.*?</save_memory\\s*>", RegexOption.DOT_MATCHES_ALL)
                .replace(out, " ")
            out = Regex("<save_location\\s*>.*?</save_location\\s*>", RegexOption.DOT_MATCHES_ALL)
                .replace(out, " ")
            // Trailing unclosed block: cut from the opener (rest still streaming).
            val cutIdx = listOf(out.lastIndexOf("<save_memory"), out.lastIndexOf("<save_location"))
                .filter { it >= 0 }.minOrNull()
            if (cutIdx != null) out = out.substring(0, cutIdx)
            out = closeMem.replace(out, " ")
            out = closeLoc.replace(out, " ")
        }
        return cleanMetaNoise(out).trimEnd()
    }

    /**
     * Cleans internal LLM leaks: System Notes, markdown divider note blocks,
     * diff markers (e.g. `+ user:`, `- user:`, `-> "..."`), and [INST] tags.
     */
    fun cleanMetaNoise(text: String): String {
        var res = text
        // Strip [INST] and [/INST] tokens
        res = res.replace("\\[/?INST\\]".toRegex(RegexOption.IGNORE_CASE), "")
        res = res.replace("<\\|[^>]*\\|>".toRegex(), "")

        // Truncate at user turn hallucinations or meta commentary
        val stopPhrases = listOf(
            "\nUser:", "\nuser:", "\n[INST]",
            "*the user says", "*the user asks",
            "*the user replies", "*the user looks",
            "*the user", "*the other person",
            "*Now it's your turn", "*Now it’s your turn",
            "**RELEVANT FACT:", "RELEVANT FACT:",
            "*Since I'm in the role", "*Since I’m in the role"
        )
        for (sp in stopPhrases) {
            val idx = res.indexOf(sp, ignoreCase = true)
            if (idx >= 0) {
                res = res.substring(0, idx)
            }
        }

        // Strip markdown code blocks containing json or state dicts
        res = Regex("(?s)```(?:json)?\\s*\\{.*?\\}\\s*```").replace(res, "")
        // Strip unclosed json code blocks at end of stream
        res = Regex("(?s)```(?:json)?\\s*\\{.*$").replace(res, "")

        // Strip diff-like prompt leak lines & raw attribute lines
        res = res.lines().filterNot { line ->
            val trimmed = line.trim()
            val lower = trimmed.lowercase()
            lower.startsWith("- user:") ||
            lower.startsWith("+ user:") ||
            lower.startsWith("- assistant:") ||
            lower.startsWith("+ assistant:") ||
            trimmed.startsWith("-> \"") ||
            lower.startsWith("system note:") ||
            lower.startsWith("note:") ||
            lower.startsWith("scene summary:") ||
            lower.startsWith("scene analysis:") ||
            lower.startsWith("the user has initiated") ||
            lower.startsWith("the interaction remains") ||
            lower.startsWith("the interaction starts") ||
            lower.startsWith("interaction note:") ||
            lower.startsWith("aggro:") ||
            lower.startsWith("attractiveness:") ||
            lower.startsWith("sex:") ||
            lower.startsWith("hair color:") ||
            lower.startsWith("eye color:") ||
            lower.startsWith("skin color:") ||
            lower.startsWith("skin c") ||
            lower.startsWith(": #") ||
            (trimmed.startsWith("A:") && (line.contains("B:") || text.contains("\nB:")))
        }.joinToString("\n")

        // Strip trailing or isolated --- System Note: ... --- blocks
        res = Regex("(?s)---+\\s*System Note:.*?---*", RegexOption.IGNORE_CASE).replace(res, "")
        res = Regex("(?s)System Note:.*$", RegexOption.IGNORE_CASE).replace(res, "")
        res = Regex("(?s)---+\\s*Note:.*?---*", RegexOption.IGNORE_CASE).replace(res, "")

        // Remove orphan trailing markdown horizontal rules
        res = Regex("(?m)^\\s*---+\\s*$").replace(res, "")

        // Normalize multiple blank lines
        res = res.replace(Regex("\\n{3,}"), "\n\n")
        return res
    }

    // ---- persisted memories / lore ----

    fun getMemories(context: Context, characterId: String, threadId: String = ""): List<MemoryEntry> =
        readList(memFile(context, threadId.ifEmpty { characterId }))

    fun addMemory(context: Context, characterId: String, title: String, content: String, threadId: String = "") {
        runCatching {
            val clean = content.trim().take(500)
            if (clean.isEmpty()) return
            val f = memFile(context, threadId.ifEmpty { characterId })
            val list = (listOf(
                MemoryEntry(title = title.trim().take(120).ifEmpty { "Memory" }, content = clean)
            ) + readList<MemoryEntry>(f))
                .distinctBy { it.content.lowercase() }
                .take(MAX_MEMORIES)
            writeList(f, list)
        }
    }

    fun updateMemory(context: Context, characterId: String, id: String, title: String, content: String, threadId: String = "") {
        runCatching {
            val f = memFile(context, threadId.ifEmpty { characterId })
            writeList(f, readList<MemoryEntry>(f).map {
                if (it.id == id) it.copy(
                    title = title.trim().take(120).ifEmpty { it.title },
                    content = content.trim().take(500).ifEmpty { it.content },
                ) else it
            })
        }
    }

    fun removeMemory(context: Context, characterId: String, id: String, threadId: String = "") {
        runCatching {
            val f = memFile(context, threadId.ifEmpty { characterId })
            writeList(f, readList<MemoryEntry>(f).filterNot { it.id == id })
        }
    }

    fun clearMemories(context: Context, characterId: String, threadId: String = "") {
        runCatching { memFile(context, threadId.ifEmpty { characterId }).delete() }
    }

    fun getLore(context: Context, characterId: String, threadId: String = ""): List<LoreEntry> =
        readList(loreFile(context, threadId.ifEmpty { characterId }))

    fun saveLocation(context: Context, characterId: String, name: String, description: String, threadId: String = "") {
        runCatching {
            val cleanName = name.trim().take(120)
            if (cleanName.isEmpty()) return
            val f = loreFile(context, threadId.ifEmpty { characterId })
            val list = (listOf(
                LoreEntry(name = cleanName, description = description.trim().take(800))
            ) + readList<LoreEntry>(f))
                .distinctBy { it.name.lowercase() }
                .take(MAX_LORE)
            writeList(f, list)
        }
    }

    fun removeLore(context: Context, characterId: String, id: String, threadId: String = "") {
        runCatching {
            val f = loreFile(context, threadId.ifEmpty { characterId })
            writeList(f, readList<LoreEntry>(f).filterNot { it.id == id })
        }
    }

    // ---- turn history + offline recall ----

    fun noteTurn(context: Context, characterId: String, characterName: String, user: String, assistant: String, threadId: String = "") {
        runCatching {
            val key = threadId.ifEmpty { characterId }
            if (key.isEmpty()) return
            val f = turnsFile(context, key)
            val turns = (readList<TurnRecord>(f) + TurnRecord(
                user = user.trim().take(600),
                assistant = assistant.trim().take(800),
                atMillis = System.currentTimeMillis(),
            )).takeLast(MAX_TURNS)
            writeList(f, turns)
        }
    }

    /**
     * Keyword recall for the system prompt (no embeddings on-device):
     * memories + recent turns overlapping the query's significant words.
     * Capped (~800 chars) so the on-device prompt budget holds.
     */
    fun relevantBlock(context: Context, characterId: String, query: String, threadId: String = ""): String {
        val key = threadId.ifEmpty { characterId }
        if (key.isEmpty() || query.isBlank()) return ""
        return runCatching {
            val words = query.lowercase().split(Regex("[^a-z0-9]+"))
                .filter { it.length > 3 }.toSet()
            if (words.isEmpty()) return@runCatching ""
            val memHits = readList<MemoryEntry>(memFile(context, key))
                .filter { m -> words.any { w -> m.content.lowercase().contains(w) } }
                .take(3)
            val turnHits = readList<TurnRecord>(turnsFile(context, key))
                .filter { t ->
                    words.any { w ->
                        t.user.lowercase().contains(w) || t.assistant.lowercase().contains(w)
                    }
                }.takeLast(2)
            if (memHits.isEmpty() && turnHits.isEmpty()) return@runCatching ""
            buildString {
                append("RELEVANT MEMORIES:\n")
                memHits.forEach { append("- ${it.content}\n") }
                turnHits.forEach {
                    append("- user: ${it.user.take(200)}\n")
                }
            }.take(800).trim()
        }.getOrDefault("")
    }

    // ---- checkpoints ----

    fun createCheckpoint(
        context: Context,
        threadId: String,
        characterId: String,
        characterName: String,
        name: String,
        messages: List<KlieMessage>,
    ) {
        runCatching {
            val dir = File(File(context.applicationContext.filesDir, "checkpoints"), safeId(threadId))
            dir.mkdirs()
            val cp = CheckpointData(
                threadId = threadId,
                characterId = characterId,
                characterName = characterName,
                name = name.trim().take(80).ifEmpty { "Checkpoint" },
                messages = messages.takeLast(100),
                memories = getMemories(context, characterId, threadId),
                lore = getLore(context, characterId, threadId),
            )
            File(dir, "${cp.id}.json").writeText(storeJson.encodeToString(cp))
            // Evict oldest beyond the cap.
            dir.listFiles { f -> f.extension == "json" }
                ?.sortedBy { it.lastModified() }
                ?.dropLast(MAX_CHECKPOINTS_PER_THREAD)
                ?.forEach { runCatching { it.delete() } }
        }
    }

    fun listCheckpoints(context: Context, threadId: String): List<CheckpointData> = runCatching {
        val dir = File(File(context.applicationContext.filesDir, "checkpoints"), safeId(threadId))
        dir.listFiles { f -> f.extension == "json" }
            ?.mapNotNull { f -> runCatching { storeJson.decodeFromString<CheckpointData>(f.readText()) }.getOrNull() }
            ?.sortedByDescending { it.createdAt }
            .orEmpty()
    }.getOrDefault(emptyList())

    fun deleteCheckpoint(context: Context, threadId: String, id: String) {
        runCatching {
            val dir = File(File(context.applicationContext.filesDir, "checkpoints"), safeId(threadId))
            File(dir, "${safeId(id)}.json").delete()
        }
    }

    fun restoreCheckpoint(context: Context, cp: CheckpointData) {
        runCatching {
            val key = cp.threadId.ifEmpty { cp.characterId }
            if (key.isNotEmpty()) {
                writeList(memFile(context, key), cp.memories.take(MAX_MEMORIES))
                writeList(loreFile(context, key), cp.lore.take(MAX_LORE))
            }
        }
    }

    // ---- per-thread persona isolation ----

    fun getThreadPersona(context: Context, threadId: String): UserPersona? = runCatching {
        if (threadId.isEmpty()) return null
        val f = personaFile(context, threadId)
        if (!f.exists()) return null
        storeJson.decodeFromString<UserPersona>(f.readText())
    }.getOrNull()

    fun saveThreadPersona(context: Context, threadId: String, persona: UserPersona) {
        runCatching {
            if (threadId.isEmpty()) return
            val f = personaFile(context, threadId)
            f.parentFile?.mkdirs()
            f.writeText(storeJson.encodeToString(persona))
        }
    }

    fun formatPersonaForPrompt(p: UserPersona?): String {
        if (p == null || p.name.isBlank()) return ""
        val parts = mutableListOf<String>()
        if (p.name.isNotBlank()) parts.add("Name: ${p.name.trim()}")
        if (p.sex.isNotBlank()) parts.add("Sex/Gender: ${p.sex.trim()}")
        if (p.description.isNotBlank()) parts.add("Bio/Background: ${p.description.trim()}")
        if (p.personality.isNotBlank()) parts.add("Personality: ${p.personality.trim()}")
        if (p.body.isNotBlank()) parts.add("Appearance: ${p.body.trim()}")
        if (p.clothing.isNotBlank()) parts.add("Clothing: ${p.clothing.trim()}")
        if (p.gadgets.isNotBlank()) parts.add("Gadgets: ${p.gadgets.trim()}")
        return parts.joinToString("\n")
    }

    // ---- io helpers ----

    private fun personaFile(context: Context, threadId: String): File =
        File(File(context.applicationContext.filesDir, "personas").apply { mkdirs() }, "${safeId(threadId)}.json")

    private fun memFile(context: Context, key: String): File =
        File(File(context.applicationContext.filesDir, "memories").apply { mkdirs() }, "${safeId(key)}.json")

    private fun loreFile(context: Context, key: String): File =
        File(File(context.applicationContext.filesDir, "lore").apply { mkdirs() }, "${safeId(key)}.json")

    private fun turnsFile(context: Context, key: String): File =
        File(File(context.applicationContext.filesDir, "memories").apply { mkdirs() }, "${safeId(key)}.turns.json")

    private fun safeId(id: String): String =
        id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(64).ifEmpty { "x" }

    private inline fun <reified T> readList(f: File): List<T> = runCatching {
        if (!f.exists()) return emptyList()
        storeJson.decodeFromString<List<T>>(f.readText())
    }.getOrDefault(emptyList())

    private inline fun <reified T> writeList(f: File, list: List<T>) {
        runCatching {
            f.parentFile?.mkdirs()
            f.writeText(storeJson.encodeToString(list))
        }
    }
}
