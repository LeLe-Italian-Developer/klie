package com.revtechcompany.klie.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.revtechcompany.klie.data.KlieApi
import com.revtechcompany.klie.data.KlieCharacter
import com.revtechcompany.klie.data.SecureStore
import com.revtechcompany.klie.data.SessionManager
import com.revtechcompany.klie.ui.theme.KlieColors
import kotlinx.coroutines.launch

// MARK: Search Field Component
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "Search characters…",
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = {
            Text(
                placeholder,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                fontSize = 14.sp
            )
        },
        leadingIcon = {
            Icon(
                imageVector = LucideIcons.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                modifier = Modifier.size(18.dp)
            )
        },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = LucideIcons.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = MaterialTheme.colorScheme.onBackground,
            unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
    )
}

// Home: character catalog. Tap a card to open the chat with that character.
@Composable
fun HomeScreen(onOpenChat: (KlieCharacter) -> Unit) {
    val characters by SessionManager.characters.collectAsState()
    val charactersLoaded by SessionManager.charactersLoaded.collectAsState()
    val nsfwEnabled by SessionManager.nsfwEnabled.collectAsState()
    val focusManager = LocalFocusManager.current
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var detailChar by remember { mutableStateOf<KlieCharacter?>(null) }
    LaunchedEffect(Unit) {
        runCatching { SessionManager.refreshCharacters(force = true) }
    }
    LaunchedEffect(nsfwEnabled) {
        runCatching { SessionManager.refreshCharacters(force = true) }
    }
    val gridState = rememberLazyGridState()
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.isScrollInProgress }
            .collect { isScrolling ->
                if (isScrolling) {
                    focusManager.clearFocus()
                    GlassTabScrollState.onScrollActive()
                }
            }
    }

    val categories = listOf(
        "All",
        "Male", "Female", "Other",
        "Friendly", "Mysterious", "Seductive", "Shy", "Aggressive", "Funny",
        "Smart", "Rebellious", "Loyal", "Tsundere", "Kuudere", "Yandere", "Teasing", "Sarcastic"
    )

    val filtered = remember(characters, query, selectedCategory, nsfwEnabled) {
        characters.filter { char ->
            if (char.isPrivate) return@filter false
            if (!nsfwEnabled && !char.isSFW) return@filter false
            val matchesQuery = if (query.isBlank()) true else {
                char.name.contains(query, ignoreCase = true) ||
                    char.shortDescription.contains(query, ignoreCase = true) ||
                    char.personality.contains(query, ignoreCase = true)
            }
            val matchesCategory = when (selectedCategory) {
                "All" -> true
                "Male" -> char.sex.equals("Male", ignoreCase = true) || char.personality.contains("Male", ignoreCase = true)
                "Female" -> char.sex.equals("Female", ignoreCase = true) || char.personality.contains("Female", ignoreCase = true)
                "Other" -> !char.sex.equals("Male", ignoreCase = true) && !char.sex.equals("Female", ignoreCase = true)
                else -> {
                    char.personality.contains(selectedCategory, ignoreCase = true) ||
                        char.tags.any { it.contains(selectedCategory, ignoreCase = true) } ||
                        char.description.contains(selectedCategory, ignoreCase = true) ||
                        char.shortDescription.contains(selectedCategory, ignoreCase = true)
                }
            }
            matchesQuery && matchesCategory
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                focusManager.clearFocus()
            }
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(8.dp))
            SearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search characters…"
            )
            Spacer(Modifier.height(10.dp))
        }

        // Horizontally scrollable filter pills edge-to-edge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            categories.forEach { cat ->
                val isSelected = selectedCategory == cat
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
                        .border(
                            width = 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            shape = CircleShape
                        )
                        .clickable {
                            focusManager.clearFocus()
                            selectedCategory = cat
                        }
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = cat,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Box(modifier = Modifier.weight(1f).padding(horizontal = 16.dp)) {
            val isFirstLoad = !charactersLoaded || (characters.isEmpty() && query.isBlank() && selectedCategory == "All")
            if (isFirstLoad) {
                // Loading skeleton while catalog is being fetched or empty initial state
                CharacterSkeletonGrid()
            } else if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (query.isBlank()) "No characters yet" else "No characters found",
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), fontSize = 13.sp
                    )
                }
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filtered, key = { it.id }) { char ->
                        CharacterCard(char = char, onClick = { onOpenChat(char) })
                    }
                }
            }
        }
    }
}

// Shimmer placeholders shown while the catalog is still loading.
@Composable
private fun CharacterSkeletonGrid() {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(6) { CharacterSkeletonCard() }
    }
}

