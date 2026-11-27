package com.revtechcompany.klie.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import com.revtechcompany.klie.ui.theme.ThemeMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

// Session management — website backend auth routes (same JSON shapes as Swift:
// {email, password, referredBy?} in, {sessionToken|token, siteuser|user{id,...}} out).
// Singleton object (the UI treats SessionManager as a global store): holds the
// current userId + session token in SecureStore, exposes the profile, catalog,
// playlist, persona and provider state the Me/Chat/Wizard screens bind to.
// Everything is implemented against SecureStore/KlieApi/Models — no stubs.
// Persistence that must not block composition runs on an internal IO scope;
// suspend entry points do the same work inline.

data class AuthResult(
    val userId: String,
    val email: String,
    val sessionToken: String
)

object SessionManager {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var store: SecureStore? = null

    fun ensureStore(context: Context) {
        if (store == null) store = SecureStore(context.applicationContext)
    }

    // Observable profile / catalog state.

    private val _loggedIn = MutableStateFlow(false)
    val loggedIn: StateFlow<Boolean> = _loggedIn.asStateFlow()

    private val _currentUserId = MutableStateFlow("")
    val currentUserId: StateFlow<String> = _currentUserId.asStateFlow()

    private val _currentUserName = MutableStateFlow("")
    val currentUserName: StateFlow<String> = _currentUserName.asStateFlow()

    private val _currentPlan = MutableStateFlow("PRO")
    val currentPlan: StateFlow<String> = _currentPlan.asStateFlow()

    private val _subscriptionStatus = MutableStateFlow("none")
    val subscriptionStatus: StateFlow<String> = _subscriptionStatus.asStateFlow()

    private val _points = MutableStateFlow(0)
    val points: StateFlow<Int> = _points.asStateFlow()

    private val _avatarUrl = MutableStateFlow<String?>(null)
    val avatarUrl: StateFlow<String?> = _avatarUrl.asStateFlow()

    private val _bannerUrl = MutableStateFlow<String?>(null)
    val bannerUrl: StateFlow<String?> = _bannerUrl.asStateFlow()

    private val _capabilities = MutableStateFlow<List<String>>(emptyList())
    val capabilities: StateFlow<List<String>> = _capabilities.asStateFlow()

    private val _promoCode = MutableStateFlow("KLIE-MEMBER")
    val promoCode: StateFlow<String> = _promoCode.asStateFlow()

    private val _chatsCount = MutableStateFlow(0)
    val chatsCount: StateFlow<Int> = _chatsCount.asStateFlow()

    // Starts empty (no fake placeholders): Home renders a skeleton until the
    // first real catalog arrives (or the cached catalog is restored).
    private val _characters = MutableStateFlow<List<KlieCharacter>>(emptyList())
    val characters: StateFlow<List<KlieCharacter>> = _characters.asStateFlow()

    // True once the catalog has been fetched (or restored) at least once.
    private val _charactersLoaded = MutableStateFlow(false)
    val charactersLoaded: StateFlow<Boolean> = _charactersLoaded.asStateFlow()

    private val _myCharacters = MutableStateFlow<List<KlieCharacter>>(emptyList())
    val myCharacters: StateFlow<List<KlieCharacter>> = _myCharacters.asStateFlow()

    // Synchronous in-memory caches (safe to read from composition).

    private val charactersMutex = Mutex()
    @Volatile private var lastCharactersRefreshAt = 0L

