package com.revtechcompany.klie.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.revtechcompany.klie.data.KlieApi
import com.revtechcompany.klie.data.KlieCharacter
import com.revtechcompany.klie.data.SessionManager
import com.revtechcompany.klie.ui.theme.KlieColors
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

private val DefaultPersonalityChips = listOf(
    "Friendly", "Mysterious", "Seductive", "Shy", "Aggressive", "Funny",
    "Smart", "Rebellious", "Loyal", "Tsundere", "Kuudere", "Yandere", "Teasing", "Sarcastic"
)
private val SexOptions = listOf("male", "female", "gay", "lesbian", "pansexual", "futanari", "non-binary", "other")
private val RedKeywords = listOf(
    "sex", "porn", "naked", "nude", "cock", "pussy", "dick", "breast", "boobs",
    "seductive", "flirtatious", "sensual", "erotic", "horny", "slut", "cunt",
    "vagina", "penis", "hentai", "milf", "blowjob", "orgasm", "teasing"
)

private fun checkRed(text: String): Boolean {
    val lower = text.lowercase()
    return RedKeywords.any { kw -> Regex("\\b$kw\\b").containsMatchIn(lower) }
}

private class CreatorFormState {
    var name by mutableStateOf("")
    var shortDescription by mutableStateOf("")
    var description by mutableStateOf("")
    var sex by mutableStateOf("")
    var personality by mutableStateOf("")
    var hairColor by mutableStateOf("#000000")
    var eyeColor by mutableStateOf("#000000")
    var skinColor by mutableStateOf("#F5DEB3")
    var clothes by mutableStateOf("")
    var body by mutableStateOf("")
    var gadgets by mutableStateOf("")
    var greeting by mutableStateOf("")
    var imageBytes by mutableStateOf<ByteArray?>(null)
    var isWorld by mutableStateOf(false)
    var isPrivate by mutableStateOf(false)
    val places = mutableStateListOf<Pair<String, String>>()
    val subCharacters = mutableStateListOf<Pair<String, String>>()
}

private fun selectedChips(form: CreatorFormState): List<String> =
    form.personality.split(",").map { it.trim() }.filter { it.isNotEmpty() }

private fun systemPromptLength(form: CreatorFormState): Int {
    var len = 0
    len += "You are ${form.name}.".length
    if (form.description.isNotBlank()) len += "Description: ${form.description}".length + 13
    if (form.personality.isNotBlank()) len += "Personality: ${form.personality}".length + 13
    if (form.sex.isNotEmpty()) len += "Sex: ${form.sex}".length + 5
    if (form.hairColor != "#000000" && form.hairColor.isNotEmpty()) len += "Hair color: ${form.hairColor}".length + 12
    if (form.eyeColor != "#000000" && form.eyeColor.isNotEmpty()) len += "Eye color: ${form.eyeColor}".length + 11
    if (form.skinColor != "#ffffff" && form.skinColor != "#F5DEB3" && form.skinColor.isNotEmpty()) len += "Skin color: ${form.skinColor}".length + 12
    if (form.clothes.isNotBlank()) len += "Clothes: ${form.clothes}".length + 9
    if (form.body.isNotBlank()) len += "Body: ${form.body}".length + 6
    if (form.gadgets.isNotBlank()) len += "Gadgets/accessories: ${form.gadgets}".length + 22
    len += 48 // SFW directive
    len += 44
    if (form.shortDescription.isNotEmpty()) len += "---[SHORT DESCRIPTION]---\n${form.shortDescription}".length + 2
    if (form.places.isNotEmpty()) {
        len += ("---[PLACES / LOCATIONS]---\n" + form.places.joinToString("\n") { "- **${it.first}**: ${it.second}" }).length + 2
    }
    if (form.subCharacters.isNotEmpty()) {
        len += ("---[SUPPORTING CHARACTERS]---\n" + form.subCharacters.joinToString("\n") { "- ${it.first}: ${it.second}" }).length + 2
    }
    return len
}

