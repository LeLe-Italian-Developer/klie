package com.revtechcompany.klie.ui

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.asPaddingValues

import kotlinx.coroutines.delay

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.window.Dialog
import androidx.activity.compose.BackHandler
import androidx.compose.ui.zIndex
import com.revtechcompany.klie.data.UserPersona

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.revtechcompany.klie.data.ChatMessageDto
import com.revtechcompany.klie.data.ChatThread
import com.revtechcompany.klie.data.KlieApi
import com.revtechcompany.klie.data.KlieCharacter
import com.revtechcompany.klie.data.KlieMessage
import com.revtechcompany.klie.data.ModelDownloader
import com.revtechcompany.klie.data.SecureStore
import com.revtechcompany.klie.data.LlamaClient
import com.revtechcompany.klie.data.LlamaEngine
import com.revtechcompany.klie.data.CrashReporter
import com.revtechcompany.klie.data.MemoryStore
import com.revtechcompany.klie.data.directorPrompt
import com.revtechcompany.klie.data.enrichCharacterFromDetail
import com.revtechcompany.klie.data.MissingGgufException
import com.revtechcompany.klie.data.SessionManager
import com.revtechcompany.klie.data.buildDirectPayload
import com.revtechcompany.klie.data.parseBootstrap
import com.revtechcompany.klie.ui.theme.KlieColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatUiState(
    val messages: List<KlieMessage> = emptyList(),
    val isGenerating: Boolean = false,
    val characters: List<KlieCharacter> = emptyList(),
    val selectedCharacter: KlieCharacter? = null,
    val provider: String = "gemini",
    val model: String = "gemini-2.0-flash",
    val error: String? = null,
    val openThreadId: String? = null,
    val openedFromHome: Boolean = false,
    val isGreetingLoading: Boolean = false,
    val threads: List<ChatThread> = emptyList(),
    val modelMissing: Boolean = false,
    val notice: String? = null
)

val ProviderModels = mapOf(
    "gemini" to listOf("gemini-2.0-flash", "gemini-1.5-pro"),
    "cerebras" to listOf("llama-3.3-70b"),
    "groq" to listOf("llama-3.3-70b-versatile", "mixtape-8x7b-32768"),
    "openrouter" to listOf("auto"),
    "openai" to listOf("gpt-4o", "gpt-4o-mini"),
    "anthropic" to listOf("claude-3-5-sonnet"),
    "mistral" to listOf("mistral-large"),
    "deepseek" to listOf("deepseek-chat")
)

val ProviderTpm = mapOf(
    "gemini" to "250K TPM free",
    "cerebras" to "Recommended",
    "groq" to "6K TPM free",
    "openrouter" to "20 RPM free",
    "openai" to "pay-as-you-go",
    "anthropic" to "pay-as-you-go",
    "mistral" to "pay-as-you-go",
    "deepseek" to "pay-as-you-go"
)

class ChatViewModel : ViewModel() {
    private val _ui = MutableStateFlow(ChatUiState())
    val ui: StateFlow<ChatUiState> = _ui.asStateFlow()
    private var openJob: Job? = null

    fun onLogout() {
        openJob?.cancel()
        openJob = null
        _ui.value = ChatUiState()
    }

    init {
        refreshAfterLogin()
    }

    // Reload catalog + threads after a (re-)login. Paired with onLogout():
    // without this the post-login chat would stay emptied by the wipe.
    fun refreshAfterLogin() {
        viewModelScope.launch {
            runCatching { SessionManager.loadThreads() }
            _ui.update { it.copy(threads = SessionManager.threads.value) }
            try {
                val chars = parseBootstrap(KlieApi.fetchCharacters()).characters
                _ui.update {
                    it.copy(
                        characters = chars,
                        selectedCharacter = chars.firstOrNull() ?: it.selectedCharacter
                    )
                }
                reseedGreetingIfNeeded()
            } catch (e: Exception) {
                _ui.update { it.copy(error = e.message) }
            }
        }
    }

    fun selectCharacter(char: KlieCharacter, fromHome: Boolean = false) {
        persistCurrentThread()
        LlamaEngine.stop()
        LlamaEngine.preload(viewModelScope)
        val hasGreeting = char.greeting.isNotEmpty()
        _ui.update {
            it.copy(
                selectedCharacter = char,
                messages = emptyList(),
                error = null,
                openThreadId = UUID.randomUUID().toString(),
                openedFromHome = fromHome,
                isGreetingLoading = !hasGreeting
            )
        }
        reseedGreetingIfNeeded()
        enrichSelectedCharacter(char.id)
    }

    fun selectProvider(provider: String) {
        val model = ProviderModels[provider]?.firstOrNull() ?: _ui.value.model
        _ui.update { it.copy(provider = provider, model = model) }
    }

    fun selectModel(model: String) {
        _ui.update { it.copy(model = model) }
    }

    fun newChat() {
        persistCurrentThread()
        LlamaEngine.stop()
        _ui.update {
            it.copy(
                messages = emptyList(),
                error = null,
                openThreadId = UUID.randomUUID().toString()
            )
        }
        reseedGreetingIfNeeded()
    }

    fun openThread(thread: ChatThread) {
        persistCurrentThread()
        LlamaEngine.stop()
        LlamaEngine.preload(viewModelScope)
        // Cancel a previous open: without this a slow load for thread A can
        // overwrite thread B opened right after it.
        openJob?.cancel()
        openJob = viewModelScope.launch {
            // Resolve the character FIRST: the fallback greeting must come
            // from the character card, not the thread preview — otherwise a
            // reopened chat answers out of character from message one.
            val chars = _ui.value.characters
            val char = chars.firstOrNull { it.id == thread.characterId }
                ?: thread.characterName.takeIf { it.isNotEmpty() }?.let { name ->
                    chars.firstOrNull { it.name == name }
                }
            val greeting = char?.let { greetingFor(it) }.orEmpty()
            val msgs = runCatching { SessionManager.loadThreadMessages(thread.id) }.getOrNull()
                .orEmpty().takeIf { it.isNotEmpty() }
                ?: listOf(
                    KlieMessage(
                        id = UUID.randomUUID().toString(),
                        role = "assistant",
                        content = greeting.ifEmpty { thread.preview.ifEmpty { "Hello again." } },
                        dateMillis = thread.updatedAtMillis
                    )
                )
            _ui.update {
                it.copy(
                    messages = msgs,
                    error = null,
                    openThreadId = thread.id,
                    selectedCharacter = char ?: it.selectedCharacter
                )
            }
            // The list row carries an empty card (description/personality/
            // clothes/body/gadgets are null in list feeds) — pull the full
            // detail so the system prompt actually describes the character.
            (char ?: _ui.value.selectedCharacter)?.let { enrichSelectedCharacter(it.id) }
        }
    }

    /**
     * Pulls GET /api/desktop/characters/{id} (decompressed plaintext card +
     * server-built systemPrompt) into the selected character. Best-effort:
     * chat still works with the list row if this fails (e.g. offline).
     */
    private fun enrichSelectedCharacter(characterId: String) {
        if (characterId.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val token = runCatching { SessionManager.currentToken() }.getOrNull()
            val detail = runCatching { KlieApi.fetchCharacterDetail(characterId, token) }.getOrNull()
                ?: return@launch
            _ui.update { state ->
                val current = state.selectedCharacter
                if (current == null || current.id != characterId) return@update state
                state.copy(selectedCharacter = enrichCharacterFromDetail(current, detail))
            }
            // A blank greeting seeded from the empty list row gets replaced
            // once the real card arrives.
            reseedGreetingIfNeeded()
        }
    }

    fun onBackNavigation(onGoHome: () -> Unit) {
        val snapshot = _ui.value
        val hasUserMessage = snapshot.messages.any { it.role == "user" && it.content.isNotEmpty() }
        val wasFromHome = snapshot.openedFromHome
        if (wasFromHome || hasUserMessage) {
            persistCurrentThread()
            LlamaEngine.stop()
            LlamaEngine.unload()
            onGoHome()
            viewModelScope.launch {
                delay(500)
                runCatching { SessionManager.loadThreads() }
                _ui.update { it.copy(openThreadId = null, threads = SessionManager.threads.value) }
            }
        } else {
            backToList()
        }
    }

    fun backToList() {
        persistCurrentThread()
        LlamaEngine.stop()
        LlamaEngine.unload()
        viewModelScope.launch {
            runCatching { SessionManager.loadThreads() }
            _ui.update { it.copy(openThreadId = null, threads = SessionManager.threads.value) }
        }
    }