    private var sessionToken: String? = null
    private var playlistsCache: List<KliePlaylist> =
        listOf(KliePlaylist(id = "default", name = "Favorites", isDefault = true))
    private var providersCache: List<CloudProviderEntry> = emptyList()
    private var chipsCache: List<String> = emptyList()
    private var blockedIds: MutableSet<String> = mutableSetOf()
    private var aiEngineCache = "local"
    private var contextCache = "8K"
    // On-device reply length: "brief" | "normal" | "detailed" (see ResponseTab).
    private var chatLengthCache = "normal"
    private var nsfwCache = false
    private val _nsfwEnabled = MutableStateFlow(false)
    val nsfwEnabled: StateFlow<Boolean> = _nsfwEnabled.asStateFlow()
    private val _storyCharacters = MutableStateFlow<Map<String, List<KlieCharacter>>>(emptyMap())
    val storyCharacters: StateFlow<Map<String, List<KlieCharacter>>> = _storyCharacters.asStateFlow()
    private var modelDownloadedCache = false
    private var personaCache: UserPersona? = null
    private var personasListCache: List<UserPersona> = emptyList()
    private val _personas = MutableStateFlow<List<UserPersona>>(emptyList())
    val personas: StateFlow<List<UserPersona>> = _personas.asStateFlow()
    private val _activePersonaId = MutableStateFlow<String>("")
    val activePersonaId: StateFlow<String> = _activePersonaId.asStateFlow()
    private var byokCache: MutableMap<String, String> = mutableMapOf()
    private var selectedCharacterId: String? = null
    private var backupSnapshot: String? = null
    // Appearance override (device-global so Onboarding follows it too).
    // SYSTEM = follow OS (default), LIGHT/DARK = forced scheme.
    private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        ioScope.launch { runCatching { store?.putPref(KEY_THEME_MODE, mode.name) } }
    }

    suspend fun loadThemeMode(): ThemeMode {
        val s = store ?: return _themeMode.value
        // Migrate legacy boolean dark-mode flag if present.
        val legacy = runCatching { s.getPref(KEY_DARK_MODE_LEGACY) }.getOrNull()
        val raw = runCatching { s.getPref(KEY_THEME_MODE) }.getOrNull()
        val resolved = when {
            !raw.isNullOrEmpty() -> ThemeMode.fromName(raw)
            legacy == "1" || legacy.equals("true", ignoreCase = true) -> ThemeMode.DARK
            legacy == "0" || legacy.equals("false", ignoreCase = true) -> ThemeMode.LIGHT
            else -> ThemeMode.SYSTEM
        }
        _themeMode.value = resolved
        return resolved
    }

    suspend fun restore(): Boolean {
        val s = store ?: return false
        runCatching { loadThemeMode() }
        val uid = s.getCurrentUserId()
        val token = if (!uid.isNullOrEmpty()) s.getSessionToken(uid) else null
        if (uid.isNullOrEmpty() || token.isNullOrEmpty()) {
            _loggedIn.value = false
            return false
        }
        sessionToken = token
        _currentUserId.value = uid
        // Restore cached catalog first before marking loggedIn to avoid showing empty state on Home
        runCatching { readPref(uid, KEY_CATALOG)?.let { json.decodeFromString<List<KlieCharacter>>(it) } }
            .getOrNull()?.takeIf { it.isNotEmpty() }?.let { cached ->
                _characters.value = cached
                _charactersLoaded.value = true
                _myCharacters.value = cached.filter { it.creatorId == uid }
            }
        _loggedIn.value = true
        runCatching { readPref(uid, KEY_USER)?.let { json.decodeFromString<SessionUser>(it) } }
            .getOrNull()?.let { applyUser(it) }
        runCatching { readPref(uid, KEY_PLAYLISTS)?.let { json.decodeFromString<List<KliePlaylist>>(it) } }
            .getOrNull()?.takeIf { it.isNotEmpty() }?.let { playlistsCache = it }
        runCatching { readPref(uid, KEY_PROVIDERS)?.let { json.decodeFromString<List<CloudProviderEntry>>(it) } }
            .getOrNull()?.let { meta ->
                providersCache = meta.map { e ->
                    val k = runCatching { s.getSecret(uid, entrySecretKey(e.id)) }.getOrNull().orEmpty()
                    if (k.isNotEmpty()) {
                        byokCache[e.provider.lowercase()] = k
                        e.copy(key = k)
                    } else e
                }
            }
        runCatching { readPref(uid, KEY_CHIPS)?.let { json.decodeFromString<List<String>>(it) } }
            .getOrNull()?.let { chipsCache = it }
        runCatching { readPref(uid, KEY_PERSONA)?.let { json.decodeFromString<UserPersona>(it) } }
            .getOrNull()?.let { personaCache = it }
        runCatching { readPref(uid, KEY_PERSONAS_LIST)?.let { json.decodeFromString<List<UserPersona>>(it) } }
            .getOrNull()?.let { list ->
                personasListCache = list
                _personas.value = list
            }
        runCatching { readPref(uid, KEY_ACTIVE_PERSONA_ID) }.getOrNull()?.let { id ->
            if (!id.isNullOrEmpty()) _activePersonaId.value = id
        }
        runCatching { readPref(uid, KEY_BANNER_URL) }.getOrNull()?.takeIf { !it.isNullOrEmpty() }?.let {
            _bannerUrl.value = it
        }
        if (_personas.value.isEmpty() && personaCache != null) {
            val p = personaCache!!.copy(id = if (personaCache!!.id.isEmpty()) "default" else personaCache!!.id)
            personasListCache = listOf(p)
            _personas.value = listOf(p)
            _activePersonaId.value = p.id
        }
        runCatching { readPref(uid, KEY_AI_ENGINE) }.getOrNull()?.takeIf { !it.isNullOrEmpty() }?.let {
            aiEngineCache = it
        }
        runCatching { readPref(uid, KEY_CONTEXT) }.getOrNull()?.takeIf { !it.isNullOrEmpty() }?.let {
            contextCache = it
        }
        runCatching { readPref(uid, KEY_CHAT_LENGTH) }.getOrNull()?.takeIf { !it.isNullOrEmpty() }?.let {
            chatLengthCache = if (it == "brief" || it == "detailed") it else "normal"
        }
        runCatching { readPref(uid, KEY_NSFW) }.getOrNull()?.let {
            val isEnabled = it == "1"
            nsfwCache = isEnabled
            _nsfwEnabled.value = isEnabled
        }
        runCatching { readPref(uid, KEY_MODEL_DL) }.getOrNull()?.let {
            modelDownloadedCache = it == "1"
        }
        runCatching { readPref(uid, KEY_SELECTED_CHARACTER) }.getOrNull()?.takeIf { !it.isNullOrEmpty() }?.let {
            selectedCharacterId = it
        }
        // Restore the last catalog from disk so Home paints instantly; the
        // network refresh below then replaces it in the background.
        runCatching { readPref(uid, KEY_CATALOG)?.let { json.decodeFromString<List<KlieCharacter>>(it) } }
            .getOrNull()?.takeIf { it.isNotEmpty() }?.let { cached ->
                _characters.value = cached
                _charactersLoaded.value = true
                _myCharacters.value = cached.filter { it.creatorId == uid }
            }
        runCatching { s.getSecret(uid, SecureStore.KEY_BYOK_ONBOARDING) }.getOrNull()
            ?.takeIf { it.isNotEmpty() }?.let { byokCache["onboarding"] = it }
        runCatching { refreshCharacters() }
        return true
    }

    suspend fun currentToken(): String? {
        sessionToken?.takeIf { it.isNotEmpty() }?.let { return it }
        val s = store ?: return null
        val uid = _currentUserId.value.ifEmpty { s.getCurrentUserId() } ?: return null
        if (uid.isEmpty()) return null
        return s.getSessionToken(uid)?.also { sessionToken = it }
    }

    suspend fun signup(email: String, password: String, referredBy: String? = null): AuthResult {
        val clean = email.trim()
        val body = buildJsonObject {
            put("email", clean)
            put("password", password)
            if (!referredBy.isNullOrEmpty()) put("referredBy", referredBy)
        }
        // Native desktop route (JSON, desktop-key). Always ends in
        // requiresVerification — the UI must show the code screen.
        val res = KlieApi.postWebsite("api/desktop/auth/signup", body)
        if (extractToken(res) != null) return persist(res, clean)
        val mail = res["email"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() } ?: clean
        throw NeedsVerification(mail)
    }

    suspend fun login(email: String, password: String): AuthResult {
        val clean = email.trim()
        // Native desktop route (JSON, desktop-key) — NOT /api/auth/login,
        // which is the web-form route (form-data + Turnstile + 303 redirect).
        try {
            return persist(KlieApi.login(clean, password), clean)
        } catch (e: KlieApiException) {
            if (e.code == 403 && e.message?.contains("verify", ignoreCase = true) == true) {
                throw NeedsVerification(clean)
            }
            throw e
        }
    }

    suspend fun verifyCode(email: String, code: String): Boolean {
        val body = buildJsonObject {
            put("email", email.trim())
            put("code", code.trim())
        }
        // Returns {success:true} — no session yet; the user logs in after.
        KlieApi.postWebsite("api/auth/verify-code", body)
        return true
    }

    suspend fun resendVerification(email: String): Boolean {
        val body = buildJsonObject { put("email", email.trim()) }
        runCatching { KlieApi.postWebsite("api/auth/resend-verification", body) }.getOrNull()
        return true
    }

    /**
     * Completes browser OAuth inside the app: the user signs in with
     * Google/Discord/GitHub in the browser, the site shows an 8-character
     * one-time code, and this redeems it for a session. OAuth users never
     * need passwords or email codes on this path.
     */
    suspend fun loginWithLinkCode(code: String): AuthResult {
        val res = KlieApi.redeemLinkCode(code)
        val email = runCatching {
            res["user"]?.jsonObject?.get("email")?.jsonPrimitive?.contentOrNull
        }.getOrNull().orEmpty()
        return persist(res, email)
    }

    suspend fun logout() {
        val s = store
        val uid = _currentUserId.value.ifEmpty { s?.getCurrentUserId() }
        if (uid != null && uid.isNotEmpty()) {
            runCatching { s?.getSessionToken(uid)?.let { KlieApi.logout(it) } }
            runCatching { s?.wipeUserStorage(uid) }
        } else {
            runCatching { KlieApi.logout(null) }
        }
        runCatching { s?.saveCurrentUserId(null) }
        runCatching { s?.putPref(SecureStore.KEY_PLAN_CACHE, null) }
        runCatching { s?.putPref(SecureStore.KEY_CAPABILITIES_CACHE, null) }
        sessionToken = null
        byokCache.clear()
        personaCache = null
        _currentUserId.value = ""
        _currentUserName.value = ""
        _currentPlan.value = "PRO"
        _subscriptionStatus.value = "none"
        _points.value = 0
        _avatarUrl.value = null
        _capabilities.value = emptyList()
        _promoCode.value = "KLIE-MEMBER"
        _chatsCount.value = 0
        _characters.value = emptyList()
        _charactersLoaded.value = false
        lastCharactersRefreshAt = 0L
        _myCharacters.value = emptyList()
        _loggedIn.value = false
    }

    // Catalog / selection.

    suspend fun refreshCharacters(force: Boolean = false) {
        // Coalesce duplicate calls (App.restore + Home's LaunchedEffect both fire
        // on cold start): one bootstrap request at a time, and skip a second
        // fetch that arrives right after a successful one unless forced.
        charactersMutex.withLock {
            val now = System.currentTimeMillis()
            if (!force && now - lastCharactersRefreshAt < CHARACTERS_REFRESH_DEBOUNCE_MS) return
            val token = currentToken()
            val charsResult = runCatching {
                val resp = KlieApi.bootstrap(sfw = !nsfwCache, token = token)
                parseBootstrap(resp).characters
            }
            charsResult.exceptionOrNull()?.let { err ->
                android.util.Log.e("SessionManager", "refreshCharacters failed: ${err.message}", err)
            }
            val chars = charsResult.getOrNull()
            if (chars != null) {
                _characters.value = chars
                _charactersLoaded.value = true
                lastCharactersRefreshAt = System.currentTimeMillis()
                val uid = _currentUserId.value
                _myCharacters.value =
                    if (uid.isEmpty()) emptyList() else chars.filter { it.creatorId == uid }
                // Local catalog cache → instant Home on the next launch.
                runCatching { json.encodeToString(chars) }.getOrNull()?.let { raw ->
                    val cacheUid = uid
                    ioScope.launch {
                        runCatching {
                            store?.let { s ->
                                if (cacheUid.isNotEmpty()) s.putUserPref(cacheUid, KEY_CATALOG, raw)
                                else s.putPref(KEY_CATALOG, raw)
                            }
                        }
                    }
                }
            } else if (_characters.value.isEmpty()) {
                // Network failed and there is nothing cached: stop the skeleton
                // instead of shimmering forever.
                _charactersLoaded.value = true
            }
        }
        // Conversation count is not needed to paint the grid: fetch it off the
        // critical path so characters show up immediately.
        val token = currentToken()
        if (!token.isNullOrEmpty()) {
            ioScope.launch {
                runCatching { KlieApi.fetchConversations(token).size }.getOrNull()?.let {
                    _chatsCount.value = it
                }
            }
        }
    }

    fun selectCharacter(char: KlieCharacter) {
        selectedCharacterId = char.id
        persistPref(KEY_SELECTED_CHARACTER, char.id)
    }

    // BYOK keys (memory first, encrypted secrets second, onboarding fallback last).

    suspend fun byokKey(provider: String): String? {
        val norm = provider.trim().lowercase()
        byokCache[norm]?.takeIf { it.isNotEmpty() }?.let { return it }
        providersCache.firstOrNull { it.provider.lowercase() == norm && it.key.isNotEmpty() }
            ?.let { return it.key }
        val s = store ?: return byokCache["onboarding"]?.takeIf { it.isNotEmpty() }
        val uid = _currentUserId.value.ifEmpty { s.getCurrentUserId() ?: "" }
        if (uid.isEmpty()) return byokCache["onboarding"]?.takeIf { it.isNotEmpty() }
        runCatching { s.getSecret(uid, "byok.$norm") }.getOrNull()
            ?.takeIf { it.isNotEmpty() }?.let { byokCache[norm] = it; return it }
        return runCatching { s.getSecret(uid, SecureStore.KEY_BYOK_ONBOARDING) }.getOrNull()
            ?.takeIf { it.isNotEmpty() }?.also { byokCache["onboarding"] = it }
            ?: byokCache["onboarding"]?.takeIf { it.isNotEmpty() }
    }

    fun saveOnboardingKey(key: String) {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) return
        byokCache["onboarding"] = trimmed
        val uid = _currentUserId.value
        ioScope.launch {
            val s = store ?: return@launch
            if (uid.isNotEmpty()) s.putSecret(uid, SecureStore.KEY_BYOK_ONBOARDING, trimmed)
            else s.putPref(KEY_BYOK_ONBOARDING_GLOBAL, trimmed)
        }
    }

    fun setCloudProvider(provider: String) {
        val norm = provider.trim().lowercase().ifEmpty { return }
        val key = byokCache[norm] ?: byokCache["onboarding"].orEmpty()
        val existing = providersCache.firstOrNull { it.provider.lowercase() == norm }
        providersCache = if (existing != null) {
            providersCache.map {
                if (it.provider.lowercase() == norm) it.copy(active = true, key = it.key.ifEmpty { key })
                else it.copy(active = false)
            }
        } else {
            (providersCache.map { it.copy(active = false) } +
                CloudProviderEntry(id = norm, provider = norm, key = key, active = true, label = norm))
        }
        persistProviders()
    }

    // Profile.

    suspend fun updateDisplayName(displayName: String) {
        val prev = _currentUserName.value
        val clean = displayName.trim()
        // Optimistic update: instantly update UI & persistent local state
        _currentUserName.value = clean
        persistSnapshot()
        try {
            val token = currentToken() ?: throw KlieApiException(401, "Not authenticated.")
            KlieApi.updateProfile(displayName = clean, token = token)
        } catch (e: Exception) {
            _currentUserName.value = prev
            persistSnapshot()
            throw e
        }
    }

    suspend fun uploadUserAvatar(bytes: ByteArray): String {
        val prev = _avatarUrl.value
        // Optimistic preview: display immediate data-uri
        val optimisticDataUri = "data:image/jpeg;base64," + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        _avatarUrl.value = optimisticDataUri
        persistSnapshot()
        return try {
            val token = currentToken() ?: throw KlieApiException(401, "Not authenticated.")
            val uploadedUrl = KlieApi.uploadAvatar(bytes, token)
            KlieApi.updateProfile(profileImageUrl = uploadedUrl, token = token)
            _avatarUrl.value = uploadedUrl
            persistSnapshot()
            uploadedUrl
        } catch (e: Exception) {
            _avatarUrl.value = prev
            persistSnapshot()
            throw e
        }
    }

    suspend fun deleteUserAvatar() {
        val prev = _avatarUrl.value
        // Optimistic deletion
        _avatarUrl.value = null
        persistSnapshot()
        try {
            val token = currentToken() ?: throw KlieApiException(401, "Not authenticated.")
            KlieApi.updateProfile(clearProfileImage = true, token = token)
        } catch (e: Exception) {
            _avatarUrl.value = prev
            persistSnapshot()
            throw e
        }
    }

    suspend fun uploadUserBanner(bytes: ByteArray): String {
        val prev = _bannerUrl.value
        // Optimistic preview: display immediate data-uri
        val optimisticDataUri = "data:image/jpeg;base64," + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        _bannerUrl.value = optimisticDataUri
        persistPref(KEY_BANNER_URL, optimisticDataUri)
        persistSnapshot()
        return try {
            val token = currentToken() ?: throw KlieApiException(401, "Not authenticated.")
            val uploadedUrl = KlieApi.uploadAvatar(bytes, token)
            KlieApi.updateProfile(bannerImageUrl = uploadedUrl, token = token)
            _bannerUrl.value = uploadedUrl
            persistPref(KEY_BANNER_URL, uploadedUrl)
            persistSnapshot()
            uploadedUrl
        } catch (e: Exception) {
            _bannerUrl.value = prev
            persistPref(KEY_BANNER_URL, prev.orEmpty())
            persistSnapshot()
            throw e
        }
    }

    suspend fun deleteUserBanner() {
        val prev = _bannerUrl.value
        // Optimistic deletion
        _bannerUrl.value = null
        val uid = _currentUserId.value
        if (uid.isNotEmpty()) {
            store?.putUserPref(uid, KEY_BANNER_URL, null)
        }
        persistSnapshot()
        val token = currentToken()
        if (token != null) {
            runCatching { KlieApi.updateProfile(clearBannerImage = true, token = token) }
                .onFailure {
                    _bannerUrl.value = prev
                    persistSnapshot()
                }
        }
    }

    suspend fun deleteAccount(password: String = "") {
        val token = currentToken() ?: throw KlieApiException(401, "Not authenticated.")
        KlieApi.deleteAccount(token, password)
        logout()
    }

    suspend fun deleteCharacter(characterId: String) {
        val token = currentToken() ?: throw KlieApiException(401, "Not authenticated.")
        KlieApi.deleteCharacter(characterId, token)
        _myCharacters.value = _myCharacters.value.filterNot { it.id == characterId }
        _characters.value = _characters.value.filterNot { it.id == characterId }
        _downloaded.value = _downloaded.value.filterNot { it.id == characterId }
        runCatching { refreshCharacters() }
    }

    // Re-syncs the avatar/name from the server profile (used after an avatar change).
    suspend fun pickAvatar() {
        val token = currentToken() ?: return
        runCatching { parseSessionUser(KlieApi.me(token)) }.getOrNull()?.let {
            applyUser(it)
            persistSnapshot()
        }
    }

    fun clearBlocked() {
        blockedIds.clear()
    }

    // Backup snapshot (playlists + persona + chips + provider metadata, never raw keys).

    fun exportBackup() {
        val snapshot = buildJsonObject {
            put("version", 1)
            put("playlists", runCatching { json.encodeToString(playlistsCache) }.getOrNull().orEmpty())
            put("persona", runCatching {
                json.encodeToString(personaCache ?: UserPersona())
            }.getOrNull().orEmpty())
            put("chips", runCatching { json.encodeToString(chipsCache) }.getOrNull().orEmpty())
            put(
                "providers",
                runCatching { json.encodeToString(providersCache.map { it.copy(key = "") }) }
                    .getOrNull().orEmpty()
            )
        }.toString()
        backupSnapshot = snapshot
        persistPref(KEY_BACKUP, snapshot)
    }

    fun importBackup() {
        ioScope.launch {
            val raw = backupSnapshot
                ?: _currentUserId.value.takeIf { it.isNotEmpty() }?.let { readPref(it, KEY_BACKUP) }
                ?: store?.getPref(KEY_BACKUP)
                ?: return@launch
            runCatching {
                val root = json.parseToJsonElement(raw).jsonObject
                root["playlists"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() }?.let {
                    json.decodeFromString<List<KliePlaylist>>(it).takeIf { list -> list.isNotEmpty() }?.let { lists ->
                        playlistsCache = lists
                    }
                }
                root["persona"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() }?.let {
                    personaCache = json.decodeFromString<UserPersona>(it)
                }
                root["chips"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() }?.let {
                    chipsCache = json.decodeFromString<List<String>>(it)
                }
                root["providers"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() }?.let {
                    json.decodeFromString<List<CloudProviderEntry>>(it).takeIf { list -> list.isNotEmpty() }?.let { meta ->
                        providersCache = meta
                        persistProviders()
                    }
                }
            }
        }
    }

    // Persona.

    fun addPoint(character: KlieCharacter? = null) {
        val next = _points.value + 1
        _points.value = next
        val uid = _currentUserId.value
        if (uid.isNotEmpty()) {
            ioScope.launch {
                runCatching {
                    readPref(uid, KEY_USER)?.let { json.decodeFromString<SessionUser>(it) }
                }?.getOrNull()?.let { user ->
                    applyUser(user.copy(points = next))
                    persistPref(KEY_USER, json.encodeToString(user.copy(points = next)))
                }
            }
        }
        if (character != null && character.creatorId.isNotEmpty() && character.creatorId != uid) {
            val charId = character.id
            // Increment local character points in catalog state
            _characters.value = _characters.value.map { c ->
                if (c.id == charId) c.copy(points = c.points + 1) else c
            }
            ioScope.launch {
                val token = runCatching { currentToken() }.getOrNull()
                runCatching { KlieApi.incrementCharacterPoints(charId, token) }
            }
        }
    }

    suspend fun loadPersona(): UserPersona? {
        personaCache?.let { return it }
        val uid = _currentUserId.value
        val s = store ?: return null
        return runCatching {
            (if (uid.isNotEmpty()) readPref(uid, KEY_PERSONA) else s.getPref(KEY_PERSONA))
                ?.let { json.decodeFromString<UserPersona>(it) }
        }.getOrNull()?.also { personaCache = it }
    }

    suspend fun savePersona(
        name: String,
        sex: String,
        description: String,
        personality: String,
        body: String,
        clothing: String,
        gadgets: String
    ) {
        val existing = personaCache
        val id = existing?.id?.ifEmpty { "persona-1" } ?: "persona-1"
        val persona = UserPersona(
            id = id,
            name = name.trim(),
            sex = sex.trim(),
            description = description.trim(),
            personality = personality.trim(),
            body = body.trim(),
            clothing = clothing.trim(),
            gadgets = gadgets.trim()
        )
        personaCache = persona
        val currentList = _personas.value.filterNot { it.id == id } + persona
        _personas.value = currentList
        personasListCache = currentList
        _activePersonaId.value = id
        runCatching { json.encodeToString(persona) }.getOrNull()?.let { persistPref(KEY_PERSONA, it) }
        runCatching { json.encodeToString(currentList) }.getOrNull()?.let { persistPref(KEY_PERSONAS_LIST, it) }
        persistPref(KEY_ACTIVE_PERSONA_ID, id)
    }

    suspend fun savePersonaItem(persona: UserPersona) {
        val id = persona.id.ifEmpty { UUID.randomUUID().toString() }
        val item = persona.copy(id = id)
        val currentList = _personas.value.filterNot { it.id == id } + item
        _personas.value = currentList
        personasListCache = currentList
        _activePersonaId.value = id
        personaCache = item
        runCatching { json.encodeToString(item) }.getOrNull()?.let { persistPref(KEY_PERSONA, it) }
        runCatching { json.encodeToString(currentList) }.getOrNull()?.let { persistPref(KEY_PERSONAS_LIST, it) }
        persistPref(KEY_ACTIVE_PERSONA_ID, id)
    }

    suspend fun deletePersona(id: String) {
        val currentList = _personas.value.filterNot { it.id == id }
        _personas.value = currentList
        personasListCache = currentList
        runCatching { json.encodeToString(currentList) }.getOrNull()?.let { persistPref(KEY_PERSONAS_LIST, it) }
        if (_activePersonaId.value == id) {
            val fallback = currentList.firstOrNull()
            _activePersonaId.value = fallback?.id.orEmpty()
            personaCache = fallback
            runCatching { json.encodeToString(fallback ?: UserPersona()) }.getOrNull()?.let { persistPref(KEY_PERSONA, it) }
            persistPref(KEY_ACTIVE_PERSONA_ID, fallback?.id.orEmpty())
        }
    }

    fun selectPersona(id: String) {
        val found = _personas.value.find { it.id == id } ?: return
        _activePersonaId.value = id
        personaCache = found
        ioScope.launch {
            runCatching { json.encodeToString(found) }.getOrNull()?.let { persistPref(KEY_PERSONA, it) }
            persistPref(KEY_ACTIVE_PERSONA_ID, id)
        }
    }

    // Playlists / chips (synchronous for composition).

    fun loadPlaylists(): List<KliePlaylist> = playlistsCache

    fun savePlaylists(playlists: List<KliePlaylist>) {
        playlistsCache = playlists
        runCatching { json.encodeToString(playlists) }.getOrNull()?.let { persistPref(KEY_PLAYLISTS, it) }
    }

    fun loadCustomChips(): List<String> = chipsCache

    fun saveCustomChips(chips: List<String>) {
        chipsCache = chips
        runCatching { json.encodeToString(chips) }.getOrNull()?.let { persistPref(KEY_CHIPS, it) }
    }

    // Chat threads (per-user conversation list + last-100 messages each).

    private val _threads = MutableStateFlow<List<ChatThread>>(emptyList())
    val threads: StateFlow<List<ChatThread>> = _threads.asStateFlow()

    suspend fun loadThreads() {
        val uid = _currentUserId.value.ifEmpty { store?.getCurrentUserId() } ?: return
        if (uid.isEmpty()) return
        runCatching { readPref(uid, KEY_THREADS)?.let { json.decodeFromString<List<ChatThread>>(it) } }
            .getOrNull()?.let { _threads.value = it.sortedByDescending { t -> t.updatedAtMillis } }
    }

    fun saveThread(thread: ChatThread, messages: List<KlieMessage>) {
        val trimmed = messages.takeLast(100)
        val list = (_threads.value.filterNot { it.id == thread.id } + thread)
            .sortedByDescending { it.updatedAtMillis }
        _threads.value = list
        runCatching { json.encodeToString(list) }.getOrNull()?.let { persistPref(KEY_THREADS, it) }
        runCatching { json.encodeToString(trimmed) }.getOrNull()?.let {
            persistPref(KEY_THREAD_PREFIX + thread.id, it)
        }
    }

    suspend fun loadThreadMessages(threadId: String): List<KlieMessage> {
        val uid = _currentUserId.value.ifEmpty { store?.getCurrentUserId() } ?: return emptyList()
        if (uid.isEmpty()) return emptyList()
        return runCatching {
            readPref(uid, KEY_THREAD_PREFIX + threadId)
                ?.let { json.decodeFromString<List<KlieMessage>>(it) }
        }.getOrNull() ?: emptyList()
    }

    fun deleteThread(threadId: String) {
        _threads.value = _threads.value.filterNot { it.id == threadId }
        runCatching { json.encodeToString(_threads.value) }.getOrNull()?.let { persistPref(KEY_THREADS, it) }
        persistPref(KEY_THREAD_PREFIX + threadId, null)
    }

    // Downloaded characters (offline cache, per user).

    private val _downloaded = MutableStateFlow<List<KlieCharacter>>(emptyList())
    val downloadedCharacters: StateFlow<List<KlieCharacter>> = _downloaded.asStateFlow()

    suspend fun loadDownloads() {
        val uid = _currentUserId.value.ifEmpty { store?.getCurrentUserId() } ?: return
        if (uid.isEmpty()) return
        runCatching { readPref(uid, KEY_DOWNLOADS)?.let { json.decodeFromString<List<KlieCharacter>>(it) } }
            .getOrNull()?.let { _downloaded.value = it }
    }

    fun setDownloaded(char: KlieCharacter, downloaded: Boolean) {
        val list = if (downloaded) {
            (listOf(char) + _downloaded.value.filterNot { it.id == char.id })
        } else {
            _downloaded.value.filterNot { it.id == char.id }
        }
        _downloaded.value = list
        runCatching { json.encodeToString(list) }.getOrNull()?.let { persistPref(KEY_DOWNLOADS, it) }
    }

    // Model / provider settings (synchronous for composition).

    fun aiEngine(): String = aiEngineCache

    fun setAiEngine(engine: String) {
        aiEngineCache = engine.trim().lowercase().ifEmpty { "cloud" }
        persistPref(KEY_AI_ENGINE, aiEngineCache)
    }

    fun loadCloudProviders(): List<CloudProviderEntry> = providersCache

    fun saveCloudProviders(entries: List<CloudProviderEntry>) {
        providersCache = entries
        entries.forEach { e ->
            if (e.key.isNotEmpty()) byokCache[e.provider.lowercase()] = e.key
        }
        persistProviders()
    }

    fun selectedContext(): String = contextCache

    fun setContext(context: String) {
        contextCache = context.trim().ifEmpty { "8K" }
        persistPref(KEY_CONTEXT, contextCache)
    }

    /** On-device reply length id ("brief" | "normal" | "detailed"). */
    fun isNsfw(): Boolean = nsfwCache

    fun setNsfw(enabled: Boolean) {
        nsfwCache = enabled
        _nsfwEnabled.value = enabled
        persistPref(KEY_NSFW, if (enabled) "1" else "0")
        ioScope.launch {
            val token = runCatching { currentToken() }.getOrNull()
            if (!token.isNullOrEmpty()) {
                runCatching { KlieApi.updateProfile(nsfwEnabled = enabled, token = token) }
            }
        }
    }

    fun getStoryCharacters(threadId: String): List<KlieCharacter> {
        return _storyCharacters.value[threadId] ?: emptyList()
    }

    fun addStoryCharacter(threadId: String, char: KlieCharacter) {
        val current = _storyCharacters.value[threadId] ?: emptyList()
        if (current.none { it.id == char.id }) {
            val updated = current + char
            _storyCharacters.value = _storyCharacters.value + (threadId to updated)
            persistStoryCharacters(threadId, updated)
        }
    }

    fun removeStoryCharacter(threadId: String, charId: String) {
        val current = _storyCharacters.value[threadId] ?: emptyList()
        val updated = current.filterNot { it.id == charId }
        _storyCharacters.value = _storyCharacters.value + (threadId to updated)
        persistStoryCharacters(threadId, updated)
    }

    private fun persistStoryCharacters(threadId: String, chars: List<KlieCharacter>) {
        runCatching { json.encodeToString(chars) }.getOrNull()?.let {
            persistPref("klie.story_chars." + threadId, it)
        }
    }

    fun loadStoryCharacters(threadId: String) {
        val uid = _currentUserId.value.ifEmpty { null } ?: return
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            runCatching {
                readPref(uid, "klie.story_chars." + threadId)?.let {
                    json.decodeFromString<List<KlieCharacter>>(it)
                }
            }.getOrNull()?.let { loaded ->
                _storyCharacters.value = _storyCharacters.value + (threadId to loaded)
            }
        }
    }

    fun chatLength(): String = chatLengthCache

    fun setChatLengthSync(length: String) {
        chatLengthCache = length.trim().lowercase().let {
            if (it == "brief" || it == "detailed") it else "normal"
        }
        persistPref(KEY_CHAT_LENGTH, chatLengthCache)
    }

    /**
     * System-prompt directive matching the length setting. Kept short and
     * blunt: small on-device models obey single-sentence caps far better
     * than paragraphs of guidance.
     */
    fun lengthDirective(): String = when (chatLengthCache) {
        "brief" -> "Length: Reply in 1-2 short, complete sentences (under 40 words). Respond directly to the user's message and finish your sentence."
        "detailed" -> "Length: Reply in 1-2 rich, complete paragraphs (around 120-200 words) describing actions, tone, and dialogue. Respond directly to the user's message, DO NOT fast-forward time or decide the user's reactions, and always finish your last sentence."
        else -> "Length: Reply in 3-4 balanced, complete sentences (around 60-90 words) blending action and spoken dialogue. Respond directly to the user's message and finish your last sentence."
    }

    /** Output cap matching the length setting (keeps single-turn responses tight). */
    fun lengthMaxTokens(): Int = when (chatLengthCache) {
        "brief" -> 100
        "detailed" -> 380
        else -> 165
    }

    fun hasModelDownloaded(): Boolean = modelDownloadedCache

    fun setModelDownloaded(downloaded: Boolean) {
        modelDownloadedCache = downloaded
        persistPref(KEY_MODEL_DL, if (downloaded) "1" else "0")
        // Device-global copy (Swift parity: UserDefaults "klie.hasModelDownloaded"
        // is not per-user and survives logout) so onboarding can skip the
        // API-key step before any login.
        val v = if (downloaded) "1" else "0"
        ioScope.launch { runCatching { store?.putPref(KEY_MODEL_DL, v) } }
    }

    /** Next login greeting index (0..2), rotating once per call, persisted. */
    suspend fun nextLoginGreeting(): Int {
        val s = store ?: return 0
        val cur = runCatching { s.getPref(KEY_LOGIN_GREETING)?.toIntOrNull() ?: 0 }.getOrNull() ?: 0
        runCatching { s.putPref(KEY_LOGIN_GREETING, ((cur + 1) % 3).toString()) }
        return cur % 3
    }

    /** Refreshes the device-global model flag. Safe to call before any login. */
    suspend fun refreshDeviceModelFlag(): Boolean {
        val s = store ?: return modelDownloadedCache
        runCatching { s.getPref(KEY_MODEL_DL) }.getOrNull()?.let {
            modelDownloadedCache = it == "1"
        }
        return modelDownloadedCache
    }

    // Internals.

    private fun entrySecretKey(entryId: String): String = "byok.entry.$entryId"

    private fun persistProviders() {
        val entries = providersCache
        entries.forEach { e ->
            if (e.key.isNotEmpty()) byokCache[e.provider.lowercase()] = e.key
        }
        val uid = _currentUserId.value
        ioScope.launch {
            val s = store ?: return@launch
            runCatching { json.encodeToString(entries.map { it.copy(key = "") }) }.getOrNull()?.let { meta ->
                if (uid.isNotEmpty()) s.putUserPref(uid, KEY_PROVIDERS, meta)
                else s.putPref(KEY_PROVIDERS, meta)
            }
            if (uid.isNotEmpty()) {
                entries.forEach { e ->
                    if (e.key.isNotEmpty()) s.putSecret(uid, entrySecretKey(e.id), e.key)
                }
            }
        }
    }

    private fun persistPref(key: String, value: String?) {
        val uid = _currentUserId.value
        ioScope.launch {
            val s = store ?: return@launch
            if (uid.isNotEmpty()) s.putUserPref(uid, key, value)
            else s.putPref(key, value)
        }
    }

    private suspend fun readPref(uid: String, key: String): String? {
        val s = store ?: return null
        return s.getUserPref(uid, key) ?: s.getPref(key)
    }

    private fun persistSnapshot() {
        val uid = _currentUserId.value
        if (uid.isEmpty()) return
        val snapshot = SessionUser(
            id = uid,
            displayName = _currentUserName.value,
            plan = _currentPlan.value,
            subscriptionStatus = _subscriptionStatus.value,
            points = _points.value,
            promoCode = _promoCode.value,
            capabilities = _capabilities.value,
            avatarUrl = _avatarUrl.value,
            bannerUrl = _bannerUrl.value
        )
        ioScope.launch {
            runCatching { json.encodeToString(snapshot) }.getOrNull()?.let {
                store?.putUserPref(uid, KEY_USER, it)
            }
        }
    }

    private fun applyUser(u: SessionUser) {
        if (u.id.isNotEmpty()) _currentUserId.value = u.id
        if (u.displayName.isNotEmpty()) _currentUserName.value = u.displayName
        if (u.plan.isNotEmpty()) _currentPlan.value = u.plan
        _subscriptionStatus.value = u.subscriptionStatus.ifEmpty { "none" }
        _points.value = u.points
        if (!u.avatarUrl.isNullOrEmpty() || _avatarUrl.value == null || !_avatarUrl.value!!.startsWith("data:image/")) {
            _avatarUrl.value = u.avatarUrl
        }
        if (!u.bannerUrl.isNullOrEmpty() || _bannerUrl.value == null || !_bannerUrl.value!!.startsWith("data:image/")) {
            _bannerUrl.value = u.bannerUrl
        }
        _capabilities.value = u.capabilities
        if (u.promoCode.isNotEmpty()) _promoCode.value = u.promoCode
    }

    private fun extractToken(res: JsonObject): String? {
        res["sessionToken"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() }?.let { return it }
        res["token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() }?.let { return it }
        runCatching { res["siteuser"]?.jsonObject?.get("sessionToken")?.jsonPrimitive?.contentOrNull }
            .getOrNull()?.takeIf { !it.isNullOrEmpty() }?.let { return it }
        runCatching { res["user"]?.jsonObject?.get("sessionToken")?.jsonPrimitive?.contentOrNull }
            .getOrNull()?.takeIf { !it.isNullOrEmpty() }?.let { return it }
        return null
    }

    private fun extractUser(res: JsonObject): JsonObject =
        runCatching { res["siteuser"]?.jsonObject }.getOrNull()
            ?: runCatching { res["user"]?.jsonObject }.getOrNull()
            ?: res

    private suspend fun persist(res: JsonObject, emailFallback: String): AuthResult {
        val user = extractUser(res)
        val userId = user["id"]?.jsonPrimitive?.contentOrNull ?: ""
        val email = user["email"]?.jsonPrimitive?.contentOrNull ?: emailFallback.trim()
        val token = extractToken(res) ?: throw KlieApiException(401, "No session token returned.")
        if (userId.isEmpty()) throw KlieApiException(401, "No user id returned.")
        sessionToken = token
        _currentUserId.value = userId
        store?.saveSessionToken(userId, token)
        store?.saveCurrentUserId(userId)
        val snapshot = parseSessionUser(res)
        applyUser(snapshot.copy(id = userId))
        runCatching { json.encodeToString(snapshot.copy(id = userId)) }.getOrNull()?.let {
            store?.putUserPref(userId, KEY_USER, it)
        }
        if (snapshot.plan.isNotEmpty()) store?.putPref(SecureStore.KEY_PLAN_CACHE, snapshot.plan)
        if (snapshot.capabilities.isNotEmpty()) {
            store?.putPref(SecureStore.KEY_CAPABILITIES_CACHE, snapshot.capabilities.joinToString(","))
        }
        _loggedIn.value = true
        runCatching { refreshCharacters() }
        return AuthResult(userId, email, token)
    }

    private const val KEY_USER = "klie.user"
    private const val KEY_PLAYLISTS = "klie.playlists"
    private const val KEY_PROVIDERS = "klie.providers"
    private const val KEY_CHIPS = "klie.chips"
    private const val KEY_PERSONA = "klie.persona"
    private const val KEY_PERSONAS_LIST = "klie.personasList"
    private const val KEY_ACTIVE_PERSONA_ID = "klie.activePersonaId"
    private const val KEY_AI_ENGINE = "klie.aiEngine"
    private const val KEY_CONTEXT = "klie.contextTokens"
    private const val KEY_CHAT_LENGTH = "klie.chatLength"
    private const val KEY_MODEL_DL = "klie.modelDownloaded.v2"
    private const val KEY_LOGIN_GREETING = "klie.loginGreetingIdx"
    private const val KEY_SELECTED_CHARACTER = "klie.selectedCharacter"
    private const val KEY_CATALOG = "klie.catalogCache"
    private const val CHARACTERS_REFRESH_DEBOUNCE_MS = 15_000L
    private const val KEY_BACKUP = "klie.backup"
    private const val KEY_THREADS = "klie.threads"
    private const val KEY_BANNER_URL = "klie.bannerUrl"
    private const val KEY_THREAD_PREFIX = "klie.thread."
    private const val KEY_DOWNLOADS = "klie.downloads"
    private const val KEY_BYOK_ONBOARDING_GLOBAL = "klie.byok.onboarding"
    private const val KEY_THEME_MODE = "klie.themeMode"
    private const val KEY_DARK_MODE_LEGACY = "klie.darkMode"
    private const val KEY_NSFW = "klie.chatNsfw"
}