// MARK: Main Wizard (Create 8 steps & Edit 4 steps)
@Composable
fun CreatorWizard(
    editingCharacter: KlieCharacter? = null,
    onDone: () -> Unit = {}
) {
    val form = remember { CreatorFormState() }
    val isEditing = editingCharacter != null
    var activeTab by remember { mutableStateOf("create") } // "create" | "import"
    var importUrl by remember { mutableStateOf("") }
    var isImporting by remember { mutableStateOf(false) }
    var importSuccessMsg by remember { mutableStateOf("") }
    var step by remember { mutableStateOf(1) }
    var editStep by remember { mutableStateOf(1) }
    var showAdvanced by remember { mutableStateOf(false) }
    var showCreateMenu by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf("") }
    var customChips by remember { mutableStateOf(SessionManager.loadCustomChips()) }
    var newChipText by remember { mutableStateOf("") }
    var isCreating by remember { mutableStateOf(false) }
    var newPlaceName by remember { mutableStateOf("") }
    var newPlaceDesc by remember { mutableStateOf("") }
    var newSubName by remember { mutableStateOf("") }
    var newSubSex by remember { mutableStateOf("") }
    var newSubPersonality by remember { mutableStateOf("") }
    var showSuccessAnimation by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(editingCharacter) {
        editingCharacter?.let { ch ->
            form.name = ch.name
            form.shortDescription = ch.shortDescription
            form.description = ch.description.split("---[").firstOrNull()?.trim().orEmpty()
            form.sex = ch.sex
            form.personality = ch.tags.joinToString(", ").ifEmpty { ch.personality }
            form.hairColor = ch.hairColor.ifEmpty { "#000000" }
            form.eyeColor = ch.eyeColor.ifEmpty { "#000000" }
            form.skinColor = ch.skinColor.ifEmpty { "#F5DEB3" }
            form.clothes = ch.clothes
            form.body = ch.body
            form.gadgets = ch.gadgets
            form.isWorld = ch.isWorld
            form.isPrivate = ch.isPrivate
            SessionManager.currentToken()?.let { token ->
                try {
                    val detail = KlieApi.fetchCharacterDetail(ch.id, token)
                    detail["greeting"]?.jsonPrimitive?.contentOrNull?.let { form.greeting = it }
                } catch (e: Exception) { /* keep empty */ }
            }
        }
    }

    fun toggleChip(chip: String) {
        val cur = selectedChips(form).toMutableList()
        if (cur.contains(chip)) {
            cur.remove(chip)
        } else {
            if (cur.size >= 7) {
                formError = "You can select up to 7 personality tags."
                return
            }
            cur.add(chip)
        }
        form.personality = cur.joinToString(", ")
        formError = ""
    }

    fun addCustomChip() {
        val t = newChipText.trim()
        if (t.isEmpty()) return
        if (selectedChips(form).size >= 7) {
            formError = "You can select up to 7 personality tags."
            return
        }
        if (customChips.contains(t) || DefaultPersonalityChips.contains(t)) {
            newChipText = ""
            return
        }
        customChips = customChips + t
        SessionManager.saveCustomChips(customChips)
        toggleChip(t)
        newChipText = ""
    }

    fun handleCreate() {
        if (isCreating) return
        scope.launch {
            isCreating = true
            try {
                if (form.name.isBlank()) { formError = "Name is required."; return@launch }
                if (form.sex.isEmpty()) { formError = "Sex is required."; return@launch }
                if (form.shortDescription.isBlank()) { formError = "Short description is required."; return@launch }
                if (selectedChips(form).isEmpty()) { formError = "Select at least 1 personality tag."; return@launch }
                if (form.greeting.isBlank()) form.greeting = "Hello! I'm ${form.name}. How can I help you?"
                val token = SessionManager.currentToken() ?: run { formError = "Not authenticated."; return@launch }
                if (checkRed(form.name) || checkRed(form.description) || checkRed(form.personality) || checkRed(form.shortDescription)) {
                    formError = "Contains Red Light terms — this app creates safe-for-work characters only."
                    return@launch
                }
                var imageUrl: String? = null
                form.imageBytes?.let { data ->
                    imageUrl = KlieApi.uploadAvatar(data, token)
                }
                val characterBuilding = form.subCharacters.joinToString("\n  ") { "- **${it.first}**: ${it.second}" }
                val worldBuilding = form.places.joinToString("\n") { "- **${it.first}**: ${it.second}" }
                val hasSupporting = characterBuilding.trim().ifEmpty { null }
                val hasWorld = worldBuilding.trim().ifEmpty { null }
                val groupChatDirective = hasSupporting?.let { hs ->
                    "---[GROUP CHAT SYSTEM INSTRUCTIONS]---\nThis is a simulated multi-character group chat! Always prefix every line of speech clearly with the character's name in bold.\n\nThe cast includes:\n- **${form.name.trim()}** (Main character)\n$hs"
                }
                val descParts = mutableListOf<String>()
                if (form.description.isNotBlank()) descParts.add(form.description.trim())
                if (form.shortDescription.isNotBlank()) descParts.add("---[SHORT DESCRIPTION]---\n${form.shortDescription.trim()}")
                hasWorld?.let { descParts.add("---[PLACES / LOCATIONS]---\n$it") }
                hasSupporting?.let { descParts.add("---[SUPPORTING CHARACTERS]---\n$it") }
                groupChatDirective?.let { descParts.add(it) }
                val combinedDesc = descParts.joinToString("\n\n")
                val payload = buildJsonObject {
                    put("name", form.name.trim())
                    put("description", combinedDesc)
                    put("shortDescription", form.shortDescription.trim())
                    put("sex", form.sex)
                    put("isSFW", true)
                    put("isWorld", form.isWorld)
                    put("isPrivate", form.isPrivate)
                    put("personality", KlieApi.b64(form.personality))
                    put("hairColor", form.hairColor)
                    put("eyeColor", form.eyeColor)
                    put("skinColor", form.skinColor)
                    put("clothes", KlieApi.b64(form.clothes))
                    put("body", KlieApi.b64(form.body))
                    put("gadgets", KlieApi.b64(form.gadgets))
                    put("greeting", KlieApi.b64(form.greeting))
                    put("imageUrl", imageUrl ?: "")
                }
                val res = KlieApi.createCharacter(payload, token)
                val createdId = res["character"]?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
                if (!createdId.isNullOrEmpty()) {
                    SessionManager.refreshCharacters()
                    showSuccessAnimation = true
                    delay(1500)
                    showSuccessAnimation = false
                    onDone()
                } else {
                    formError = "Failed to create character."
                }
            } catch (e: Exception) {
                formError = e.message ?: "Failed to create character."
            } finally {
                isCreating = false
            }
        }
    }

    fun handleEdit() {
        val ch = editingCharacter ?: return
        if (isCreating) return
        scope.launch {
            isCreating = true
            try {
                val token = SessionManager.currentToken() ?: run { formError = "Not authenticated."; return@launch }
                if (form.name.isBlank()) { formError = "Name is required."; return@launch }
                if (checkRed(form.name) || checkRed(form.description) || checkRed(form.personality) || checkRed(form.shortDescription)) {
                    formError = "Contains Red Light terms — this app creates safe-for-work characters only."
                    return@launch
                }
                val payload = buildJsonObject {
                    put("name", form.name.trim())
                    put("description", form.description.trim())
                    put("shortDescription", form.shortDescription.trim())
                    put("sex", form.sex)
                    put("isSFW", true)
                    put("isWorld", form.isWorld)
                    put("isPrivate", form.isPrivate)
                    put("personality", KlieApi.b64(form.personality))
                    put("hairColor", form.hairColor)
                    put("eyeColor", form.eyeColor)
                    put("skinColor", form.skinColor)
                    put("clothes", KlieApi.b64(form.clothes))
                    put("body", KlieApi.b64(form.body))
                    put("gadgets", KlieApi.b64(form.gadgets))
                    put("greeting", KlieApi.b64(form.greeting))
                }
                KlieApi.updateCharacter(ch.id, payload, token)
                SessionManager.refreshCharacters()
                onDone()
            } catch (e: Exception) {
                formError = e.message ?: "Failed to save changes."
            } finally {
                isCreating = false
            }
        }
    }

    val displayTotal = if (showAdvanced) 8 else 4
    val displayStep = if (showAdvanced) step else when (step) {
        1 -> 1; 2 -> 2; 3 -> 3; else -> 4
    }
    val currentStepIndex = if (isEditing) (editStep - 1) else (displayStep - 1)
    val stepLabels = if (isEditing) {
        listOf("Identity", "Personality", "Prompt", "Review")
    } else if (showAdvanced) {
        listOf("Avatar", "Identity", "Tags", "Looks", "Gear", "Greeting", "Places", "Cast")
    } else {
        listOf("Avatar", "Identity", "Tags", "Greeting")
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp, bottom = 80.dp)
    ) {
        // Header
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (isEditing) "Edit Chatbot: ${editingCharacter?.name.orEmpty()}" else "Character Maker",
                    color = MaterialTheme.colorScheme.onBackground, fontSize = 20.sp, fontWeight = FontWeight.Bold
                )
            }
        }

        if (!isEditing) {
            Spacer(Modifier.height(10.dp))
            // Classic Tabs: Create / Import
            Row(
                Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(0.dp)
                    )
            ) {
                // We use standard line tabs style
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("create" to "Create", "import" to "Import").forEach { (tabId, tabTitle) ->
                    val isSelected = activeTab == tabId
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clickable { activeTab = tabId }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tabTitle,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.onBackground
                                    else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f)
                        )
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        if (activeTab == "import" && !isEditing) {
            ImportWizardContent(
                importUrl = importUrl,
                onUrlChange = { importUrl = it },
                isImporting = isImporting,
                form = form,
                successMsg = importSuccessMsg,
                onImportClick = {
                    val urlMatch = Regex("https?://[^\\s]+").find(importUrl)?.value ?: importUrl.trim()
                    if (urlMatch.isBlank()) return@ImportWizardContent
                    isImporting = true
                    formError = ""
                    importSuccessMsg = ""
                    scope.launch {
                        try {
                            val ogData = fetchOpenGraphData(urlMatch)
                            var cleanName = ogData.name
                            cleanName = cleanName.replace(Regex("^(CHAI WEB\\s*\\|\\s*)?Chat with\\s+", RegexOption.IGNORE_CASE), "").trim()
                            cleanName = cleanName.replace(Regex("\\s+on Emochi\\s*\\|.*$", RegexOption.IGNORE_CASE), "").trim()
                            cleanName = cleanName.replace(Regex("\\s*\\|.*$", RegexOption.IGNORE_CASE), "").trim()
                            cleanName = cleanName.replace(Regex("\\s+on Emochi\\s*$", RegexOption.IGNORE_CASE), "").trim()

                            if (cleanName.isNotBlank()) {
                                form.name = cleanName
                            }
                            if (ogData.description.isNotBlank()) {
                                form.shortDescription = ogData.description.take(160)
                                form.description = ogData.description
                            }
                            if (ogData.imageBytes != null) {
                                form.imageBytes = ogData.imageBytes
                            }
                            importSuccessMsg = "Imported successfully! You can review or edit details in Create tab."
                        } catch (e: Exception) {
                            formError = e.message ?: "Failed to import character."
                        } finally {
                            isImporting = false
                        }
                    }
                },
                onSwitchToCreate = {
                    activeTab = "create"
                }
            )
        } else {
            // React-drops style StepProgress indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                stepLabels.forEachIndexed { index, label ->
                    val isCompletedOrCurrent = index <= currentStepIndex
                    val isCurrent = index == currentStepIndex
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                if (isEditing) {
                                    if (index + 1 <= editStep) editStep = index + 1
                                } else {
                                    if (!showAdvanced) {
                                        val mapped = when (index) {
                                            0 -> 1; 1 -> 2; 2 -> 3; else -> 6
                                        }
                                        if (mapped <= step) step = mapped
                                    } else {
                                        if (index + 1 <= step) step = index + 1
                                    }
                                }
                            }
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isCompletedOrCurrent) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                                )
                        )
                        Text(
                            text = "${index + 1}. $label",
                            fontSize = 10.sp,
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isCurrent) MaterialTheme.colorScheme.onBackground
                                    else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f),
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                item {
                    if (isEditing) {
                        when (editStep) {
                            1 -> EditStep1(form)
                            2 -> EditStep2(form, customChips, ::toggleChip, { customChips = customChips.filterNot { c -> c == it }; SessionManager.saveCustomChips(customChips) }, newChipText, { newChipText = it }, ::addCustomChip)
                            3 -> EditStep3(form)
                            else -> EditStep4(form)
                        }
                    } else {
                        when (step) {
                            1 -> StepAvatar(form)
                            2 -> StepIdentity(form)
                            3 -> StepPersonality(form, customChips, ::toggleChip, { customChips = customChips.filterNot { c -> c == it }; SessionManager.saveCustomChips(customChips) }, newChipText, { newChipText = it }, ::addCustomChip)
                            4 -> StepAppearance(form)
                            5 -> StepClothes(form)
                            6 -> StepGreeting(form)
                            7 -> StepPlaces(form, newPlaceName, { newPlaceName = it }, newPlaceDesc, { newPlaceDesc = it }, { formError = it })
                            else -> StepCast(form, newSubName, { newSubName = it }, newSubSex, { newSubSex = it }, newSubPersonality, { newSubPersonality = it }, { formError = it })
                        }
                    }
                    if (formError.isNotEmpty()) {
                        Text(formError, color = MaterialTheme.colorScheme.error, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(vertical = 6.dp))
                    }
                }
            }

            // Footer
            Spacer(Modifier.height(12.dp))
            if (isEditing) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (editStep > 1) {
                        WizardCircleButton(
                            icon = LucideIcons.ArrowLeft,
                            contentDescription = "Back",
                            isPrimary = false
                        ) { editStep -= 1 }
                    } else {
                        WizardGhostButton("Cancel", onClick = onDone)
                    }
                    Spacer(Modifier.weight(1f))
                    if (editStep < 4) {
                        WizardCircleButton(
                            icon = LucideIcons.ArrowRight,
                            contentDescription = "Continue",
                            isPrimary = true
                        ) {
                            if (editStep == 1 && form.name.isBlank()) { formError = "Name is required."; return@WizardCircleButton }
                            if (editStep == 2 && selectedChips(form).size > 7) { formError = "Max 7 tags."; return@WizardCircleButton }
                            if (editStep == 3 && systemPromptLength(form) > 5000) { formError = "System prompt exceeds 5000."; return@WizardCircleButton }
                            formError = ""
                            editStep += 1
                        }
                    } else {
                        WizardPrimaryButton(if (isCreating) "Saving..." else "Save Changes", onClick = ::handleEdit)
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (step > 1) {
                        WizardCircleButton(
                            icon = LucideIcons.ArrowLeft,
                            contentDescription = "Back",
                            isPrimary = false
                        ) {
                            step = if (!showAdvanced && step == 6) 3 else step - 1
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    when {
                        step == 3 -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            WizardGhostButton("Advanced ›") {
                                if (form.shortDescription.isBlank()) { formError = "Short description is required."; return@WizardGhostButton }
                                if (selectedChips(form).isEmpty()) { formError = "Select at least 1 personality tag."; return@WizardGhostButton }
                                formError = ""
                                showAdvanced = true
                                step = 4
                            }
                            WizardCircleButton(
                                icon = LucideIcons.ArrowRight,
                                contentDescription = "Continue",
                                isPrimary = true
                            ) {
                                if (form.shortDescription.isBlank()) { formError = "Short description is required."; return@WizardCircleButton }
                                if (selectedChips(form).isEmpty()) { formError = "Select at least 1 personality tag."; return@WizardCircleButton }
                                formError = ""
                                showAdvanced = false
                                step = 6
                            }
                        }
                        step < 8 && !(step == 6 && !showAdvanced) -> WizardCircleButton(
                            icon = LucideIcons.ArrowRight,
                            contentDescription = "Continue",
                            isPrimary = true
                        ) {
                            if (step == 2) {
                                if (form.name.isBlank()) { formError = "Name is required to continue."; return@WizardCircleButton }
                                if (form.name.length > 32) { formError = "Name max 32."; return@WizardCircleButton }
                                if (form.sex.isEmpty()) { formError = "Sex / Gender is required."; return@WizardCircleButton }
                            }
                            if (step == 5 && systemPromptLength(form) > 5000) { formError = "System prompt exceeds 5000."; return@WizardCircleButton }
                            if (step == 6 && form.greeting.isBlank()) { formError = "Greeting message is required."; return@WizardCircleButton }
                            formError = ""
                            step += 1
                        }
                        else -> {
                            Box {
                                WizardPrimaryButton(if (showCreateMenu) "Create ▲" else "Create ▼") {
                                    showCreateMenu = !showCreateMenu
                                }
                                DropdownMenu(expanded = showCreateMenu, onDismissRequest = { showCreateMenu = false }) {
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text("Public", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                Text("Visible to everyone", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), fontSize = 11.sp)
                                            }
                                        },
                                        onClick = { showCreateMenu = false; form.isPrivate = false; handleCreate() }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text("Private", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                Text("Local device only", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), fontSize = 11.sp)
                                            }
                                        },
                                        onClick = { showCreateMenu = false; form.isPrivate = true; handleCreate() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSuccessAnimation) {
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
        ) {
            Box(
                modifier = Modifier
                    .size(200.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center
            ) {
                SuccessMarkAnimation(label = "Success")
            }
        }
    }
}

// MARK: Steps
@Composable
private fun StepAvatar(form: CreatorFormState) {
    val context = LocalContext.current
    var uploadError by remember { mutableStateOf("") }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            uploadError = ""
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.size > 10 * 1024 * 1024) {
                    uploadError = "Image file too large (max 10 MB)."
                    return@use
                }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: run {
                    uploadError = "Unable to decode image."
                    return@use
                }

                // If non-square: auto-crop centered to square
                val minDim = minOf(bmp.width, bmp.height)
                val cropX = (bmp.width - minDim) / 2
                val cropY = (bmp.height - minDim) / 2
                val squareBmp = if (bmp.width == bmp.height) bmp else {
                    android.graphics.Bitmap.createBitmap(bmp, cropX, cropY, minDim, minDim)
                }

                // Scale to max 400x400
                val ratio = minOf(400f / squareBmp.width, 400f / squareBmp.height, 1f)
                val scaled = android.graphics.Bitmap.createScaledBitmap(
                    squareBmp, (squareBmp.width * ratio).toInt(), (squareBmp.height * ratio).toInt(), true
                )
                val out = ByteArrayOutputStream()
                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                form.imageBytes = out.toByteArray()
            }
        } catch (e: Exception) {
            uploadError = e.message ?: "Failed to load image."
        }
    }

    WizardStepTitle("Choose Avatar", "Upload an image of your character to use as their profile picture.")

    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        val bytes = form.imageBytes

        if (bytes == null) {
            // Dashed FileDrop Uploader Box (shown ONLY when no image selected)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    .border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clickable { launcher.launch("image/*") }
                    .padding(vertical = 24.dp, horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = LucideIcons.Upload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "Upload or drag file here",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Tap to choose image (PNG, JPG, max 10 MB)",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                }
            }
        } else {
            // ONLY the image is shown, with an 'X' button in the top right to remove it
            val bmp = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
            Box(
                modifier = Modifier
                    .padding(top = 10.dp)
            ) {
                if (bmp != null) {
                    androidx.compose.foundation.Image(
                        bitmap = bmp,
                        contentDescription = "Avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(160.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp))
                    )
                }
                IconButton(
                    onClick = { form.imageBytes = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                ) {
                    Icon(
                        imageVector = LucideIcons.Close,
                        contentDescription = "Remove avatar",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        if (uploadError.isNotBlank()) {
            Text(
                uploadError,
                color = MaterialTheme.colorScheme.error,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun StepIdentity(form: CreatorFormState) {
    WizardStepTitle("Basic Identity", "Set up the general details of your character.")
    WizardCounterLabel("Name *", "${form.name.length}/32")
    WizardField(
        value = form.name, onChange = { if (it.length <= 32) form.name = it },
        placeholder = "Character name"
    )
    Spacer(Modifier.height(14.dp))
    Text("Sex / Gender Orientation *", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f), fontSize = 10.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(6.dp))
    CustomSelect(
        selectedValue = form.sex,
        options = SexOptions,
        placeholder = "Select gender...",
        onSelect = { form.sex = it }
    )
    Spacer(Modifier.height(8.dp))
    WizardToggle("World RPG mode", "Chatbot acts as narrator/world. Characters speak inside it, chatbot never speaks as itself.", form.isWorld) { form.isWorld = it }
}

@Composable
private fun StepPersonality(
    form: CreatorFormState,
    customChips: List<String>,
    onToggle: (String) -> Unit,
    onDeleteCustom: (String) -> Unit,
    newChipText: String,
    onNewChip: (String) -> Unit,
    onAddChip: () -> Unit
) {
    WizardStepTitle("Personality & Profile", "Select tags and customize the unique behavior of your character.")
    WizardCounterLabel("Short Description / Catchphrase *", "${form.shortDescription.length}/100")
    WizardArea(value = form.shortDescription, onChange = { if (it.length <= 100) form.shortDescription = it }, placeholder = "Brief overview or bio snippet...", minLines = 2)
    Spacer(Modifier.height(12.dp))
    WizardCounterLabel("Long Description / Background Context", "${form.description.length}/1000")
    WizardArea(value = form.description, onChange = { if (it.length <= 1000) form.description = it }, placeholder = "Detailed background story and context...", minLines = 3)
    Spacer(Modifier.height(12.dp))
    WizardCounterLabel("Personality Tags * (at least 1)", "${selectedChips(form).size}/7")
    ChipsGrid(chips = DefaultPersonalityChips, customChips = customChips, selected = selectedChips(form), onToggle = onToggle, onDeleteCustom = onDeleteCustom)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WizardField(value = newChipText, onChange = onNewChip, placeholder = "Create custom personality...", modifier = Modifier.weight(1f))
        TextButton(onClick = onAddChip) {
            Text("Add", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StepAppearance(form: CreatorFormState) {
    WizardStepTitle("Appearance Details", "Define the specific looks of your character. Optional — you can skip this step.")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        WizardColorField("Hair Color", form.hairColor, Modifier.weight(1f)) { form.hairColor = it }
        WizardColorField("Eye Color", form.eyeColor, Modifier.weight(1f)) { form.eyeColor = it }
        WizardColorField("Skin Color", form.skinColor, Modifier.weight(1f)) { form.skinColor = it }
    }
}

@Composable
private fun StepClothes(form: CreatorFormState) {
    WizardStepTitle("Clothes & Attributes", "Describe their clothing, body type, and gadgets.")
    Text("Clothes / Attire", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f), fontSize = 10.sp, fontWeight = FontWeight.Medium)
    WizardArea(value = form.clothes, onChange = { form.clothes = it }, placeholder = "Attire description", minLines = 2)
    Spacer(Modifier.height(10.dp))
    Text("Body Build / Appearance", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f), fontSize = 10.sp, fontWeight = FontWeight.Medium)
    WizardArea(value = form.body, onChange = { form.body = it }, placeholder = "Physical build", minLines = 2)
    Spacer(Modifier.height(10.dp))
    Text("Gadgets & Accessories", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f), fontSize = 10.sp, fontWeight = FontWeight.Medium)
    WizardField(value = form.gadgets, onChange = { form.gadgets = it }, placeholder = "Accessories or special gadgets")
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Estimated System Prompt Space Used:", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f), fontSize = 10.sp)
        Spacer(Modifier.weight(1f))
        val len = systemPromptLength(form)
        Text("$len / 5000", color = if (len > 4500) KlieColors.RedStrong else MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StepGreeting(form: CreatorFormState) {
    WizardStepTitle("Greeting Message", "Define the very first message sent by the chatbot when starting a new chat.")
    WizardCounterLabel("Greeting / First Message *", "${form.greeting.length}/500")
    WizardArea(value = form.greeting, onChange = { if (it.length <= 500) form.greeting = it }, placeholder = "Hello! I'm your chatbot...", minLines = 3)
}

@Composable
private fun StepPlaces(
    form: CreatorFormState,
    newName: String, onName: (String) -> Unit,
    newDesc: String, onDesc: (String) -> Unit,
    onError: (String) -> Unit
) {
    WizardStepTitle("Locations", "Create places/locations where this chatbot lives, so the AI remembers and interacts with them.")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        WizardField(value = newName, onChange = onName, placeholder = "Place name", modifier = Modifier.weight(1f))
        WizardField(value = newDesc, onChange = onDesc, placeholder = "Description", modifier = Modifier.weight(1f))
        TextButton(onClick = {
            if (newName.isBlank()) { onError("Name is required for the place."); return@TextButton }
            if (newDesc.isBlank()) { onError("Description is required."); return@TextButton }
            form.places.add(newName.trim() to newDesc.trim())
            onName(""); onDesc(""); onError("")
        }) { Text("Add", color = KlieColors.Purple, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
    }
    form.places.forEachIndexed { idx, p ->
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(p.first, color = MaterialTheme.colorScheme.onBackground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(p.second, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f), fontSize = 11.sp, maxLines = 2)
            }
            IconButton(onClick = { form.places.removeAt(idx) }) {
                Icon(LucideIcons.Trash, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun StepCast(
    form: CreatorFormState,
    newName: String, onName: (String) -> Unit,
    newSex: String, onSex: (String) -> Unit,
    newPersonality: String, onPersonality: (String) -> Unit,
    onError: (String) -> Unit
) {
    WizardStepTitle("Supporting Cast", "Add other characters that can speak in group chats.")
    WizardField(value = newName, onChange = onName, placeholder = "Name")
    Spacer(Modifier.height(8.dp))
    WizardField(value = newSex, onChange = onSex, placeholder = "Sex/Gender")
    Spacer(Modifier.height(8.dp))
    WizardArea(value = newPersonality, onChange = onPersonality, placeholder = "Personality / description", minLines = 2)
    Spacer(Modifier.height(8.dp))
    Button(
        onClick = {
            if (newName.isBlank()) { onError("Name is required."); return@Button }
            if (newPersonality.isBlank()) { onError("Personality is required."); return@Button }
            val attrs = listOf(
                newSex.ifEmpty { "" }.let { if (it.isEmpty()) "" else "- **Sex/Gender**: $it" },
                if (newPersonality.isEmpty()) "" else "- **Personality**: $newPersonality"
            ).filter { it.isNotEmpty() }.joinToString("\n  ")
            form.subCharacters.add(newName.trim() to attrs)
            onName(""); onSex(""); onPersonality(""); onError("")
        },
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = KlieColors.PurpleDeep, contentColor = Color.Black)
    ) {
        Text("Add Supporting Character", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
    form.subCharacters.forEachIndexed { idx, sc ->
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(sc.first, color = MaterialTheme.colorScheme.onBackground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(sc.second, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f), fontSize = 11.sp, maxLines = 2)
            }
            IconButton(onClick = { form.subCharacters.removeAt(idx) }) {
                Icon(LucideIcons.Close, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f))
            }
        }
    }
}

// MARK: Edit steps (mirror create 2,3,5,6)
@Composable
private fun EditStep1(form: CreatorFormState) {
    WizardStepTitle("Basic Identity", "Update the identity, orientation, and safety settings.")
    WizardCounterLabel("Name *", "${form.name.length}/32")
    WizardField(value = form.name, onChange = { form.name = it }, placeholder = "Character name")
    Spacer(Modifier.height(12.dp))
    Text("Sex / Gender Orientation", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f), fontSize = 10.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(6.dp))
    CustomSelect(
        selectedValue = form.sex,
        options = SexOptions,
        placeholder = "Select gender...",
        onSelect = { form.sex = it }
    )
    WizardToggle("World RPG mode", "Chatbot acts as narrator/world.", form.isWorld) { form.isWorld = it }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Private Character", color = MaterialTheme.colorScheme.onBackground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("Save to local device only.", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f), fontSize = 10.sp, maxLines = 2)
        }
        Switch(
            checked = form.isPrivate,
            onCheckedChange = { form.isPrivate = it },
            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF34C759))
        )
    }
}

@Composable
private fun EditStep2(
    form: CreatorFormState,
    customChips: List<String>,
    onToggle: (String) -> Unit,
    onDeleteCustom: (String) -> Unit,
    newChipText: String,
    onNewChip: (String) -> Unit,
    onAddChip: () -> Unit
) {
    WizardStepTitle("Personality & Profile", "Update bio, background context, and personality tags.")
    WizardCounterLabel("Short Description / Catchphrase", "${form.shortDescription.length}/100")
    WizardArea(value = form.shortDescription, onChange = { form.shortDescription = it }, placeholder = "Brief overview...", minLines = 2)
    Spacer(Modifier.height(12.dp))
    WizardCounterLabel("Long Description / Background Context", "${form.description.length}/1000")
    WizardArea(value = form.description, onChange = { form.description = it }, placeholder = "Detailed background...", minLines = 3)
    Spacer(Modifier.height(12.dp))
    WizardCounterLabel("Personality Tags (Click to toggle)", "${selectedChips(form).size}/7")
    ChipsGrid(chips = DefaultPersonalityChips, customChips = customChips, selected = selectedChips(form), onToggle = onToggle, onDeleteCustom = onDeleteCustom)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WizardField(value = newChipText, onChange = onNewChip, placeholder = "Create custom personality...", modifier = Modifier.weight(1f))
        TextButton(onClick = onAddChip) {
            Text("Add", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun EditStep3(form: CreatorFormState) {
    WizardStepTitle("Clothes & Attributes", "Describe their clothing, body type, and gadgets.")
    Text("Clothes / Attire", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f), fontSize = 10.sp, fontWeight = FontWeight.Medium)
    WizardArea(value = form.clothes, onChange = { form.clothes = it }, placeholder = "Attire description", minLines = 2)
    Spacer(Modifier.height(10.dp))
    Text("Body Build / Appearance", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f), fontSize = 10.sp, fontWeight = FontWeight.Medium)
    WizardArea(value = form.body, onChange = { form.body = it }, placeholder = "Physical build", minLines = 2)
    Spacer(Modifier.height(10.dp))
    Text("Gadgets & Accessories", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f), fontSize = 10.sp, fontWeight = FontWeight.Medium)
    WizardField(value = form.gadgets, onChange = { form.gadgets = it }, placeholder = "Accessories")
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth()) {
        Text("Estimated System Prompt Space Used:", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f), fontSize = 10.sp)
        Spacer(Modifier.weight(1f))
        val len = systemPromptLength(form)
        Text("$len / 5000", color = if (len > 4500) KlieColors.RedStrong else MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun EditStep4(form: CreatorFormState) {
    WizardStepTitle("Greeting Message", "Define the very first message sent by the chatbot when starting a new chat.")
    WizardCounterLabel("Greeting / First Message", "${form.greeting.length}/500")
    WizardArea(value = form.greeting, onChange = { form.greeting = it }, placeholder = "Hello! I'm your chatbot...", minLines = 3)
}

// MARK: Shared widgets
@Composable
private fun WizardStepTitle(title: String, subtitle: String) {
    Text(title, color = MaterialTheme.colorScheme.onBackground, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    Text(subtitle, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f), fontSize = 12.sp)
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun WizardCounterLabel(label: String, counter: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.weight(1f))
        Text(counter, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f), fontSize = 11.sp)
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun WizardField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value, onValueChange = onChange,
        placeholder = { Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), fontSize = 12.sp) },
        singleLine = true, colors = wizardFieldColors(), modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun WizardArea(value: String, onChange: (String) -> Unit, placeholder: String, minLines: Int) {
    OutlinedTextField(
        value = value, onValueChange = onChange,
        placeholder = { Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), fontSize = 12.sp) },
        minLines = minLines, maxLines = 6, colors = wizardFieldColors(), modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun wizardFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f),
    cursorColor = MaterialTheme.colorScheme.primary
)

@Composable
private fun CustomSelect(
    selectedValue: String,
    options: List<String>,
    placeholder: String = "Select...",
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (expanded) 0.35f else 0.2f))
                .border(
                    width = 1.dp,
                    color = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(12.dp)
                )
                .clickable { expanded = !expanded }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (selectedValue.isEmpty()) placeholder else selectedValue.replaceFirstChar { it.uppercase() },
                color = if (selectedValue.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface,
                fontSize = 13.sp,
                fontWeight = if (selectedValue.isEmpty()) FontWeight.Normal else FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = if (expanded) LucideIcons.ChevronUp else LucideIcons.ChevronDown,
                contentDescription = null,
                tint = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(16.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(12.dp)
                )
        ) {
            options.forEach { opt ->
                val isSelected = opt.equals(selectedValue, ignoreCase = true)
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = opt.replaceFirstChar { it.uppercase() },
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = LucideIcons.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    },
                    onClick = {
                        onSelect(opt)
                        expanded = false
                    },
                    modifier = Modifier
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                            else Color.Transparent
                        )
                )
            }
        }
    }
}