    fun redownloadModel() {        viewModelScope.launch {
            var failed = false
            try {
                LlamaEngine.redownload().collect { st ->
                    when (st) {
                        is ModelDownloader.DownloadState.Downloading -> {
                            val pct = (st.done * 100 / st.total.coerceAtLeast(1)).toInt()
                            _ui.update {
                                it.copy(
                                    error = "Downloading on-device AI… $pct% " +
                                        "(${st.done / 1_000_000} / ${st.total / 1_000_000} MB)",
                                    modelMissing = true
                                )
                            }
                        }
                        is ModelDownloader.DownloadState.Verifying ->
                            _ui.update { it.copy(error = "Verifying model…", modelMissing = true) }
                        is ModelDownloader.DownloadState.Failed -> {
                            failed = true
                            _ui.update { it.copy(error = st.message, modelMissing = true) }
                        }
                    }
                }
                // A Failed emit closes the flow normally: only mark installed
                // when no failure was seen, or the error is wiped wrongly.
                if (!failed) {
                    SessionManager.setModelDownloaded(true)
                    _ui.update { it.copy(error = null, modelMissing = false) }
                }
            } catch (e: Exception) {
                _ui.update { it.copy(error = e.message ?: "Download failed.", modelMissing = true) }
            }
        }
    }

    fun deleteThread(threadId: String) {
        LlamaEngine.stop()
        SessionManager.deleteThread(threadId)
        viewModelScope.launch {
            runCatching { SessionManager.loadThreads() }
            val threads = SessionManager.threads.value
            _ui.update {
                it.copy(
                    threads = threads,
                    openThreadId = if (it.openThreadId == threadId) null else it.openThreadId
                )
            }
        }
    }

