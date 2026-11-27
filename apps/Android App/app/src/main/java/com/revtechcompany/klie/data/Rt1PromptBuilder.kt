package com.revtechcompany.klie.data

import android.content.Context

/**
 * RT1-Nano Prompt Builder:
 * Assembles input strings strictly conforming to the structural hierarchy:
 *
 * <|sys_anchor|>
 * [Scheda personaggio, stile e direttive fisse]
 * <|content_mode|> [sfw | nsfw]
 * <|checkpoint_id|> [ID del checkpoint attivo]
 * <|location|> [Luogo attuale e dettagli ambientali]
 * <|memory|>
 * [Chunk di memoria recuperati dal RAG SQLite legati al checkpoint attivo]
 * (Optional previous turns: <|user|> ... <|bot|> ...)
 * <|user|>
 * [Messaggio corrente dell'utente]
 * <|bot|>
 */
object Rt1PromptBuilder {

    fun build(
        context: Context,
        systemDirective: String,
        contentMode: String = "sfw", // "sfw" or "nsfw"
        checkpointId: String,
        locationFallback: String = "",
        userMessage: String,
        history: List<ChatMessageDto> = emptyList()
    ): String {
        val sb = StringBuilder()

        // 1. <|sys_anchor|>
        sb.append("<|sys_anchor|>\n")
        sb.append(systemDirective.trim()).append("\n")

        // 2. <|content_mode|>
        val mode = if (contentMode.equals("nsfw", ignoreCase = true)) "nsfw" else "sfw"
        sb.append("<|content_mode|> ").append(mode).append("\n")

        // 3. <|checkpoint_id|>
        val safeCheckpointId = checkpointId.ifBlank { "cp_default" }
        sb.append("<|checkpoint_id|> ").append(safeCheckpointId).append("\n")

        // 4. <|location|>
        val loc = AgenticRagManager.getLocation(context, safeCheckpointId).ifBlank { locationFallback.trim() }
        val finalLoc = if (loc.isNotBlank()) loc else "Sconosciuto"
        sb.append("<|location|> ").append(finalLoc).append("\n")

        // 5. <|memory|> (search relevant + recent memories)
        val relevantMemories = AgenticRagManager.searchMemories(context, safeCheckpointId, userMessage, limit = 3)
        val recentMemories = AgenticRagManager.getRecentMemories(context, safeCheckpointId, limit = 4)
        val allMemories = (relevantMemories + recentMemories).distinct().take(5)

        if (allMemories.isNotEmpty()) {
            sb.append("<|memory|>\n")
            allMemories.forEach { chunk ->
                sb.append("- ").append(chunk.trim()).append("\n")
            }
        }

        // 6. Recent conversation turns (if any)
        if (history.isNotEmpty()) {
            val recentTurns = history.takeLast(6)
            for (msg in recentTurns) {
                if (msg.role == "user") {
                    sb.append("<|user|>\n").append(msg.content.trim()).append("\n")
                } else if (msg.role == "assistant" && msg.content.isNotBlank()) {
                    val cleaned = stripOocMeta(msg.content)
                    if (cleaned.isNotBlank()) {
                        sb.append("<|bot|>\n").append(cleaned).append("\n")
                    }
                }
            }
        }

        // 7. <|user|>
        sb.append("<|user|>\n")
        sb.append(userMessage.trim()).append("\n")

        // 8. <|bot|>
        sb.append("<|bot|>\n")

        return sb.toString()
    }

    private fun stripOocMeta(text: String): String {
        return text.lines()
            .filterNot { line ->
                val l = line.lowercase()
                l.contains("first bot") ||
                    l.contains("choose your name") ||
                    l.startsWith("(ooc:") ||
                    l.startsWith("[ooc:")
            }
            .joinToString("\n")
            .trim()
    }
}