@Composable
private fun WizardToggle(title: String, subtitle: String, isOn: Boolean, onChange: (Boolean) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = MaterialTheme.colorScheme.onBackground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f), fontSize = 11.sp, maxLines = 2)
            }
            Switch(
                checked = isOn, onCheckedChange = onChange,
                colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF34C759))
            )
        }
    }
}

@Composable
private fun WizardColorField(title: String, value: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    val presets = listOf("#000000", "#FFFFFF", "#F5DEB3", "#8B5A2B", "#FFD700", "#FF6B6B", "#4ECDC4", "#45B7D1", "#9B8CFF")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title.uppercase(), color = MaterialTheme.colorScheme.onBackground, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Box(
            Modifier.size(40.dp).clip(CircleShape)
                .background(parseHex(value))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), CircleShape)
        )
        Text(value, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f), fontSize = 10.sp)
        presets.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { preset ->
                    Box(
                        Modifier.size(24.dp).clip(CircleShape)
                            .background(parseHex(preset))
                            .border(
                                1.dp,
                                if (preset.equals(value, ignoreCase = true)) MaterialTheme.colorScheme.primary else Color.Transparent,
                                CircleShape
                            )
                            .clickable { onChange(preset) }
                    )
                }
            }
        }
    }
}

private fun parseHex(hex: String): Color {
    return try {
        val clean = hex.trim().removePrefix("#")
        val v = clean.toLong(16)
        when (clean.length) {
            6 -> Color((0xFF000000L or v).toInt())
            8 -> Color(v.toInt())
            else -> Color.Black
        }
    } catch (e: Exception) {
        Color.Black
    }
}