@Composable
private fun CharacterSkeletonCard() {
    val transition = rememberInfiniteTransition(label = "charactersSkeleton")
    val shimmerAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "charactersSkeletonPulse"
    )

    val shimmerLinear by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "charactersSkeletonShimmer"
    )

    val surfaceBase = MaterialTheme.colorScheme.surfaceVariant
    val surfaceHighlight = MaterialTheme.colorScheme.surface
    val shimmerBrush = Brush.linearGradient(
        colors = listOf(
            surfaceBase.copy(alpha = 0.5f),
            surfaceHighlight.copy(alpha = 0.85f),
            surfaceBase.copy(alpha = 0.5f)
        ),
        start = Offset(shimmerLinear * 800f - 400f, 0f),
        end = Offset(shimmerLinear * 800f, 400f)
    )

    val skeletonPlaceholderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f * (shimmerAlpha / 0.55f))

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp))
            .background(shimmerBrush)
    ) {
        // Shadow gradient overlay identical to real CharacterCard
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.45f to Color.Transparent,
                    1f to Color(0xE6000000)
                )
            )
        )

        // Internal elements matching exact CharacterCard structure
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Points row pill
            Box(
                Modifier
                    .width(42.dp)
                    .height(9.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(skeletonPlaceholderColor)
            )
            // Character name line
            Box(
                Modifier
                    .fillMaxWidth(0.68f)
                    .height(13.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(skeletonPlaceholderColor)
            )
            // @creatorName line
            Box(
                Modifier
                    .fillMaxWidth(0.40f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(skeletonPlaceholderColor)
            )
            // Description lines (2 lines)
            Box(
                Modifier
                    .fillMaxWidth(0.88f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(skeletonPlaceholderColor)
            )
            Box(
                Modifier
                    .fillMaxWidth(0.55f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(skeletonPlaceholderColor)
            )
            // Tags pill placeholders
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    Modifier
                        .width(36.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(skeletonPlaceholderColor)
                )
                Box(
                    Modifier
                        .width(44.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(skeletonPlaceholderColor)
                )
            }
        }
    }
}

@Composable
private fun CharacterCard(char: KlieCharacter, onClick: () -> Unit) {
    Box(
        modifier = Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF141416))
            .clickable(onClick = onClick)
    ) {
        val url = SecureStore.safeImageUrl(char.imageUrl)
        if (url != null) {
            AsyncImage(
                model = url, contentDescription = char.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    char.name.take(2).uppercase(), color = Color.White.copy(alpha = 0.4f),
                    fontSize = 30.sp, fontWeight = FontWeight.Bold
                )
            }
        }
        // Black shadow from the bottom so overlaid text stays readable.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.45f to Color.Transparent,
                    1f to Color(0xE6000000)
                )
            )
        )
        Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    LucideIcons.MessageSquare, contentDescription = null,
                    tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(11.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    compactPoints(char.points),
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 10.sp, fontWeight = FontWeight.Bold
                )
            }
            Text(
                char.name.htmlDecoded(), color = Color.White,
                fontSize = 13.sp, fontWeight = FontWeight.Black,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            val desc = char.shortDescription.ifEmpty { char.description }
            if (desc.isNotEmpty()) {
                Text(
                    desc.htmlDecoded(), color = Color.White.copy(alpha = 0.5f),
                    fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    lineHeight = 13.sp
                )
            }
        }
    }
}

private fun compactPoints(n: Int): String {
    if (n < 1000) return n.toString()
    if (n < 1_000_000) {
        val v = n / 100.0 / 10.0
        return (if (v == v.toInt().toDouble()) v.toInt().toString() else v.toString()) + "K"
    }
    val v = n / 100_000.0 / 10.0
    return (if (v == v.toInt().toDouble()) v.toInt().toString() else v.toString()) + "M"
}