    private fun persistCurrentThread() {
        // Snapshot synchronously (cheap), then write off the Main thread:
        // JSON-encoding up to 100 messages on Main stalled the UI on send.
        val snapshot = _ui.value
        val id = snapshot.openThreadId ?: return
        if (snapshot.messages.none { it.role == "user" && it.content.isNotEmpty() }) return
        val char = snapshot.selectedCharacter
        val last = snapshot.messages.lastOrNull { it.content.isNotEmpty() }
        val thread = ChatThread(
            id = id,
            characterId = char?.id.orEmpty(),
            characterName = char?.name.orEmpty(),
            avatarUrl = char?.imageUrl.orEmpty(),
            preview = (last?.content.orEmpty()).take(120),
            updatedAtMillis = System.currentTimeMillis()
        )
        val messages = snapshot.messages.toList()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                SessionManager.saveThread(thread, messages)
                _ui.update { it.copy(threads = SessionManager.threads.value) }
            }
        }
    }

    private fun greetingFor(char: KlieCharacter): String {
        return char.greeting
    }

    private fun reseedGreetingIfNeeded() {
        val char = _ui.value.selectedCharacter ?: return
        val currentMsgs = _ui.value.messages
        val realGreeting = greetingFor(char)
        if (realGreeting.isEmpty()) return

        _ui.update { it.copy(isGreetingLoading = false) }

        if (currentMsgs.isEmpty() || (currentMsgs.size == 1 && currentMsgs[0].role == "assistant")) {
            _ui.update {
                it.copy(
                    messages = listOf(
                        KlieMessage(
                            id = UUID.randomUUID().toString(),
                            role = "assistant",
                            content = realGreeting,
                            dateMillis = System.currentTimeMillis()
                        )
                    )
                )
            }
        }
    }

    fun send(text: String) {
        val trimmed = text.trim().ifEmpty { return }
        // UI disables the button, but rewrite/double-tap can re-enter: one
        // generation at a time or placeholders and isGenerating desync.
        if (_ui.value.isGenerating) return
        val snapshot = _ui.value
        val char = snapshot.selectedCharacter
        SessionManager.addPoint(char)
        val userMsg = KlieMessage(
            id = UUID.randomUUID().toString(),
            role = "user",
            content = trimmed,
            dateMillis = System.currentTimeMillis()
        )
        val assistantId = UUID.randomUUID().toString()
        _ui.update {
            it.copy(
                messages = it.messages + userMsg + KlieMessage(
                    id = assistantId,
                    role = "assistant",
                    content = "",
                    dateMillis = System.currentTimeMillis()
                ),
                isGenerating = true,
                error = null,
                notice = null
            )
        }
        // Increment message points if user is not creator
        SessionManager.addPoint(char)
        // Whole send runs on IO: EncryptedSharedPreferences/DataStore first
        // touch does disk+keystore work that froze (ANR) then crashed the app
        // when done on Main.
        viewModelScope.launch(Dispatchers.IO) {
            try {
                // Exclude the currently streaming assistant message and the current user message (passed separately)
                val history = _ui.value.messages
                    .filter { it.id != assistantId && it.id != userMsg.id && it.content.isNotEmpty() }
                    .map { ChatMessageDto(role = it.role, content = it.content) }
                // Last-resort sync enrichment: if the user hits send before the
                // background detail fetch lands, the card is still the empty
                // list row — pull it now so even the FIRST reply is in
                // character. Best-effort; offline just uses the thin card.
                var card = char
                val thinCard = card
                if (thinCard != null && (thinCard.systemPrompt.isBlank() || thinCard.description.isBlank())) {
                    val token = runCatching { SessionManager.currentToken() }.getOrNull()
                    runCatching { KlieApi.fetchCharacterDetail(thinCard.id, token) }.getOrNull()?.let { detail ->
                        val enriched = enrichCharacterFromDetail(thinCard, detail)
                        card = enriched
                        _ui.update { state ->
                            if (state.selectedCharacter?.id == enriched.id) {
                                state.copy(selectedCharacter = enriched)
                            } else state
                        }
                    }
                }
                // Director prompt for the worker model (see Models.kt): full
                // character card with hard rules. The length pref rides here
                // too so it works on every engine.
                // The server builds a systemPrompt from the FULL card
                // (description + personality + clothes/body/gadgets) at
                // create/edit time — prefer it when the detail fetch has
                // enriched the character; otherwise rebuild locally from
                // whatever card fields we have. Never send a bare
                // "You are <name>" prompt: the 1B model drifts out of
                // character within a turn without a card.
                val promptCard = card
                val systemPrompt = if (promptCard != null) {
                    if (promptCard.systemPrompt.isNotBlank()) {
                        promptCard.systemPrompt.trim() + "\n" + SessionManager.lengthDirective()
                    } else {
                        directorPrompt(
                            promptCard.name,
                            promptCard.description,
                            promptCard.personality,
                            _ui.value.messages.firstOrNull {
                                it.role == "assistant" && it.content.isNotEmpty()
                            }?.content.orEmpty(),
                            SessionManager.lengthDirective(),
                            sex = promptCard.sex,
                            clothes = promptCard.clothes,
                            body = promptCard.body,
                            gadgets = promptCard.gadgets
                        )
                    }
                } else {
                    "You are Klie, a helpful AI companion. " + SessionManager.lengthDirective()
                }
                // Honor the provider the user activated in Me → Model
                // (the ViewModel's own picker is only a fallback).
                val active = SessionManager.loadCloudProviders().firstOrNull { it.active }
                val provider = (active?.provider?.lowercase() ?: snapshot.provider).lowercase()
                val apiKey = active?.key?.takeIf { it.isNotEmpty() }
                    ?: SessionManager.byokKey(provider).orEmpty()
                // Automatic engine check: local model first, cloud key second.
                // The Me → Model setting is the preference; when the preferred
                // engine isn't usable the other one takes over if it can.
                val enginePref = SessionManager.aiEngine()
                val localReady = runCatching { LlamaEngine.isModelReady() }.getOrDefault(true)
                // Default to on-device RT1-Nano model; only use cloud if explicitly provided API key AND user specifically preferred cloud
                val useLocal = if (apiKey.isEmpty()) true else (enginePref == "local" || localReady)

                // Resolve persona: thread-isolated snapshot first, fallback to active persona or default
                val appCtx = LlamaEngine.appContext()
                val currentThreadId = _ui.value.openThreadId.orEmpty()
                val threadPersona = if (appCtx != null && currentThreadId.isNotEmpty()) {
                    var p = com.revtechcompany.klie.data.MemoryStore.getThreadPersona(appCtx, currentThreadId)
                    if (p == null) {
                        val active = SessionManager.personas.value.firstOrNull { it.id == SessionManager.activePersonaId.value }
                            ?: SessionManager.personas.value.firstOrNull()
                        if (active != null) {
                            p = active.copy()
                            com.revtechcompany.klie.data.MemoryStore.saveThreadPersona(appCtx, currentThreadId, p)
                        }
                    }
                    p
                } else null
                val userPersonaPrompt = com.revtechcompany.klie.data.MemoryStore.formatPersonaForPrompt(threadPersona)

                val activeCheckpointId = currentThreadId.ifBlank { char?.id.orEmpty().ifBlank { "cp_default" } }
                val contentMode = if (SessionManager.isNsfw()) "nsfw" else "sfw"

                // On-device: LiteRT-LM and/or llama.cpp (RT1-Nano-3B + Agentic RAG)
                val chatFlow = if (useLocal) {
                    val capped = buildDirectPayload(systemPrompt, userPersonaPrompt, history, trimmed)
                    localChatFlow(
                        systemText = capped.systemText,
                        hist = capped.chatMessages.dropLast(1),
                        userMsg = capped.chatMessages.lastOrNull()?.content ?: trimmed,
                        maxTokens = SessionManager.lengthMaxTokens(),
                        characterId = char?.id.orEmpty(),
                        checkpointId = activeCheckpointId,
                        contentMode = contentMode
                    )
                } else {
                    KlieApi.chat(
                        provider = provider,
                        apiKey = apiKey,
                        systemPrompt = systemPrompt,
                        userPersona = userPersonaPrompt,
                        history = history,
                        userMessage = trimmed,
                        sessionToken = SessionManager.currentToken()
                    )
                }
                val rawAi = StringBuilder()
                val visibleAi = StringBuilder()
                val rt1Parser = if (useLocal && appCtx != null) {
                    com.revtechcompany.klie.data.Rt1StreamParser(
                        context = appCtx,
                        checkpointId = activeCheckpointId,
                        onVisibleText = { chunk ->
                            visibleAi.append(chunk)
                            _ui.update { state ->
                                state.copy(
                                    messages = state.messages.map {
                                        if (it.id == assistantId) it.copy(content = visibleAi.toString()) else it
                                    }
                                )
                            }
                        },
                        onRagQuery = { query ->
                            val results = com.revtechcompany.klie.data.AgenticRagManager.searchMemories(appCtx, activeCheckpointId, query)
                            results.joinToString("; ")
                        },
                        onComplete = {}
                    )
                } else null

                chatFlow.catch { e ->
                    // Drop the empty assistant placeholder: otherwise its
                    // "…" spinner renders forever next to the error.
                    if (e is MissingGgufException) {
                        _ui.update { it.copy(messages = it.messages.filterNot { m -> m.id == assistantId }, error = e.message, isGenerating = false, modelMissing = true) }
                    } else {
                        _ui.update { it.copy(messages = it.messages.filterNot { m -> m.id == assistantId }, error = e.message, isGenerating = false) }
                    }
                }.collect { token ->
                    rawAi.append(token)
                    if (rt1Parser != null) {
                        rt1Parser.processPiece(token)
                    } else {
                        val shown = MemoryStore.hideTagBlocks(rawAi.toString())
                        _ui.update { state ->
                            state.copy(
                                messages = state.messages.map {
                                    if (it.id == assistantId) it.copy(content = shown) else it
                                }
                            )
                        }
                    }
                }
                rt1Parser?.flush()
                // Desktop parity: persist the turn as chat memory, honor the
                // model's <save_memory>/<save_location> tags from the raw
                // stream (display already had them hidden live).
                if (char != null) {
                    val memCtx = LlamaEngine.appContext()
                    val finalRaw = rawAi.toString()
                    if (memCtx != null && finalRaw.isNotEmpty()) {
                        val (noMem, memSaves) = MemoryStore.extractSavedMemories(finalRaw)
                        val (cleanedLoc, locSaves) = MemoryStore.extractSavedLocations(noMem)
                        val cleaned = MemoryStore.cleanMetaNoise(cleanedLoc).trim()
                        val tId = _ui.value.openThreadId.orEmpty()
                        memSaves.forEach { MemoryStore.addMemory(memCtx, char.id, "Auto-saved Memory", it, threadId = tId) }
                        locSaves.forEach { (t, d) -> MemoryStore.saveLocation(memCtx, char.id, t, d, threadId = tId) }
                        MemoryStore.noteTurn(memCtx, char.id, char.name, trimmed, cleaned, threadId = tId)
                        val display = normalizeRoleplayFormatting(trimToCompleteSentence(cleaned.trim()))
                        val current = _ui.value.messages.firstOrNull { it.id == assistantId }?.content.orEmpty()
                        if (display != current) {
                            _ui.update { state ->
                                state.copy(
                                    messages = state.messages.map {
                                        if (it.id == assistantId) it.copy(content = display) else it
                                    }
                                )
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                _ui.update { it.copy(messages = it.messages.filterNot { m -> m.id == assistantId }, error = e.message ?: "Chat failed.") }
            } finally {
                persistCurrentThread()
                _ui.update { state ->
                    // Keep recovery CTAs only while their failure is showing.
                    // Drop a still-empty assistant placeholder (timeout path):
                    // otherwise its "…" spinner renders forever.
                    state.copy(
                        isGenerating = false,
                        messages = state.messages.filterNot { m -> m.id == assistantId && m.content.isEmpty() },
                        modelMissing = state.modelMissing && state.error != null,
                    )
                }
            }
        }
    }

    // RT1-Nano / LlamaEngine local chat. Generation runs in-process via LlamaEngine
    // (Dispatchers.IO): every native failure surfaces as an IOException,
    // never a native abort, so a dead engine is a retryable error and can
    // never take the app down with it.
    private fun localChatFlow(
        systemText: String,
        hist: List<ChatMessageDto>,
        userMsg: String,
        maxTokens: Int = 512,
        characterId: String = "",
        checkpointId: String = "",
        contentMode: String = "sfw"
    ): Flow<String> {
        val llamaReady = runCatching { LlamaEngine.isModelReady() }.getOrDefault(false)
        if (!llamaReady) return flow { throw MissingGgufException() }
        val appCtx = LlamaEngine.appContext()
        val ctx = appCtx ?: return LlamaEngine.chat(
            systemPrompt = systemText,
            history = hist,
            userMessage = userMsg,
            maxTokens = maxTokens,
            characterId = characterId,
            checkpointId = checkpointId,
            contentMode = contentMode
        )
        return LlamaClient.generate(
            context = ctx,
            systemText = systemText,
            roles = hist.map { it.role }.toTypedArray(),
            texts = hist.map { it.content }.toTypedArray(),
            userMsg = userMsg,
            maxTokens = maxTokens,
            characterId = characterId,
            checkpointId = checkpointId,
            contentMode = contentMode
        )
    }

    /** Checkpoint restore: messages + memories + lore back to the snapshot. */
    fun restoreCheckpoint(ctx: android.content.Context, cp: com.revtechcompany.klie.data.CheckpointData) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                com.revtechcompany.klie.data.MemoryStore.restoreCheckpoint(ctx, cp)
                // Sync restored memories to AgenticRagManager SQLite FTS5
                cp.memories.forEach { m ->
                    com.revtechcompany.klie.data.AgenticRagManager.insertMemory(ctx, cp.threadId, m.content)
                }
            }
            val thread = _ui.value.threads.find { it.id == cp.threadId } ?: return@launch
            runCatching {
                SessionManager.saveThread(thread, cp.messages)
                SessionManager.loadThreads()
                _ui.update { it.copy(messages = cp.messages, threads = SessionManager.threads.value) }
                persistCurrentThread()
            }
        }
    }

    fun rewriteLastExchange() {
        val msgs = _ui.value.messages
        if (msgs.size < 2) return
        val lastUser = msgs.lastOrNull { it.role == "user" } ?: return
        val ctx = LlamaEngine.appContext()
        val tId = _ui.value.openThreadId.orEmpty()
        val cpId = tId.ifBlank { "cp_default" }
        if (ctx != null) {
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                com.revtechcompany.klie.data.AgenticRagManager.deleteLatestMemory(ctx, cpId)
            }
        }
        _ui.update { it.copy(messages = it.messages.dropLast(2)) }
        send(lastUser.content)
    }

    fun deleteLastExchange() {
        val msgs = _ui.value.messages
        if (msgs.size < 2) return
        val ctx = LlamaEngine.appContext()
        val tId = _ui.value.openThreadId.orEmpty()
        val cpId = tId.ifBlank { "cp_default" }
        if (ctx != null) {
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                com.revtechcompany.klie.data.AgenticRagManager.deleteLatestMemory(ctx, cpId)
            }
        }
        _ui.update { it.copy(messages = msgs.dropLast(2)) }
        persistCurrentThread()
    }

    private fun trimToCompleteSentence(text: String): String {
        if (text.isEmpty()) return text
        // If the bot asked a question in dialogue (e.g. "And you?") and kept rambling, stop right after that question.
        val qIdx = text.indexOf("?\"")
        if (qIdx != -1 && qIdx + 2 < text.length) {
            val after = text.substring(qIdx + 2)
            if (after.contains('"')) {
                return text.substring(0, qIdx + 2).trim()
            }
        }
        val lastChar = text.last()
        if (lastChar in charArrayOf('.', '!', '?', '"', '*', '…')) return text
        val lastEnd = text.lastIndexOfAny(charArrayOf('.', '!', '?'))
        if (lastEnd > text.length / 3) {
            var cut = text.substring(0, lastEnd + 1)
            // Keep closing quote or asterisk if immediately following
            if (lastEnd + 1 < text.length && text[lastEnd + 1] in charArrayOf('"', '*')) {
                cut += text[lastEnd + 1]
            }
            return cut.trim()
        }
        return text
    }

    private fun normalizeRoleplayFormatting(text: String): String {
        if (text.isBlank()) return text
        val sb = StringBuilder()
        var i = 0
        var inQuotes = false
        val outside = StringBuilder()

        fun flushOutside() {
            val s = outside.toString()
            outside.clear()
            if (s.isBlank()) {
                sb.append(s)
                return
            }
            if (s.contains('*')) {
                sb.append(s)
            } else {
                val lead = s.takeWhile { it.isWhitespace() }
                val trail = s.takeLastWhile { it.isWhitespace() }
                val core = s.trim()
                if (core.any { it.isLetterOrDigit() }) {
                    sb.append(lead).append('*').append(core).append('*').append(trail)
                } else {
                    sb.append(s)
                }
            }
        }

        while (i < text.length) {
            val c = text[i]
            if (c == '"') {
                if (!inQuotes) {
                    flushOutside()
                    inQuotes = true
                    sb.append(c)
                } else {
                    inQuotes = false
                    sb.append(c)
                }
            } else if (inQuotes) {
                sb.append(c)
            } else {
                outside.append(c)
            }
            i++
        }
        flushOutside()
        return sb.toString()
    }
}