@Composable
private fun ChipsGrid(
    chips: List<String>,
    customChips: List<String>,
    selected: List<String>,
    onToggle: (String) -> Unit,
    onDeleteCustom: (String) -> Unit
) {
    @Composable
    fun chip(chip: String, custom: Boolean) {
        val isSel = selected.contains(chip)
        Row(
            Modifier.clip(CircleShape)
                .background(
                    if (isSel) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                )
                .clickable { onToggle(chip) }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                if (custom) "$chip ★" else chip,
                color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp, fontWeight = FontWeight.Medium
            )
            if (custom) {
                Text(
                    "✕", fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    color = if (isSel) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.clickable { onDeleteCustom(chip) }.padding(2.dp)
                )
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        chips.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { chip(it, false) }
            }
        }
        if (customChips.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                customChips.forEach { chip(it, true) }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun WizardGhostButton(title: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        shape = CircleShape
    ) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun WizardCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    isPrimary: Boolean = true,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(
                if (isPrimary) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            )
            .border(
                width = 1.dp,
                color = if (isPrimary) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                shape = CircleShape
            )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isPrimary) MaterialTheme.colorScheme.onPrimary
                   else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun WizardPrimaryButton(title: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ),
        shape = CircleShape
    ) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

// MARK: Import Wizard
private data class OpenGraphResult(
    val name: String,
    val description: String,
    val imageBytes: ByteArray?
)