// Character detail card (ported from the Tauri CharacterCard detail flow):
// banner, name, creator, points, full description, tags, SFW badge, Chat CTA.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CharacterDetailSheet(
    char: KlieCharacter,
    onDismiss: () -> Unit,
    onChat: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scheme = MaterialTheme.colorScheme
    val isLight = scheme.background.luminance() > 0.5f
    // Sheet follows the resolved Material theme (SYSTEM/LIGHT/DARK).
    val reportBg = if (isLight) Color(0xFFFFE3E6) else KlieColors.Red.copy(alpha = 0.18f)
    val reportInk = if (isLight) Color(0xFFD64550) else KlieColors.Red
    val neutralBg = scheme.onSurface.copy(alpha = 0.06f)
    // The image takes most of the sheet: ~55% of the screen height.
    val imageHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.55f)
        .coerceIn(320.dp, 560.dp)
    val tags = remember(char.personality) {
        char.personality.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            .map { it.replaceFirstChar { c -> c.uppercase() } }.take(5)
    }
    val scope = rememberCoroutineScope()
    val downloaded by SessionManager.downloadedCharacters.collectAsState()
    val isDownloaded = downloaded.any { it.id == char.id }
    var reporting by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    LaunchedEffect(char.id) { runCatching { SessionManager.loadDownloads() } }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surface,
        contentColor = scheme.onSurface,
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = scheme.onSurfaceVariant.copy(alpha = 0.4f))
        }
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)
        ) {
            Box(Modifier.fillMaxWidth().height(imageHeight)) {
                val url = SecureStore.safeImageUrl(char.imageUrl)
                if (url != null) {
                    AsyncImage(
                        model = url, contentDescription = char.name,
                        // Full-bleed: the image fills the whole block.
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        Modifier.fillMaxSize().background(scheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            char.name.take(2).uppercase(),
                            color = scheme.onSurfaceVariant.copy(alpha = 0.5f),
                            fontSize = 44.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }
                // Gradient only in the text zone: the top half of the image
                // stays completely clear.
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.45f to Color.Transparent,
                            0.72f to scheme.surface.copy(alpha = 0.75f),
                            1f to scheme.surface
                        )
                    )
                )
                Column(
                    modifier = Modifier.align(Alignment.BottomStart)
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        char.name.htmlDecoded(), color = scheme.onSurface,
                        fontSize = 26.sp, fontWeight = FontWeight.Black
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "@${char.creatorName.ifEmpty { "creator" }}",
                            color = scheme.onSurfaceVariant, fontSize = 12.sp
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            LucideIcons.MessageSquare, contentDescription = null,
                            tint = scheme.onSurfaceVariant, modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            compactPoints(char.points),
                            color = scheme.onSurfaceVariant,
                            fontSize = 12.sp, fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (char.isSFW) "SFW" else "18+",
                            color = if (char.isSFW) KlieColors.Green else KlieColors.Red,
                            fontSize = 11.sp, fontWeight = FontWeight.Black,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp))
                                .background(scheme.onSurface.copy(alpha = 0.08f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (tags.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tags.forEach { tag ->
                            Text(
                                tag.uppercase(), color = scheme.onSurfaceVariant,
                                fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                    .background(scheme.onSurface.copy(alpha = 0.07f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                val desc = char.description.ifEmpty { char.shortDescription }
                if (desc.isNotEmpty()) {
                    Text(
                        desc.htmlDecoded(), color = scheme.onSurfaceVariant,
                        fontSize = 13.sp, lineHeight = 19.sp
                    )
                }
                // Action buttons: icon-only, no labels.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onChat,
                        modifier = Modifier.weight(1.6f).height(54.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.onSurface,
                            contentColor = scheme.surface
                        )
                    ) {
                        Icon(
                            LucideIcons.MessageSquare,
                            contentDescription = "Chat",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Button(
                        onClick = { reporting = !reporting; notice = "" },
                        modifier = Modifier.weight(1f).height(54.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = reportBg,
                            contentColor = reportInk
                        )
                    ) {
                        Icon(
                            LucideIcons.Flag,
                            contentDescription = "Report",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Button(
                        onClick = { SessionManager.setDownloaded(char, !isDownloaded) },
                        modifier = Modifier.weight(1f).height(54.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = neutralBg,
                            contentColor = if (isDownloaded) KlieColors.Green else scheme.onSurface.copy(alpha = 0.8f)
                        )
                    ) {
                        Icon(
                            if (isDownloaded) LucideIcons.Check else LucideIcons.Download,
                            contentDescription = if (isDownloaded) "Saved" else "Download",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                if (reporting) {
                    OutlinedTextField(
                        value = reason, onValueChange = { reason = it },
                        placeholder = {
                            Text(
                                "Why are you reporting this?",
                                color = scheme.onSurfaceVariant.copy(alpha = 0.7f), fontSize = 12.sp
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = scheme.onSurface,
                            unfocusedTextColor = scheme.onSurface,
                            focusedBorderColor = scheme.outline,
                            unfocusedBorderColor = scheme.outline,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (busy || reason.trim().isEmpty()) return@Button
                            busy = true
                            scope.launch {
                                try {
                                    KlieApi.reportCharacter(char.id, char.name, reason.trim())
                                    notice = "Report sent. Thanks."
                                    reporting = false
                                    reason = ""
                                } catch (e: Exception) {
                                    notice = e.message ?: "Couldn't send report."
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = reportBg,
                            contentColor = reportInk
                        )
                    ) {
                        Text("Send report", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                if (notice.isNotEmpty()) {
                    Text(notice, color = KlieColors.Green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
