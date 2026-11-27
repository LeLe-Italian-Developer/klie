package com.revtechcompany.klie.data

import android.content.Context

/**
 * State machine stream parser for RT1-Nano tokens:
 * Lookahead on "<|" to isolate structural control tokens from user-visible narrative text:
 * - <|rag_query|> ... <|end_rag|> -> Suspends emission, queries SQLite RAG, resumes incremental stream
 * - <|memory_delta|> ... <|end_delta|> -> Ends UI stream, accumulates silently, commits to SQLite RAG
 * - <|end_segment|> -> Terminates generation loop
 */
class Rt1StreamParser(
    private val context: Context,
    private val checkpointId: String,
    private val onVisibleText: (String) -> Unit,
    private val onRagQuery: (String) -> String,
    private val onComplete: () -> Unit
) {
    enum class State {
        CHAT_STREAMING,
        AGENTIC_RAG_WAIT,
        MEMORY_EXTRACTION,
        TURN_COMPLETE
    }

    private var state = State.CHAT_STREAMING
    private val lookaheadBuffer = StringBuilder()
    private val tagAccumulator = StringBuilder()
    private var hasEmittedVisibleText = false

    fun processPiece(piece: String) {
        if (state == State.TURN_COMPLETE) return

        var i = 0
        while (i < piece.length) {
            val c = piece[i]

            when (state) {
                State.CHAT_STREAMING -> {
                    if (lookaheadBuffer.isNotEmpty()) {
                        lookaheadBuffer.append(c)
                        val curr = lookaheadBuffer.toString()
                        if (curr.endsWith(">")) {
                            // Check complete tag
                            handleTag(curr)
                            lookaheadBuffer.clear()
                        } else if (!isTagPrefix(curr)) {
                            // False alarm (e.g. "<3" or random bracket)
                            onVisibleText(curr)
                            lookaheadBuffer.clear()
                        }
                    } else if (c == '<') {
                        lookaheadBuffer.append(c)
                    } else {
                        hasEmittedVisibleText = true
                        onVisibleText(c.toString())
                    }
                }

                State.AGENTIC_RAG_WAIT -> {
                    tagAccumulator.append(c)
                    val curr = tagAccumulator.toString()
                    if (curr.contains("<|end_rag|>")) {
                        val queryText = curr.substringBefore("<|end_rag|>").trim()
                        val ragResults = onRagQuery(queryText)
                        tagAccumulator.clear()
                        state = State.CHAT_STREAMING
                        // Emit retrieved RAG context if applicable
                        if (ragResults.isNotBlank()) {
                            onVisibleText("\n[Ricordo recuperato: $ragResults]\n")
                        }
                    }
                }

                State.MEMORY_EXTRACTION -> {
                    tagAccumulator.append(c)
                    val curr = tagAccumulator.toString()
                    if (curr.contains("<|end_delta|>")) {
                        val deltaText = curr.substringBefore("<|end_delta|>").trim()
                        commitMemoryDelta(deltaText)
                        tagAccumulator.clear()
                        state = State.CHAT_STREAMING
                    }
                }

                State.TURN_COMPLETE -> {
                    return
                }
            }
            i++
        }
    }

    private fun isTagPrefix(str: String): Boolean {
        val tags = listOf(
            "<|rag_query|>",
            "<|end_rag|>",
            "<|memory_delta|>",
            "<|end_delta|>",
            "<|end_segment|>",
            "<|location|>",
            "<|user|>",
            "<|bot|>"
        )
        return tags.any { it.startsWith(str) }
    }

    private fun handleTag(tag: String) {
        when {
            tag.contains("<|rag_query|>") -> {
                state = State.AGENTIC_RAG_WAIT
                tagAccumulator.clear()
            }
            tag.contains("<|memory_delta|>") -> {
                if (hasEmittedVisibleText) {
                    state = State.MEMORY_EXTRACTION
                    tagAccumulator.clear()
                }
                // If no visible text was emitted yet, ignore leading <|memory_delta|> false trigger
            }
            tag.contains("<|end_segment|>") || tag.contains("<|user|>") -> {
                state = State.TURN_COMPLETE
                onComplete()
            }
            else -> {
                // Other tag or untracked: pass to UI if not an internal anchor
                if (!tag.startsWith("<|")) {
                    onVisibleText(tag)
                }
            }
        }
    }

    private fun commitMemoryDelta(deltaText: String) {
        if (deltaText.isBlank()) return
        val lines = deltaText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        for (line in lines) {
            if (line.startsWith("location:", ignoreCase = true)) {
                val loc = line.substringAfter(":").trim()
                AgenticRagManager.updateLocation(context, checkpointId, loc)
                // Also mirror to MemoryStore so it instantly appears in the UI Locations sheet
                MemoryStore.saveLocation(context, checkpointId, "Current Location", loc, threadId = checkpointId)
            } else {
                val content = line.removePrefix("-").trim()
                if (content.isNotEmpty()) {
                    AgenticRagManager.insertMemory(context, checkpointId, content)
                    // Also mirror to MemoryStore so it instantly appears in the UI Memories list
                    MemoryStore.addMemory(context, checkpointId, "Auto-saved Memory", content, threadId = checkpointId)
                }
            }
        }
    }

    fun flush() {
        if (lookaheadBuffer.isNotEmpty()) {
            val remaining = lookaheadBuffer.toString()
            lookaheadBuffer.clear()
            if (state == State.CHAT_STREAMING) {
                onVisibleText(remaining)
            }
        }
        if (state == State.MEMORY_EXTRACTION && tagAccumulator.isNotEmpty()) {
            commitMemoryDelta(tagAccumulator.toString().substringBefore("<|end_delta|>").trim())
            tagAccumulator.clear()
        }
    }
}