private suspend fun fetchOpenGraphData(targetUrl: String): OpenGraphResult = withContext(Dispatchers.IO) {
    val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val req = Request.Builder()
        .url(targetUrl)
        .header("User-Agent", "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
        .build()

    val html = client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) throw Exception("HTTP ${resp.code} fetching link")
        resp.body?.string().orEmpty()
    }

    // Extract og:title / twitter:title / <title>
    var name = ""
    var description = ""
    var imageUrl = ""

    val metaPattern = Regex("""<meta\s+[^>]*?(?:property|name)=["']([^"']+)["'][^>]*?content=["']([^"']*)["'][^>]*>""", RegexOption.IGNORE_CASE)
    val metaMatches = metaPattern.findAll(html)
    for (m in metaMatches) {
        val prop = m.groupValues[1].lowercase()
        val content = m.groupValues[2]
        when (prop) {
            "og:title", "twitter:title" -> if (name.isEmpty()) name = content
            "og:description", "twitter:description", "description" -> if (description.isEmpty()) description = content
            "og:image", "twitter:image" -> if (imageUrl.isEmpty()) imageUrl = content
        }
    }

    // Also match inverted attribute order: content="..." property="..."
    if (name.isEmpty() || description.isEmpty() || imageUrl.isEmpty()) {
        val metaPatternAlt = Regex("""<meta\s+[^>]*?content=["']([^"']*)["'][^>]*?(?:property|name)=["']([^"']+)["'][^>]*>""", RegexOption.IGNORE_CASE)
        for (m in metaPatternAlt.findAll(html)) {
            val content = m.groupValues[1]
            val prop = m.groupValues[2].lowercase()
            when (prop) {
                "og:title", "twitter:title" -> if (name.isEmpty()) name = content
                "og:description", "twitter:description", "description" -> if (description.isEmpty()) description = content
                "og:image", "twitter:image" -> if (imageUrl.isEmpty()) imageUrl = content
            }
        }
    }

    if (name.isEmpty()) {
        val titleMatch = Regex("""<title[^>]*>(.*?)</title>""", RegexOption.IGNORE_CASE).find(html)
        name = titleMatch?.groupValues?.get(1)?.trim().orEmpty()
    }

    var imgBytes: ByteArray? = null
    if (imageUrl.isNotBlank()) {
        val fullImgUrl = try {
            val baseHttp = targetUrl.toHttpUrlOrNull()
            baseHttp?.resolve(imageUrl)?.toString() ?: imageUrl
        } catch (e: Exception) {
            imageUrl
        }

        try {
            val imgReq = Request.Builder()
                .url(fullImgUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                .build()
            client.newCall(imgReq).execute().use { imgResp ->
                if (imgResp.isSuccessful) {
                    val raw = imgResp.body?.bytes()
                    if (raw != null && raw.isNotEmpty()) {
                        val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size)
                        if (bmp != null) {
                            val ratio = minOf(400f / bmp.width, 400f / bmp.height, 1f)
                            val scaled = android.graphics.Bitmap.createScaledBitmap(
                                bmp, (bmp.width * ratio).toInt(), (bmp.height * ratio).toInt(), true
                            )
                            val out = ByteArrayOutputStream()
                            scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                            imgBytes = out.toByteArray()
                        }
                    }
                }
            }
        } catch (e: Exception) {
            // ignore image download failure
        }
    }

    OpenGraphResult(name = name, description = description, imageBytes = imgBytes)
}