@Composable
fun ChatScreen(vm: ChatViewModel = viewModel(), onGoHome: () -> Unit = {}) {
    val state by vm.ui.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var input by remember { mutableStateOf("") }

    BackHandler(enabled = state.openThreadId != null) {
        vm.onBackNavigation(onGoHome)
    }



    var toolsOpen by remember { mutableStateOf(false) }
    var chatSettingsOpen by remember { mutableStateOf(false) }
    var headerExpanded by remember { mutableStateOf(false) }

    // Follow the conversation without freezing: animate only when a new
    // message row appears; streaming tokens use an instant jump. Keying the
    // animated scroll on every token restarted (and cancelled) the scroll on
    // each token — the UI froze and could crash on send.
    // Never yank the list while the user reads history: only follow when
    // the bottom is already visible. This also cuts per-token scroll churn,
    // which froze the chat during streaming.
    fun nearBottom(): Boolean {
        val info = listState.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull() ?: return true
        return last.index >= info.totalItemsCount - 3
    }
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty() && nearBottom()) {
            runCatching { listState.animateScrollToItem(state.messages.size - 1) }
        }
    }
    LaunchedEffect(state.messages.lastOrNull()?.content?.length) {
        if (state.messages.isNotEmpty() && nearBottom()) {
            runCatching { listState.scrollToItem(state.messages.size - 1) }
        }
    }
    // Keyboard open scroll
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    LaunchedEffect(imeBottom) {
        if (imeBottom > 0.dp && state.messages.isNotEmpty() && nearBottom()) {
            runCatching { listState.animateScrollToItem(state.messages.size - 1) }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // List of open chats vs active conversation.
        if (state.openThreadId == null) {
            ChatThreadList(
                threads = state.threads,
                onOpen = vm::openThread,
                onDownloaded = { char -> vm.selectCharacter(char) },
                onDelete = vm::deleteThread,
                onGoHome = onGoHome
            )
        } else {
            Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
                // Header: back + character pfp + name + per-chat settings
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { vm.onBackNavigation(onGoHome) }) {
                        Icon(LucideIcons.ArrowLeft, contentDescription = "All chats", tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    }
                    val topChar = state.selectedCharacter
                    if (topChar != null) {
                        val avatarUrl = remember(topChar.imageUrl) { SecureStore.safeImageUrl(topChar.imageUrl) }
                        if (avatarUrl != null) {
                            AsyncImage(
                                model = avatarUrl,
                                contentDescription = topChar.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(36.dp).clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    topChar.name.take(1).uppercase(),
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { headerExpanded = !headerExpanded }
                        ) {
                            Text(
                                text = topChar.name.htmlDecoded(),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = if (headerExpanded) LucideIcons.ChevronUp else LucideIcons.ChevronDown,
                                contentDescription = if (headerExpanded) "Collapse details" else "Expand details",
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    IconButton(onClick = { chatSettingsOpen = true }) {
                        Icon(LucideIcons.Settings, contentDescription = "Chat settings", tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    }
                }

                // Expandable Character Profile Header (Dropdown from top bar)
                val topCharForHeader = state.selectedCharacter
                if (topCharForHeader != null) {
                    AnimatedVisibility(
                        visible = headerExpanded,
                        enter = expandVertically(animationSpec = tween(350)) + fadeIn(animationSpec = tween(300)),
                        exit = shrinkVertically(animationSpec = tween(300)) + fadeOut(animationSpec = tween(250))
                    ) {
                        ChatProfileHeader(char = topCharForHeader)
                    }
                }

        if (state.notice != null) {
            Text(
                state.notice!!, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f), fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        if (state.error != null) {
            Text(
                state.error!!, color = KlieColors.Red, fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            if (state.modelMissing) {
                Button(
                    onClick = vm::redownloadModel,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.onSurface, contentColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Text("Download model", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (state.isGreetingLoading && state.messages.isEmpty()) {
                item {
                    GreetingSkeletonBubble()
                }
            }
            items(state.messages, key = { it.id }) { msg ->
                MessageBubble(msg = msg)
            }
            if (state.isGenerating && state.messages.lastOrNull()?.role != "assistant") {
                item {
                    BouncingTypingIndicator()
                }
            }
            val last = state.messages.lastOrNull()
            if (last != null && last.role == "assistant" && last.content.isNotEmpty() && state.messages.size >= 2) {
                item {
                    var showDeleteConfirm by remember { mutableStateOf(false) }
                    Column(
                        modifier = Modifier.padding(start = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { toolsOpen = !toolsOpen },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = LucideIcons.Edit,
                                contentDescription = if (toolsOpen) "Close tools" else "Tools",
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (toolsOpen) 0.8f else 0.45f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        if (toolsOpen) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { toolsOpen = false; vm.rewriteLastExchange() },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                ) { Text("Rewrite", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), fontSize = 11.sp) }
                                Button(
                                    onClick = { toolsOpen = false; showDeleteConfirm = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                ) { Text("Delete", color = KlieColors.Red, fontSize = 11.sp) }
                            }
                        }
                    }
                    if (showDeleteConfirm) {
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { showDeleteConfirm = false },
                            title = { Text("Delete exchange?", fontWeight = FontWeight.Bold) },
                            text = { Text("Delete both your message and the bot's reply, along with any memories or locations created in this turn?") },
                            confirmButton = {
                                TextButton(onClick = {
                                    showDeleteConfirm = false
                                    vm.deleteLastExchange()
                                }) { Text("Delete", color = KlieColors.Red, fontWeight = FontWeight.Bold) }
                            },
                            dismissButton = {
                                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
                            }
                        )
                    }
                }
            }
        }

        // Floating input pill
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f)
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = {
                        Text(
                            "Message ${state.selectedCharacter?.name?.htmlDecoded() ?: "Klie"}...",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), fontSize = 14.sp
                        )
                    },
                    colors = TextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface, unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        val text = input
                        if (text.isBlank() || state.isGenerating) return@IconButton
                        vm.send(text)
                        input = ""
                    },
                    enabled = input.isNotBlank() && !state.isGenerating,
                    modifier = Modifier.clip(CircleShape)
                        .background(
                            if (input.isBlank()) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f) else Color.White
                        )
                ) {
                    Icon(
                        LucideIcons.ArrowUp, contentDescription = "Send",
                        tint = if (input.isBlank()) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f) else Color.Black
                    )
                }
            } // Row (inner pill)
        } // Row (outer floating bar)
        } // Column (chat view)
    } // if/else (openThreadId)

        // Slide from right to left full screen menu
        AnimatedVisibility(
            visible = chatSettingsOpen && state.selectedCharacter != null && state.openThreadId != null,
            enter = slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)),
            exit = slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)),
            modifier = Modifier.fillMaxSize().zIndex(99f)
        ) {
            ChatSettingsMenu(
                vm = vm,
                onClose = { chatSettingsOpen = false }
            )
        }
    } // Box (root of ChatScreen)
}

