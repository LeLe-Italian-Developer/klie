package com.revtechcompany.klie.data

import android.content.Context
import kotlinx.coroutines.flow.Flow

/**
 * Local-chat entry point used by the chat UI. Thin in-process wrapper over
 * [LlamaEngine]: generation runs on Dispatchers.IO inside [LlamaEngine.chat]
 * and every native failure surfaces as an IOException (never a native abort
 * — see klie_llama.cpp), so a dead engine is a retryable error, not a crash.
 *
 * (An earlier revision planned an isolated `:llama` service process here;
 * the manifest ships no such service, so the indirection would crash on
 * bind. In-process delegation keeps the single-process model the rest of
 * the app assumes.)
 */
object LlamaClient {

    fun generate(
        context: Context,
        systemText: String,
        roles: Array<String>,
        texts: Array<String>,
        userMsg: String,
        maxTokens: Int = 512,
        characterId: String = "",
        checkpointId: String = "",
        contentMode: String = "sfw"
    ): Flow<String> {
        val hist = roles.zip(texts) { role, text ->
            ChatMessageDto(role = role, content = text)
        }
        return LlamaEngine.chat(
            systemPrompt = systemText,
            history = hist,
            userMessage = userMsg,
            maxTokens = maxTokens,
            characterId = characterId,
            checkpointId = checkpointId,
            contentMode = contentMode
        )
    }
}