@Composable
private fun ImportWizardContent(
    importUrl: String,
    onUrlChange: (String) -> Unit,
    isImporting: Boolean,
    form: CreatorFormState,
    successMsg: String,
    onImportClick: () -> Unit,
    onSwitchToCreate: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Import Chatbot",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Import a character from Chai, Emochi, Swerve, or C.AI via share link.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                )

                OutlinedTextField(
                    value = importUrl,
                    onValueChange = onUrlChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Paste share link (e.g. Chai, Emochi)...", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f),
                        cursorColor = MaterialTheme.colorScheme.primary
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                Button(
                    onClick = onImportClick,
                    enabled = !isImporting && importUrl.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(
                        text = if (isImporting) "Importing..." else "Import Character",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (successMsg.isNotEmpty()) {
                    Text(
                        text = successMsg,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        if (form.name.isNotBlank()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "IMPORT PREVIEW",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 1.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        val img = form.imageBytes
                        if (img != null) {
                            val bmp = remember(img) { BitmapFactory.decodeByteArray(img, 0, img.size) }
                            if (bmp != null) {
                                androidx.compose.foundation.Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Avatar",
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("🤖", fontSize = 24.sp)
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surface),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("🤖", fontSize = 24.sp)
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = form.name,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (form.shortDescription.isNotBlank() || form.description.isNotBlank()) {
                                Text(
                                    text = (form.shortDescription.ifBlank { form.description }),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                                    maxLines = 2
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onSwitchToCreate,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text(
                            text = "Edit Details in Creator →",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SuccessMarkAnimation(
    modifier: Modifier = Modifier,
    label: String = "Success"
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val bounceScale = remember { Animatable(0.45f) }
    val bounceAlpha = remember { Animatable(0f) }
    val checkProgress = remember { Animatable(0f) }
    val burstRadius = remember { Animatable(0f) }
    val burstAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch {
            bounceAlpha.animateTo(1f, animationSpec = tween(150, easing = LinearEasing))
        }
        launch {
            // successBounce: 0% -> 0.45, 55% (~230ms) -> 1.12, 78% (~330ms) -> 0.97, 100% (420ms) -> 1.0
            bounceScale.animateTo(1.12f, animationSpec = tween(230, easing = FastOutSlowInEasing))
            bounceScale.animateTo(0.97f, animationSpec = tween(100, easing = FastOutSlowInEasing))
            bounceScale.animateTo(1f, animationSpec = tween(90, easing = FastOutSlowInEasing))
        }
        launch {
            delay(100)
            checkProgress.animateTo(1f, animationSpec = tween(550, easing = FastOutSlowInEasing))
        }
        launch {
            burstAlpha.animateTo(0.85f, animationSpec = tween(80, easing = LinearEasing))
            burstAlpha.animateTo(0f, animationSpec = tween(320, easing = FastOutSlowInEasing))
        }
        launch {
            burstRadius.animateTo(1f, animationSpec = tween(400, easing = FastOutSlowInEasing))
        }
    }

    Box(
        modifier = modifier.size(80.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(80.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val discRadius = 28.dp.toPx()

            // 1. Ray Burst (8 rays radiating outward at 45 degree intervals)
            val bRadius = burstRadius.value
            val bAlpha = burstAlpha.value
            if (bAlpha > 0f) {
                val startDist = discRadius + (4.dp.toPx() * bRadius)
                val rayLength = 8.dp.toPx()
                val rayWidth = 2.5.dp.toPx()
                val rayColor = primaryColor.copy(alpha = bAlpha)

                for (i in 0 until 8) {
                    val angleRad = Math.toRadians((i * 45.0)).toFloat()
                    val cos = Math.cos(angleRad.toDouble()).toFloat()
                    val sin = Math.sin(angleRad.toDouble()).toFloat()
                    val p1 = Offset(center.x + startDist * cos, center.y + startDist * sin)
                    val p2 = Offset(center.x + (startDist + rayLength) * cos, center.y + (startDist + rayLength) * sin)
                    drawLine(
                        color = rayColor,
                        start = p1,
                        end = p2,
                        strokeWidth = rayWidth,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                }
            }

            // 2. Disc with bounce
            val currentDiscRadius = discRadius * bounceScale.value
            val currentDiscAlpha = bounceAlpha.value
            if (currentDiscAlpha > 0f) {
                drawCircle(
                    color = primaryColor.copy(alpha = currentDiscAlpha),
                    radius = currentDiscRadius,
                    center = center
                )
            }

            // 3. Lucide Check mark drawing animation: "m4 12 5 5 11-11"
            val prog = checkProgress.value
            if (prog > 0f) {
                // Vector viewport 24x24 mapped to inner circle (~32dp)
                val checkScale = (32.dp.toPx() / 24f) * bounceScale.value
                val originX = center.x - (12f * checkScale) + (1f * checkScale)
                val originY = center.y - (12f * checkScale) + (2f * checkScale)

                val pStart = Offset(originX + 4f * checkScale, originY + 12f * checkScale)
                val pMid = Offset(originX + 9f * checkScale, originY + 17f * checkScale)
                val pEnd = Offset(originX + 20f * checkScale, originY + 6f * checkScale)

                val leg1Len = kotlin.math.hypot((pMid.x - pStart.x).toDouble(), (pMid.y - pStart.y).toDouble()).toFloat()
                val leg2Len = kotlin.math.hypot((pEnd.x - pMid.x).toDouble(), (pEnd.y - pMid.y).toDouble()).toFloat()
                val totalLen = leg1Len + leg2Len
                val currentDist = totalLen * prog

                val strokeW = 3.dp.toPx() * bounceScale.value
                val checkColor = Color.White

                if (currentDist <= leg1Len) {
                    val ratio = currentDist / leg1Len
                    val curMid = Offset(
                        pStart.x + (pMid.x - pStart.x) * ratio,
                        pStart.y + (pMid.y - pStart.y) * ratio
                    )
                    drawLine(
                        color = checkColor,
                        start = pStart,
                        end = curMid,
                        strokeWidth = strokeW,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                } else {
                    drawLine(
                        color = checkColor,
                        start = pStart,
                        end = pMid,
                        strokeWidth = strokeW,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                    val leg2Progress = (currentDist - leg1Len) / leg2Len
                    val curEnd = Offset(
                        pMid.x + (pEnd.x - pMid.x) * leg2Progress,
                        pMid.y + (pEnd.y - pMid.y) * leg2Progress
                    )
                    drawLine(
                        color = checkColor,
                        start = pMid,
                        end = curEnd,
                        strokeWidth = strokeW,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                }
            }
        }
    }
}