@Composable
private fun ChatThreadList(
    threads: List<ChatThread>,
    onOpen: (ChatThread) -> Unit,
    onDownloaded: (KlieCharacter) -> Unit,
    onDelete: (String) -> Unit,
    onGoHome: () -> Unit = {}
) {
    var downloadsOpen by remember { mutableStateOf(false) }
    val downloaded by SessionManager.downloadedCharacters.collectAsState()
    LaunchedEffect(downloadsOpen) {
        if (downloadsOpen) runCatching { SessionManager.loadDownloads() }
    }
    Column(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .statusBarsPadding().padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Download icon: opens the downloaded chatbots to start a chat.
            IconButton(onClick = { downloadsOpen = true }) {
                Icon(LucideIcons.Download, contentDescription = "Downloaded chatbots", tint = MaterialTheme.colorScheme.onSurface)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (threads.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        LucideIcons.Users, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "No Chats yet",
                        color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp,
                        fontWeight = FontWeight.Black
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Open a chat with a character from the Home page to get started.",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), fontSize = 13.sp
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = onGoHome,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.height(44.dp).padding(horizontal = 24.dp)
                    ) {
                        Icon(LucideIcons.Compass, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Explore Characters", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        } else {
            val listState = rememberLazyListState()
            LaunchedEffect(listState) {
                snapshotFlow { listState.isScrollInProgress }
                    .collect { isScrolling ->
                        if (isScrolling) {
                            GlassTabScrollState.onScrollActive()
                        }
                    }
            }
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(threads, key = { it.id }) { thread ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                            .clickable { onOpen(thread) }
                            .padding(12.dp)
                    ) {
                        val url = SecureStore.safeImageUrl(thread.avatarUrl)
                        if (url != null) {
                            AsyncImage(
                                model = url, contentDescription = thread.characterName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(48.dp).clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier.size(48.dp).clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    thread.characterName.take(2).uppercase(),
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                    fontSize = 16.sp, fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                thread.characterName.ifEmpty { "Klie" }.htmlDecoded(),
                                color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                thread.preview.ifEmpty { "New conversation" },
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            timeAgo(thread.updatedAtMillis),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), fontSize = 10.sp
                        )
                        IconButton(onClick = { onDelete(thread.id) }) {
                            Icon(
                                LucideIcons.Trash, contentDescription = "Delete chat",
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        }
    }
    // Downloaded chatbots sheet: tap one to open a new chat with it.
    if (downloadsOpen) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { downloadsOpen = false }) {
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "DOWNLOADED CHATBOTS",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { downloadsOpen = false },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            LucideIcons.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (downloaded.isEmpty()) {
                    Text(
                        "No downloaded chatbots yet. Save one from a character page (Download button).",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(320.dp)
                    ) {
                        items(downloaded, key = { it.id }) { char ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .clickable {
                                        downloadsOpen = false
                                        onDownloaded(char)
                                    }
                                    .padding(12.dp)
                            ) {
                                val url = SecureStore.safeImageUrl(char.imageUrl)
                                if (url != null) {
                                    AsyncImage(
                                        model = url, contentDescription = char.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(44.dp).clip(CircleShape)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.size(44.dp).clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            char.name.take(2).uppercase(),
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                            fontSize = 15.sp, fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    char.name.htmlDecoded(),
                                    color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                Button(
                    onClick = { downloadsOpen = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.onSurface,
                        contentColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Close", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

private fun timeAgo(millis: Long): String {
    val diff = System.currentTimeMillis() - millis
    if (diff < 60_000) return "now"
    if (diff < 3_600_000) return "${diff / 60_000}m"
    if (diff < 86_400_000) return "${diff / 3_600_000}h"
    if (diff < 7 * 86_400_000) return "${diff / 86_400_000}d"
    return SimpleDateFormat("dd/MM", Locale.getDefault()).format(Date(millis))
}

@Composable
private fun ChatProfileHeader(char: KlieCharacter) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(vertical = 18.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val url = SecureStore.safeImageUrl(char.imageUrl)
        if (url != null) {
            AsyncImage(
                model = url, contentDescription = char.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(76.dp).clip(CircleShape)
            )
        } else {
            Box(
                modifier = Modifier.size(76.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    char.name.take(2).uppercase(), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    fontSize = 24.sp, fontWeight = FontWeight.Bold
                )
            }
        }
        Text(
            char.name.htmlDecoded(),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        val cleanDesc = remember(char.id, char.description, char.shortDescription) {
            cleanPromptDescription(char.description, char.shortDescription)
        }
        if (cleanDesc.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(14.dp)
            ) {
                Text(cleanDesc.htmlDecoded(), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f), fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
        val creator = char.creatorName.ifEmpty { "User" }.htmlDecoded().removePrefix("@")
        Text(
            "${char.points} Messages  •  By $creator",
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun GreetingSkeletonBubble() {
    val transition = rememberInfiniteTransition(label = "greetingSkeleton")
    val shimmerAlpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "greetingShimmer"
    )
    val shape = RoundedCornerShape(topStart = 2.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Column(
            horizontalAlignment = Alignment.Start,
            modifier = Modifier.fillMaxWidth(0.85f)
        ) {
            Column(
                modifier = Modifier
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(0.9f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = shimmerAlpha))
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.75f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = shimmerAlpha))
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.5f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = shimmerAlpha))
                )
            }
        }
    }
}

@Composable
private fun BouncingTypingIndicator() {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "typing")
    val offsets = (0..2).map { idx ->
        transition.animateFloat(
            initialValue = 0f,
            targetValue = -5f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                animation = androidx.compose.animation.core.keyframes {
                    durationMillis = 900
                    0f at 0
                    -5f at 150 + idx * 150
                    0f at 350 + idx * 150
                    0f at 900
                },
                repeatMode = androidx.compose.animation.core.RepeatMode.Restart
            ),
            label = "dot_$idx"
        )
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            "Typing",
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.width(2.dp))
        offsets.forEach { offsetAnim ->
            Box(
                modifier = Modifier
                    .padding(bottom = (-offsetAnim.value).coerceAtLeast(0f).dp)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
            )
        }
    }
}

@Composable
private fun MessageBubble(msg: KlieMessage) {
    val isUser = msg.role == "user"
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start) {
        Column(
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
            modifier = Modifier.fillMaxWidth(0.85f)
        ) {
            if (msg.content.isEmpty()) {
                BouncingTypingIndicator()
            } else {
                val shape = if (isUser) {
                    RoundedCornerShape(topStart = 16.dp, topEnd = 2.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
                } else {
                    RoundedCornerShape(topStart = 2.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
                }
                val baseColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f)
                val emphColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                Text(
                    chatAnnotated(msg.content, baseColor, emphColor),
                    fontSize = 14.sp, lineHeight = 20.sp,
                    modifier = Modifier.clip(shape)
                        .background(if (isUser) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                )
            }
            val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
            Text(
                fmt.format(Date(msg.dateMillis)),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f), fontSize = 10.sp
            )
        }
    }
}

// Per-chat settings sheet (desktop parity): response length, memories the
// AI saved, known places, and conversation checkpoints.
@Composable
private fun ChatSettingsMenu(vm: ChatViewModel, onClose: () -> Unit) {
    val state by vm.ui.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val char = state.selectedCharacter ?: return
    val threadId = state.openThreadId ?: return
    val appCtx = ctx.applicationContext

    // Data states
    var length by remember { mutableStateOf(SessionManager.chatLength()) }
    var nsfw by remember { mutableStateOf(SessionManager.isNsfw()) }
    var memories by remember { mutableStateOf(listOf<com.revtechcompany.klie.data.MemoryEntry>()) }
    var lore by remember { mutableStateOf(listOf<com.revtechcompany.klie.data.LoreEntry>()) }
    var cps by remember { mutableStateOf(listOf<com.revtechcompany.klie.data.CheckpointData>()) }
    val downloaded by SessionManager.downloadedCharacters.collectAsState()
    val isDownloaded = downloaded.any { it.id == char.id }
    var isDownloading by remember { mutableStateOf(false) }

    // Personas
    val personas by SessionManager.personas.collectAsState()
    val activePersonaId by SessionManager.activePersonaId.collectAsState()
    var threadPersona by remember { mutableStateOf<UserPersona?>(null) }
    var editingPersona by remember { mutableStateOf<UserPersona?>(null) }
    var showPersonaWizard by remember { mutableStateOf(false) }

    // Story characters
    val allStoryCharsMap by SessionManager.storyCharacters.collectAsState()
    val storyExtraChars = allStoryCharsMap[threadId] ?: emptyList()
    var showAddCharacterPage by remember { mutableStateOf(false) }

    // Sub-pages (sliding from right to left)
    var showLocationsPage by remember { mutableStateOf(false) }
    var showMemoriesPage by remember { mutableStateOf(false) }
    var showSavesPage by remember { mutableStateOf(false) }
    var showPersonasPage by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showDeleteChatConfirm by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            val m = withContext(Dispatchers.IO) {
                com.revtechcompany.klie.data.MemoryStore.getMemories(appCtx, char.id, threadId)
            }
            val l = withContext(Dispatchers.IO) {
                com.revtechcompany.klie.data.MemoryStore.getLore(appCtx, char.id, threadId)
            }
            val c = withContext(Dispatchers.IO) {
                com.revtechcompany.klie.data.MemoryStore.listCheckpoints(appCtx, threadId)
            }
            val tp = withContext(Dispatchers.IO) {
                com.revtechcompany.klie.data.MemoryStore.getThreadPersona(appCtx, threadId)
            }
            memories = m
            lore = l
            cps = c
            threadPersona = tp ?: personas.firstOrNull { it.id == activePersonaId } ?: personas.firstOrNull()
        }
    }

    LaunchedEffect(char.id, threadId) {
        reload()
        SessionManager.loadStoryCharacters(threadId)
    }

    // Full screen slide-in menu
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Header: Close X button + Title
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        LucideIcons.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "Chat Settings",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 8.dp)
                )
                Spacer(Modifier.weight(1f))
            }

            Spacer(Modifier.height(16.dp))

            // SECTION 1: CHARACTERS IN THE STORY
            Text(
                text = "CHARACTERS IN THE STORY",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(10.dp))

            // Primary Character Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val primaryUrl = remember(char.imageUrl) { SecureStore.safeImageUrl(char.imageUrl) }
                if (primaryUrl != null) {
                    AsyncImage(
                        model = primaryUrl,
                        contentDescription = char.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(46.dp).clip(CircleShape)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            char.name.take(1).uppercase(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = char.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                "Main",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    val primaryDesc = remember(char.id, char.description, char.shortDescription) {
                        cleanPromptDescription(char.description, char.shortDescription)
                    }
                    Text(
                        text = primaryDesc.take(60) + if (primaryDesc.length > 60) "..." else "",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        maxLines = 1
                    )
                }
            }

            // Extra Characters in story
            storyExtraChars.forEach { extraChar ->
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val extraUrl = remember(extraChar.imageUrl) { SecureStore.safeImageUrl(extraChar.imageUrl) }
                    if (extraUrl != null) {
                        AsyncImage(
                            model = extraUrl,
                            contentDescription = extraChar.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(40.dp).clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                extraChar.name.take(1).uppercase(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = extraChar.name,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val extraDesc = remember(extraChar.id, extraChar.description, extraChar.shortDescription) {
                            cleanPromptDescription(extraChar.description, extraChar.shortDescription)
                        }
                        Text(
                            text = extraDesc.take(50) + if (extraDesc.length > 50) "..." else "",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                            maxLines = 1
                        )
                    }
                    IconButton(
                        onClick = {
                            SessionManager.removeStoryCharacter(threadId, extraChar.id)
                        }
                    ) {
                        Icon(
                            LucideIcons.Trash,
                            contentDescription = "Remove character",
                            tint = KlieColors.Red.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Add Character to Story button
            Button(
                onClick = { showAddCharacterPage = true },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Icon(LucideIcons.Plus, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add Character to Story", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(26.dp))

            // SECTION 2: SETTINGS
            Text(
                text = "SETTINGS",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(10.dp))

            // Download character
            SettingsMenuItemRow(
                icon = LucideIcons.Download,
                title = "Download Character",
                subtitle = if (isDownloaded) "Downloaded for offline use" else "Tap to download for offline",
                trailing = {
                    when {
                        isDownloading -> {
                            Box(
                                modifier = Modifier.size(36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        isDownloaded -> {
                            Box(
                                modifier = Modifier.size(36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    LucideIcons.Check,
                                    contentDescription = "Downloaded",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        else -> {
                            Button(
                                onClick = {
                                    isDownloading = true
                                    scope.launch {
                                        delay(1000)
                                        SessionManager.setDownloaded(char, true)
                                        isDownloading = false
                                        Toast.makeText(ctx, "${char.name} downloaded offline", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("Download", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                },
                onClick = {
                    if (!isDownloaded && !isDownloading) {
                        isDownloading = true
                        scope.launch {
                            delay(1000)
                            SessionManager.setDownloaded(char, true)
                            isDownloading = false
                            Toast.makeText(ctx, "${char.name} downloaded offline", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )

            Spacer(Modifier.height(8.dp))

            // Persona
            val isStoryStarted = state.messages.isNotEmpty()
            val effectivePersona = threadPersona ?: personas.firstOrNull { it.id == activePersonaId } ?: personas.firstOrNull()
            SettingsMenuItemRow(
                icon = if (isStoryStarted) LucideIcons.Lock else LucideIcons.User,
                title = "Persona",
                subtitle = if (isStoryStarted) {
                    "${effectivePersona?.name ?: "Default"} • Locked for this story"
                } else {
                    effectivePersona?.name ?: "None selected"
                },
                onClick = {
                    if (isStoryStarted) {
                        Toast.makeText(ctx, "Persona locked for this story to avoid AI confusion", Toast.LENGTH_SHORT).show()
                    } else {
                        showPersonasPage = true
                    }
                }
            )

            Spacer(Modifier.height(8.dp))

            // Locations
            SettingsMenuItemRow(
                icon = LucideIcons.Compass,
                title = "Locations",
                subtitle = "${lore.size} saved places",
                onClick = { showLocationsPage = true }
            )

            Spacer(Modifier.height(8.dp))

            // Memory
            SettingsMenuItemRow(
                icon = LucideIcons.Sparkles,
                title = "Memory",
                subtitle = "${memories.size} active memories",
                onClick = { showMemoriesPage = true }
            )

            Spacer(Modifier.height(14.dp))

            // Max reply length: Min 150, Med 250, Max 345 words
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    .padding(14.dp)
            ) {
                Text(
                    text = "Max reply length",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val lengths = listOf(
                        Triple("brief", "Min", "150 words"),
                        Triple("normal", "Med", "250 words"),
                        Triple("detailed", "Max", "345 words")
                    )
                    lengths.forEach { (id, nameLabel, countLabel) ->
                        val isSel = length == id
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSel) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surface
                                )
                                .clickable {
                                    length = id
                                    scope.launch(Dispatchers.IO) {
                                        SessionManager.setChatLengthSync(id)
                                    }
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = nameLabel,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = countLabel,
                                    fontSize = 10.sp,
                                    color = if (isSel) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // NSFW toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "NSFW",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (nsfw) "Unfiltered responses enabled" else "Filter mature content",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
                Switch(
                    checked = nsfw,
                    onCheckedChange = {
                        nsfw = it
                        SessionManager.setNsfw(it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
            }

            Spacer(Modifier.height(8.dp))

            // Saves (Checkpoints)
            SettingsMenuItemRow(
                icon = LucideIcons.Folder,
                title = "Saves",
                subtitle = "${cps.size} checkpoints saved",
                onClick = { showSavesPage = true }
            )

            Spacer(Modifier.height(18.dp))

            // New Chat button
            Button(
                onClick = {
                    vm.newChat()
                    Toast.makeText(ctx, "Started new chat", Toast.LENGTH_SHORT).show()
                    onClose()
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Icon(LucideIcons.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("New Chat", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(8.dp))

            // Report button
            Button(
                onClick = { showReportDialog = true },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Icon(LucideIcons.Flag, contentDescription = null, modifier = Modifier.size(18.dp), tint = KlieColors.Gold)
                Spacer(Modifier.width(8.dp))
                Text("Report", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(8.dp))

            // Delete Chat button (single click)
            Button(
                onClick = {
                    vm.deleteThread(threadId)
                    onClose()
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = KlieColors.Red.copy(alpha = 0.15f),
                    contentColor = KlieColors.Red
                )
            ) {
                Icon(LucideIcons.Trash, contentDescription = null, modifier = Modifier.size(18.dp), tint = KlieColors.Red)
                Spacer(Modifier.width(8.dp))
                Text("Delete Chat", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = KlieColors.Red)
            }

            Spacer(Modifier.height(30.dp))
        }

        // SLIDE-IN SUBPAGES (RIGHT TO LEFT)

        // 1. PERSONAS SUBPAGE
        AnimatedVisibility(
            visible = showPersonasPage,
            enter = slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)),
            exit = slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)),
            modifier = Modifier.fillMaxSize().zIndex(100f)
        ) {
            SubPageContainer(title = "Personas", onBack = { showPersonasPage = false }) {
                Box(Modifier.fillMaxSize()) {
                    if (personas.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("No personas created yet.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), fontSize = 13.sp)
                                Spacer(Modifier.height(14.dp))
                                Button(
                                    onClick = { editingPersona = null; showPersonaWizard = true },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Text("Create Persona", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(personas, key = { it.id }) { p ->
                                val isSelected = p.id == (threadPersona?.id ?: activePersonaId)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                        )
                                        .clickable {
                                            threadPersona = p.copy()
                                            scope.launch(Dispatchers.IO) {
                                                com.revtechcompany.klie.data.MemoryStore.saveThreadPersona(appCtx, threadId, p.copy())
                                            }
                                            Toast.makeText(ctx, "Persona '${p.name}' applied to this story", Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            p.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (p.description.isNotEmpty()) {
                                            Text(
                                                p.description,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                                maxLines = 2
                                            )
                                        }
                                    }
                                    if (isSelected) {
                                        Text("Selected", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            editingPersona = p
                                            showPersonaWizard = true
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(LucideIcons.Edit, contentDescription = "Edit", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }

                        // Floating action button: circle in bottom-right with +
                        IconButton(
                            onClick = {
                                editingPersona = null
                                showPersonaWizard = true
                            },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(16.dp)
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(
                                LucideIcons.Plus,
                                contentDescription = "Add Persona",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. LOCATIONS SUBPAGE
        AnimatedVisibility(
            visible = showLocationsPage,
            enter = slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)),
            exit = slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)),
            modifier = Modifier.fillMaxSize().zIndex(100f)
        ) {
            SubPageContainer(title = "Locations", onBack = { showLocationsPage = false }) {
                PlacesTab(lore, onAdd = { n, d ->
                    scope.launch(Dispatchers.IO) {
                        runCatching {
                            com.revtechcompany.klie.data.MemoryStore.saveLocation(appCtx, char.id, n, d, threadId = threadId)
                        }
                        reload()
                    }
                }, onDelete = { id ->
                    scope.launch(Dispatchers.IO) {
                        runCatching {
                            com.revtechcompany.klie.data.MemoryStore.removeLore(appCtx, char.id, id, threadId = threadId)
                        }
                        reload()
                    }
                })
            }
        }

        // 3. MEMORY SUBPAGE
        AnimatedVisibility(
            visible = showMemoriesPage,
            enter = slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)),
            exit = slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)),
            modifier = Modifier.fillMaxSize().zIndex(100f)
        ) {
            SubPageContainer(title = "Memory", onBack = { showMemoriesPage = false }) {
                MemoriesTab(memories, onAdd = { t, c ->
                    scope.launch(Dispatchers.IO) {
                        runCatching {
                            com.revtechcompany.klie.data.MemoryStore.addMemory(appCtx, char.id, t, c, threadId = threadId)
                        }
                        reload()
                    }
                }, onSave = { id, t, c ->
                    scope.launch(Dispatchers.IO) {
                        runCatching {
                            com.revtechcompany.klie.data.MemoryStore.updateMemory(appCtx, char.id, id, t, c, threadId = threadId)
                        }
                        reload()
                    }
                }, onDelete = { id ->
                    scope.launch(Dispatchers.IO) {
                        runCatching {
                            com.revtechcompany.klie.data.MemoryStore.removeMemory(appCtx, char.id, id, threadId = threadId)
                        }
                        reload()
                    }
                }, onClear = {
                    scope.launch(Dispatchers.IO) {
                        runCatching {
                            com.revtechcompany.klie.data.MemoryStore.clearMemories(appCtx, char.id, threadId = threadId)
                        }
                        reload()
                    }
                })
            }
        }

        // 4. SAVES SUBPAGE
        AnimatedVisibility(
            visible = showSavesPage,
            enter = slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)),
            exit = slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)),
            modifier = Modifier.fillMaxSize().zIndex(100f)
        ) {
            SubPageContainer(title = "Saves (Checkpoints)", onBack = { showSavesPage = false }) {
                SavesTab(
                    cps = cps,
                    msgCount = state.messages.size,
                    onCreate = { name ->
                        scope.launch(Dispatchers.IO) {
                            runCatching {
                                com.revtechcompany.klie.data.MemoryStore.createCheckpoint(
                                    appCtx, threadId, char.id, char.name, name, state.messages
                                )
                            }
                            reload()
                        }
                    },
                    onRestore = { cp ->
                        vm.restoreCheckpoint(appCtx, cp)
                        Toast.makeText(ctx, "Checkpoint restored", Toast.LENGTH_SHORT).show()
                        showSavesPage = false
                        onClose()
                    },
                    onDelete = { id ->
                        scope.launch(Dispatchers.IO) {
                            runCatching {
                                com.revtechcompany.klie.data.MemoryStore.deleteCheckpoint(appCtx, threadId, id)
                            }
                            reload()
                        }
                    }
                )
            }
        }

        // 5. ADD CHARACTER SUBPAGE
        AnimatedVisibility(
            visible = showAddCharacterPage,
            enter = slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)),
            exit = slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)),
            modifier = Modifier.fillMaxSize().zIndex(100f)
        ) {
            SubPageContainer(title = "Add to Story", onBack = { showAddCharacterPage = false }) {
                AddCharacterToStoryContent(
                    currentThreadId = threadId,
                    currentCharId = char.id,
                    onAdd = { addedChar ->
                        SessionManager.addStoryCharacter(threadId, addedChar)
                        showAddCharacterPage = false
                        Toast.makeText(ctx, "${addedChar.name} added to story", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }

    // PERSONA WIZARD FULL-SCREEN SLIDE
    AnimatedVisibility(
        visible = showPersonaWizard,
        enter = slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)),
        exit = slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)),
        modifier = Modifier.fillMaxSize().zIndex(110f)
    ) {
        PersonaStepWizardContent(
            initialPersona = editingPersona,
            onDismiss = {
                showPersonaWizard = false
                editingPersona = null
            },
            onSave = { newPersona ->
                scope.launch {
                    SessionManager.savePersonaItem(newPersona)
                    showPersonaWizard = false
                    editingPersona = null
                }
            }
        )
    }

    // DIALOG: REPORT
    if (showReportDialog) {
        var reportReason by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { showReportDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Report Chat", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        IconButton(onClick = { showReportDialog = false }, modifier = Modifier.size(28.dp)) {
                            Icon(LucideIcons.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                        }
                    }
                    Text("Help us keep Klie safe. Describe what happened:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    OutlinedTextField(
                        value = reportReason,
                        onValueChange = { reportReason = it },
                        placeholder = { Text("Reason for report...") },
                        modifier = Modifier.fillMaxWidth().height(100.dp)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Button(
                            onClick = {
                                showReportDialog = false
                                Toast.makeText(ctx, "Report submitted. Thank you.", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text("Submit")
                        }
                    }
                }
            }
        }
    }

    // DIALOG: DELETE CHAT CONFIRMATION
    if (showDeleteChatConfirm) {
        Dialog(onDismissRequest = { showDeleteChatConfirm = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Delete this chat?", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        IconButton(onClick = { showDeleteChatConfirm = false }, modifier = Modifier.size(28.dp)) {
                            Icon(LucideIcons.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(
                        "All messages in this conversation with ${char.name} will be permanently erased.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Button(
                            onClick = {
                                showDeleteChatConfirm = false
                                vm.deleteThread(threadId)
                                onClose()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = KlieColors.Red,
                                contentColor = Color.White
                            )
                        ) {
                            Text("Delete")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubPageContainer(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        LucideIcons.ArrowLeft,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxSize()) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsMenuItemRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    trailing: @Composable (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            )
        }
        if (trailing != null) {
            trailing()
        } else {
            Icon(
                LucideIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun cleanPromptDescription(raw: String, shortDesc: String): String {
    if (shortDesc.isNotBlank() && !shortDesc.contains("---[")) {
        return shortDesc.trim()
    }
    var clean = raw
    val tag = "---[SHORT DESCRIPTION]---"
    if (clean.contains(tag)) {
        clean = clean.substringAfter(tag).trim()
    }
    val nextTagIdx = clean.indexOf("---[")
    if (nextTagIdx != -1) {
        clean = clean.substring(0, nextTagIdx).trim()
    }
    return clean.lines().firstOrNull { it.isNotBlank() }?.trim() ?: clean.take(80).trim()
}

@Composable
private fun AddCharacterToStoryContent(
    currentThreadId: String,
    currentCharId: String,
    onAdd: (KlieCharacter) -> Unit
) {
    val publicChars by SessionManager.characters.collectAsState()
    val myChars by SessionManager.myCharacters.collectAsState()
    var tabIndex by remember { mutableStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }

    val currentStoryChars = SessionManager.getStoryCharacters(currentThreadId)
    val excludeIds = remember(currentCharId, currentStoryChars) {
        setOf(currentCharId) + currentStoryChars.map { it.id }.toSet()
    }

    val displayList = remember(tabIndex, searchQuery, publicChars, myChars, excludeIds) {
        val raw = if (tabIndex == 0) publicChars.filter { !it.isPrivate } else myChars
        val available = raw.filterNot { excludeIds.contains(it.id) }
        if (searchQuery.isBlank()) available
        else available.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
            it.description.contains(searchQuery, ignoreCase = true) ||
            it.shortDescription.contains(searchQuery, ignoreCase = true)
        }
    }

    Column(Modifier.fillMaxSize()) {
        // Same SearchField as in HomeScreen
        SearchField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = "Search characters…"
        )
        Spacer(Modifier.height(12.dp))

        // Tab switcher: Public vs Private
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                .padding(3.dp)
        ) {
            listOf("Public", "My Characters (Private)").forEachIndexed { index, label ->
                val isSel = tabIndex == index
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSel) MaterialTheme.colorScheme.surface else Color.Transparent)
                        .clickable { tabIndex = index },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (displayList.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (searchQuery.isNotBlank()) "No characters matching '$searchQuery'."
                    else if (tabIndex == 0) "No public characters available to add."
                    else "No private characters found.",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(displayList, key = { it.id }) { c ->
                    val cleanDesc = remember(c.id, c.description, c.shortDescription) {
                        cleanPromptDescription(c.description, c.shortDescription)
                    }
                    val url = remember(c.imageUrl) { SecureStore.safeImageUrl(c.imageUrl) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .clickable { onAdd(c) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (url != null) {
                            AsyncImage(
                                model = url,
                                contentDescription = c.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    c.name.take(2).uppercase(),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                c.name.htmlDecoded(),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (cleanDesc.isNotEmpty()) {
                                Text(
                                    cleanDesc.take(65) + if (cleanDesc.length > 65) "..." else "",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                    maxLines = 1
                                )
                            }
                        }
                        Button(
                            onClick = { onAdd(c) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 5.dp),
                            modifier = Modifier.height(32.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text("Add", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlacesTab(
    lore: List<com.revtechcompany.klie.data.LoreEntry>,
    onAdd: (String, String) -> Unit,
    onDelete: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Known places (${lore.size})", fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Place name", fontSize = 13.sp) },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    placeholder = { Text("Description", fontSize = 13.sp) },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onAdd(name, desc)
                            name = ""
                            desc = ""
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) {
                    Text("Add place", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        items(lore, key = { it.id }) { l ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(l.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    if (l.description.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        Text(l.description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    }
                }
                IconButton(onClick = { onDelete(l.id) }) {
                    Icon(LucideIcons.Trash, contentDescription = "Delete", tint = KlieColors.Red.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun MemoriesTab(
    memories: List<com.revtechcompany.klie.data.MemoryEntry>,
    onAdd: (String, String) -> Unit,
    onSave: (String, String, String) -> Unit,
    onDelete: (String) -> Unit,
    onClear: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf<String?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editContent by remember { mutableStateOf("") }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("What the AI remembers (${memories.size})", fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.weight(1f))
                if (memories.isNotEmpty()) {
                    TextButton(onClick = onClear) { Text("Clear all", fontSize = 12.sp, color = KlieColors.Red) }
                }
            }
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text("Title (optional)", fontSize = 13.sp) },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    placeholder = { Text("Memory details", fontSize = 13.sp) },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                Button(
                    onClick = {
                        if (content.isNotBlank()) {
                            onAdd(title.ifBlank { "Manual Memory" }, content)
                            title = ""
                            content = ""
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) {
                    Text("Add Memory", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        items(memories, key = { it.id }) { m ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    .padding(14.dp)
            ) {
                if (editingId == m.id) {
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        placeholder = { Text("Title") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = editContent,
                        onValueChange = { editContent = it },
                        placeholder = { Text("Memory") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onSave(m.id, editTitle.ifBlank { m.title }, editContent)
                                editingId = null
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("Save", fontSize = 12.sp) }
                        TextButton(onClick = { editingId = null }) { Text("Cancel", fontSize = 12.sp) }
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(m.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        IconButton(onClick = {
                            editingId = m.id
                            editTitle = m.title
                            editContent = m.content
                        }, modifier = Modifier.size(28.dp)) {
                            Icon(LucideIcons.Edit, contentDescription = "Edit", modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { onDelete(m.id) }, modifier = Modifier.size(28.dp)) {
                            Icon(LucideIcons.Trash, contentDescription = "Delete", tint = KlieColors.Red.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
                        }
                    }
                    if (m.content.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(m.content, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SavesTab(
    cps: List<com.revtechcompany.klie.data.CheckpointData>,
    msgCount: Int,
    onCreate: (String) -> Unit,
    onRestore: (com.revtechcompany.klie.data.CheckpointData) -> Unit,
    onDelete: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    val fmt = remember { java.text.SimpleDateFormat("dd MMM HH:mm", java.util.Locale.getDefault()) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Checkpoints ($msgCount messages now)", fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text("Restoring brings back messages, memories and places exactly as saved.",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Checkpoint name", fontSize = 13.sp) },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                Button(
                    onClick = {
                        onCreate(name.ifBlank { "Checkpoint" })
                        name = ""
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.height(48.dp)
                ) { Text("Save", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
        }
        items(cps, key = { it.id }) { cp ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(cp.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(2.dp))
                    Text("${cp.messages.size} msgs · ${cp.memories.size} memories · ${fmt.format(java.util.Date(cp.createdAt))}",
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                }
                Button(
                    onClick = { onRestore(cp) },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) { Text("Restore", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = { onDelete(cp.id) }) {
                    Icon(LucideIcons.Trash, contentDescription = "Delete", tint = KlieColors.Red.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}


// *action* emphasis rendering: emphasized spans are italic + grey, plain
// text keeps the bubble color. Unmatched ** stays literal.
@Composable
private fun chatAnnotated(
    content: String,
    base: androidx.compose.ui.graphics.Color,
    emph: androidx.compose.ui.graphics.Color
): androidx.compose.ui.text.AnnotatedString {
    // Cheap path: no asterisks, no work per token while streaming.
    if (!content.contains('*')) {
        return androidx.compose.ui.text.AnnotatedString(content)
    }
    return buildAnnotatedString {
        com.revtechcompany.klie.data.parseEmphasis(content).forEach { seg ->
            if (seg.italic) {
                withStyle(SpanStyle(color = emph, fontStyle = FontStyle.Italic)) { append(seg.text) }
            } else {
                withStyle(SpanStyle(color = base)) { append(seg.text) }
            }
        }
    }
}
