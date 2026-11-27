package com.revtechcompany.klie.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.zIndex
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.revtechcompany.klie.data.KlieCharacter
import com.revtechcompany.klie.data.SecureStore
import com.revtechcompany.klie.data.SessionManager
import com.revtechcompany.klie.data.UserPersona
import com.revtechcompany.klie.ui.theme.KlieColors
import com.revtechcompany.klie.ui.theme.ThemeMode
import java.util.UUID
import kotlinx.coroutines.launch

enum class AccountMenuSection {
    MAIN,
    UPGRADE,
    FIDELITY_CARD,
    YOUR_CHARACTERS,
    OFFLINE_CHARACTERS,
    PERSONA,
    THEME,
    DATA,
    LOG_OUT,
    DELETE_ACCOUNT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeScreen(
    onOpenChat: () -> Unit = {},
    onNavigateHome: () -> Unit = {}
) {
    val userName by SessionManager.currentUserName.collectAsState()
    val avatarUrl by SessionManager.avatarUrl.collectAsState()
    val bannerUrl by SessionManager.bannerUrl.collectAsState()
    val capabilities by SessionManager.capabilities.collectAsState()

    var currentSection by remember { mutableStateOf(AccountMenuSection.MAIN) }
    var showEditProfile by remember { mutableStateOf(false) }
    var showAppInfo by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }
    var deleteError by remember { mutableStateOf("") }
    var isDeleting by remember { mutableStateOf(false) }
    var isUploadingAvatar by remember { mutableStateOf(false) }
    var isUploadingBanner by remember { mutableStateOf(false) }
    var showAvatarOptionsSheet by remember { mutableStateOf(false) }
    var showBannerOptionsSheet by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val avatarPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                isUploadingAvatar = true
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val bmp = BitmapFactory.decodeStream(stream) ?: return@use null
                        val ratio = minOf(512f / bmp.width, 512f / bmp.height, 1f)
                        val scaled = if (ratio < 1f) {
                            Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).toInt(), (bmp.height * ratio).toInt(), true)
                        } else bmp
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
                        out.toByteArray()
                    }
                }
                if (bytes != null && bytes.isNotEmpty()) {
                    SessionManager.uploadUserAvatar(bytes)
                }
            } catch (e: Exception) {
                // Keep current avatar
            } finally {
                isUploadingAvatar = false
            }
        }
    }

    val bannerPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                isUploadingBanner = true
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val bmp = BitmapFactory.decodeStream(stream) ?: return@use null
                        val ratio = minOf(1280f / bmp.width, 720f / bmp.height, 1f)
                        val scaled = if (ratio < 1f) {
                            Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).toInt(), (bmp.height * ratio).toInt(), true)
                        } else bmp
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
                        out.toByteArray()
                    }
                }
                if (bytes != null && bytes.isNotEmpty()) {
                    SessionManager.uploadUserBanner(bytes)
                }
            } catch (e: Exception) {
                // Keep current banner
            } finally {
                isUploadingBanner = false
            }
        }
    }

    LaunchedEffect(Unit) {
        SessionManager.pickAvatar()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header with User Banner Background + Upward Gradient for readability
            val banner = bannerUrl?.takeIf { it.isNotBlank() }?.let { SecureStore.safeImageUrl(it) }
            val bgColor = MaterialTheme.colorScheme.background
            val surfaceVariantColor = MaterialTheme.colorScheme.surfaceVariant

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (banner != null) 175.dp else 152.dp)
            ) {
                // Banner Image
                if (banner != null) {
                    AsyncImage(
                        model = banner,
                        contentDescription = "User Banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Smooth gradient from top to bottom: seamlessly blends into background
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to bgColor.copy(alpha = 0.05f),
                                    0.30f to bgColor.copy(alpha = 0.30f),
                                    0.65f to bgColor.copy(alpha = 0.80f),
                                    0.82f to bgColor,
                                    1.0f to bgColor
                                )
                            )
                    )
                }

                // Header Content: PFP + Username + Edit (attached) + Change Banner + Info icon
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // User PFP (Clickable to change image + Camera badge)
                    val cleanName = userName.trim().ifEmpty { "User" }
                    val avatar = avatarUrl?.takeIf { it.isNotBlank() }?.let { SecureStore.safeImageUrl(it) }
                    Box(
                        modifier = Modifier.size(72.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .border(
                                    2.dp,
                                    if (capabilities.contains("badge_gold")) KlieColors.Gold
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                    CircleShape
                                )
                                .clickable {
                                    if (!avatarUrl.isNullOrBlank()) {
                                        showAvatarOptionsSheet = true
                                    } else {
                                        avatarPickerLauncher.launch("image/*")
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (avatar != null) {
                                AsyncImage(
                                    model = avatar,
                                    contentDescription = "User Avatar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        LucideIcons.User,
                                        contentDescription = "Default User Avatar",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        }

                        // Add/change avatar icon badge (camera)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = 2.dp, y = 2.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                                .clickable {
                                    if (!avatarUrl.isNullOrBlank()) {
                                        showAvatarOptionsSheet = true
                                    } else {
                                        avatarPickerLauncher.launch("image/*")
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                LucideIcons.Camera,
                                contentDescription = "Change Avatar",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }

                    // Name with edit icon attached directly next to it
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = userName.ifEmpty { "User" },
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )

                        // Edit icon attached next to username without circle background
                        IconButton(
                            onClick = { showEditProfile = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                LucideIcons.Edit,
                                contentDescription = "Edit Profile",
                                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                                modifier = Modifier.size(17.dp)
                            )
                        }

                        if (capabilities.contains("badge_neon")) {
                            Text(
                                "VIP",
                                color = KlieColors.PurpleLight,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.2.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(KlieColors.PurpleDim.copy(alpha = 0.25f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    // Change banner button (with Panorama icon)
                    IconButton(
                        onClick = {
                            if (!bannerUrl.isNullOrBlank()) {
                                showBannerOptionsSheet = true
                            } else {
                                bannerPickerLauncher.launch("image/*")
                            }
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            LucideIcons.Image,
                            contentDescription = "Banner",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // App Info "i" icon
                    IconButton(
                        onClick = { showAppInfo = true },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Text(
                            "i",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }

            // Animated navigation: Main Menu <-> Detail Section
            AnimatedContent(
                targetState = currentSection,
                transitionSpec = {
                    if (targetState != AccountMenuSection.MAIN) {
                        (slideInHorizontally { width -> width } + fadeIn()).togetherWith(
                            slideOutHorizontally { width -> -width } + fadeOut()
                        )
                    } else {
                        (slideInHorizontally { width -> -width } + fadeIn()).togetherWith(
                            slideOutHorizontally { width -> width } + fadeOut()
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
                label = "account_navigation"
            ) { target ->
                when (target) {
                    AccountMenuSection.MAIN -> {
                        AccountMenuList(
                            onSelect = { section ->
                                when (section) {
                                    AccountMenuSection.LOG_OUT -> showLogoutConfirm = true
                                    AccountMenuSection.DELETE_ACCOUNT -> {
                                        deletePassword = ""
                                        deleteError = ""
                                        showDeleteAccountConfirm = true
                                    }
                                    else -> currentSection = section
                                }
                            }
                        )
                    }
                    AccountMenuSection.UPGRADE -> {
                        UpgradeDetailView(onBack = { currentSection = AccountMenuSection.MAIN })
                    }
                    AccountMenuSection.FIDELITY_CARD -> {
                        FidelityCardDetailView(onBack = { currentSection = AccountMenuSection.MAIN })
                    }
                    AccountMenuSection.YOUR_CHARACTERS -> {
                        YourCharactersDetailView(
                            onBack = { currentSection = AccountMenuSection.MAIN },
                            onOpenChat = onOpenChat
                        )
                    }
                    AccountMenuSection.OFFLINE_CHARACTERS -> {
                        OfflineCharactersDetailView(
                            onBack = { currentSection = AccountMenuSection.MAIN },
                            onOpenChat = onOpenChat,
                            onExplore = onNavigateHome
                        )
                    }
                    AccountMenuSection.PERSONA -> {
                        PersonaDetailView(onBack = { currentSection = AccountMenuSection.MAIN })
                    }
                    AccountMenuSection.THEME -> {
                        ThemeDetailView(onBack = { currentSection = AccountMenuSection.MAIN })
                    }
                    AccountMenuSection.DATA -> {
                        DataDetailView(onBack = { currentSection = AccountMenuSection.MAIN })
                    }
                    AccountMenuSection.LOG_OUT, AccountMenuSection.DELETE_ACCOUNT -> {
                        Box(Modifier.fillMaxSize())
                    }
                }
            }
        }
    }

    // App Info Dialog
    if (showAppInfo) {
        AlertDialog(
            onDismissRequest = { showAppInfo = false },
            confirmButton = {
                TextButton(onClick = { showAppInfo = false }) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            },
            title = { Text("Klie") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Version: 1.2.0 (Build 27/11/2026)", fontWeight = FontWeight.SemiBold)
                    Text("© 2026 RevTech Company", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                }
            }
        )
    }

    // Edit Profile Dialog
    if (showEditProfile) {
        EditProfileDialog(onDismiss = { showEditProfile = false })
    }

    // Logout Confirmation Dialog
    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text("Log Out") },
            text = { Text("Are you sure you want to log out?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutConfirm = false
                        scope.launch { SessionManager.logout() }
                    }
                ) {
                    Text("Log Out", color = KlieColors.Red, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Delete Account Confirmation Dialog
    if (showDeleteAccountConfirm) {
        AlertDialog(
            onDismissRequest = {
                if (!isDeleting) {
                    showDeleteAccountConfirm = false
                    deleteError = ""
                }
            },
            title = { Text("Delete Account Permanently?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        "This action is permanent and cannot be undone. All your characters, chats and local data will be erased.\n\nHold the button below for 5 seconds to confirm deletion.",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )

                    HoldToConfirmButton(
                        label = "Hold 5s to Delete Account",
                        completedLabel = "Deleting Account...",
                        holdDurationMs = 5000L,
                        enabled = !isDeleting,
                        onConfirmed = {
                            isDeleting = true
                            deleteError = ""
                            scope.launch {
                                try {
                                    SessionManager.deleteAccount("")
                                    showDeleteAccountConfirm = false
                                } catch (e: Exception) {
                                    deleteError = e.message ?: "Delete failed."
                                    isDeleting = false
                                }
                            }
                        }
                    )

                    if (deleteError.isNotEmpty()) {
                        Text(deleteError, color = KlieColors.Red, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    enabled = !isDeleting,
                    onClick = {
                        showDeleteAccountConfirm = false
                        deleteError = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Modal Bottom Sheet for Avatar Options
    if (showAvatarOptionsSheet) {
        val avatarSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAvatarOptionsSheet = false },
            sheetState = avatarSheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Profile Picture",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 4.dp)
                )

                // Option 1: Set new PFP
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .clickable {
                            showAvatarOptionsSheet = false
                            avatarPickerLauncher.launch("image/*")
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        LucideIcons.Camera,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Set new profile picture",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Option 2: Remove current PFP
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(KlieColors.Red.copy(alpha = 0.1f))
                        .clickable {
                            showAvatarOptionsSheet = false
                            scope.launch {
                                try {
                                    SessionManager.deleteUserAvatar()
                                } catch (e: Exception) {
                                    // handle error
                                }
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        LucideIcons.Trash,
                        contentDescription = null,
                        tint = KlieColors.Red,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Remove current profile picture",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = KlieColors.Red
                    )
                }
            }
        }
    }

    // Modal Bottom Sheet for Banner Options
    if (showBannerOptionsSheet) {
        val bannerSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showBannerOptionsSheet = false },
            sheetState = bannerSheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Profile Banner",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 4.dp)
                )

                // Option 1: Set new banner
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .clickable {
                            showBannerOptionsSheet = false
                            bannerPickerLauncher.launch("image/*")
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        LucideIcons.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Set new banner",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Option 2: Remove current banner
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(KlieColors.Red.copy(alpha = 0.1f))
                        .clickable {
                            showBannerOptionsSheet = false
                            scope.launch {
                                try {
                                    SessionManager.deleteUserBanner()
                                } catch (e: Exception) {
                                    // handle error
                                }
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        LucideIcons.Trash,
                        contentDescription = null,
                        tint = KlieColors.Red,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Remove current banner",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = KlieColors.Red
                    )
                }
            }
        }
    }
}

// Menu List Screen
@Composable
private fun AccountMenuList(onSelect: (AccountMenuSection) -> Unit) {
    val nsfwEnabled by SessionManager.nsfwEnabled.collectAsState()
    val scope = rememberCoroutineScope()
    val items = listOf(
        AccountMenuSection.UPGRADE to "Upgrade",
        AccountMenuSection.FIDELITY_CARD to "Fidelity Card",
        AccountMenuSection.YOUR_CHARACTERS to "Your Characters",
        AccountMenuSection.OFFLINE_CHARACTERS to "Offline Characters",
        AccountMenuSection.PERSONA to "Persona",
        AccountMenuSection.THEME to "Theme",
        AccountMenuSection.DATA to "Data",
        AccountMenuSection.LOG_OUT to "Log Out",
        AccountMenuSection.DELETE_ACCOUNT to "Delete Account"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 8.dp)
    ) {
        // NSFW Characters visibility toggle right above Upgrade
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(
                        text = "NSFW Characters",
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Show 18+ unfiltered characters in explore & home",
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                        fontSize = 12.sp
                    )
                }

                Switch(
                    checked = nsfwEnabled,
                    onCheckedChange = { isChecked ->
                        SessionManager.setNsfw(isChecked)
                        scope.launch { SessionManager.refreshCharacters(force = true) }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 24.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.08f),
                thickness = 0.8.dp
            )
        }

        items(items.size) { idx ->
            val (section, title) = items[idx]
            val isDanger = section == AccountMenuSection.LOG_OUT || section == AccountMenuSection.DELETE_ACCOUNT

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(section) }
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    color = if (isDanger) KlieColors.Red else MaterialTheme.colorScheme.onBackground,
                    fontSize = 16.sp,
                    fontWeight = if (isDanger) FontWeight.Bold else FontWeight.SemiBold
                )

                Icon(
                    imageVector = LucideIcons.ChevronRight,
                    contentDescription = null,
                    tint = if (isDanger) KlieColors.Red.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f),
                    modifier = Modifier.size(20.dp)
                )
            }

            if (idx < items.size - 1) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 24.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.08f),
                    thickness = 0.8.dp
                )
            }
        }
    }
}

// Common Sub-View Header
@Composable
private fun SubViewHeader(
    title: String,
    onBack: () -> Unit,
    action: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(38.dp)
        ) {
            Icon(
                LucideIcons.ArrowLeft,
                contentDescription = "Back",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }

        Text(
            text = title,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 20.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.weight(1f)
        )

        if (action != null) {
            action()
        }
    }
}

// 1. Upgrade View (Card 5 layout vertical: Specs table + checklist + bottom button)
data class PlanSpec(val label: String, val value: String)

@Composable
private fun UpgradeDetailView(onBack: () -> Unit) {
    val plan by SessionManager.currentPlan.collectAsState()
    val planLabel = (plan.ifEmpty { "FREE" }).uppercase()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        SubViewHeader(title = "Upgrade", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Free / Starter Plan
            ReactBitsPlanCard(
                title = "Starter",
                price = "€0",
                period = "forever",
                subtitle = "For private local-first AI chat with no initial charges.",
                badge = null,
                isCurrent = planLabel == "FREE" || planLabel == "SANDBOX",
                specs = listOf(
                    PlanSpec("Messages", "Unlimited"),
                    PlanSpec("Ads", "Every 20 msgs"),
                    PlanSpec("RAG Memory", "70 msgs"),
                    PlanSpec("Checkpoints", "1 save"),
                    PlanSpec("Locations", "5 locations"),
                    PlanSpec("Personas", "15 personas")
                ),
                checklist = listOf(
                    "Unlimited Chatbots",
                    "SFW & NSFW Mode Toggle",
                    "Download 3 characters / week"
                ),
                onSelect = {}
            )

            // Plus / Team Plan (Recommended)
            ReactBitsPlanCard(
                title = "Plus",
                price = "€2,99",
                period = "per month",
                subtitle = "For regular creators looking for an ad-free flow and more memory.",
                badge = "Recommended",
                isCurrent = planLabel == "PLUS",
                specs = listOf(
                    PlanSpec("Messages", "Unlimited"),
                    PlanSpec("Ads", "None (100% Ad-Free)"),
                    PlanSpec("RAG Memory", "300 msgs"),
                    PlanSpec("Checkpoints", "3 saves"),
                    PlanSpec("Locations", "20 locations"),
                    PlanSpec("Personas", "30 personas")
                ),
                checklist = listOf(
                    "Everything in Starter",
                    "Download 3 characters / week",
                    "High priority generation"
                ),
                onSelect = {}
            )

            // Pro / Power User Plan
            ReactBitsPlanCard(
                title = "Pro",
                price = "€4,99",
                period = "per month",
                subtitle = "The ultimate tier for power creators building deep infinite worlds.",
                badge = null,
                isCurrent = planLabel == "PRO",
                specs = listOf(
                    PlanSpec("Messages", "Unlimited"),
                    PlanSpec("Ads", "None (100% Ad-Free)"),
                    PlanSpec("RAG Memory", "Unlimited"),
                    PlanSpec("Checkpoints", "30 saves"),
                    PlanSpec("Locations", "50 locations"),
                    PlanSpec("Personas", "60 personas")
                ),
                checklist = listOf(
                    "Everything in Plus",
                    "Unlimited RAG memory context",
                    "Turbo-charged performance",
                    "Download 3 characters / week"
                ),
                onSelect = {}
            )

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ReactBitsPlanCard(
    title: String,
    price: String,
    period: String,
    subtitle: String,
    badge: String?,
    isCurrent: Boolean,
    specs: List<PlanSpec>,
    checklist: List<String>,
    onSelect: () -> Unit
) {
    val isRecommended = badge != null
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val primaryColor = MaterialTheme.colorScheme.primary

    // Border: if current or recommended, accent with subtle primary/outline, else theme outlineVariant
    val borderColor = when {
        isRecommended -> primaryColor.copy(alpha = 0.5f)
        isCurrent -> onSurfaceColor.copy(alpha = 0.25f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KlieColors.RadiusLg.dp))
            .background(surfaceColor)
            .border(1.dp, borderColor, RoundedCornerShape(KlieColors.RadiusLg.dp))
            .padding(22.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header: Title + Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = onSurfaceColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )

                if (badge != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(primaryColor.copy(alpha = 0.15f))
                            .border(1.dp, primaryColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = badge,
                            color = primaryColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.3.sp
                        )
                    }
                }
            }

            // Price Row
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = price,
                    color = onSurfaceColor,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                )
                Text(
                    text = period,
                    color = onSurfaceColor.copy(alpha = 0.55f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }

            // Subtitle
            Text(
                text = subtitle,
                color = onSurfaceColor.copy(alpha = 0.65f),
                fontSize = 13.sp,
                lineHeight = 18.sp
            )

            // Specs Table (Specs with dividers)
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                specs.forEachIndexed { idx, spec ->
                    if (idx > 0) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            thickness = 1.dp
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = spec.label,
                            color = onSurfaceColor.copy(alpha = 0.7f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = spec.value,
                            color = onSurfaceColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Checklist
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                checklist.forEach { item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = LucideIcons.Check,
                            contentDescription = null,
                            tint = if (isRecommended) primaryColor else onSurfaceColor.copy(alpha = 0.75f),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = item,
                            color = onSurfaceColor.copy(alpha = 0.85f),
                            fontSize = 13.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // CTA Button
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(KlieColors.RadiusMd.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(KlieColors.RadiusMd.dp))
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Current plan",
                        color = onSurfaceColor.copy(alpha = 0.55f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(KlieColors.RadiusMd.dp))
                        .background(
                            if (isRecommended) primaryColor
                            else MaterialTheme.colorScheme.onSurface
                        )
                        .clickable { onSelect() }
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Choose $title",
                        color = if (isRecommended) MaterialTheme.colorScheme.onPrimary
                               else MaterialTheme.colorScheme.surface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = LucideIcons.ArrowUpRight,
                        contentDescription = null,
                        tint = if (isRecommended) MaterialTheme.colorScheme.onPrimary
                               else MaterialTheme.colorScheme.surface,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

// 2. Fidelity Card View
@Composable
private fun FidelityCardDetailView(onBack: () -> Unit) {
    val points by SessionManager.points.collectAsState()
    val promoCode by SessionManager.promoCode.collectAsState()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        SubViewHeader(title = "Fidelity Card", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Points Balance Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), RoundedCornerShape(24.dp))
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(KlieColors.Gold.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(LucideIcons.Star, contentDescription = null, tint = KlieColors.Gold, modifier = Modifier.size(30.dp))
                    }

                    Text(
                        "TOTAL POINTS EARNED",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )

                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "$points",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Black
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "PTS",
                            color = KlieColors.Gold,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }

                    Text(
                        "Every message sent to any character earns you 1 point. Keep chatting to accumulate points!",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 16.sp
                    )
                }
            }

            // Promo Code Card
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "YOUR PROMO CODE",
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = promoCode.ifEmpty { "KLIE-MEMBER" },
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )

                    Button(
                        onClick = {
                            scope.launch {
                                clipboard.setText(AnnotatedString(promoCode.ifEmpty { "KLIE-MEMBER" }))
                                copied = true
                                kotlinx.coroutines.delay(2000)
                                copied = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (copied) KlieColors.Green else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                            contentColor = if (copied) Color.White else MaterialTheme.colorScheme.onSurface
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(if (copied) "Copied!" else "Copy", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Text(
                    text = "Share your promo code with friends! When someone uses your promo code during sign up, you will receive 100 points.",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

// 3. Your Characters View
@Composable
private fun YourCharactersDetailView(onBack: () -> Unit, onOpenChat: () -> Unit) {
    val myCharacters by SessionManager.myCharacters.collectAsState()
    var showWizard by remember { mutableStateOf(false) }
    var editingChar by remember { mutableStateOf<KlieCharacter?>(null) }
    var selectedCharForAction by remember { mutableStateOf<KlieCharacter?>(null) }
    var charToDelete by remember { mutableStateOf<KlieCharacter?>(null) }
    var isDeletingChar by remember { mutableStateOf(false) }
    var deleteCharError by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize()) {
        SubViewHeader(title = "Your Characters", onBack = onBack)

        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .height(200.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
                        .clickable {
                            editingChar = null
                            showWizard = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            LucideIcons.Plus,
                            contentDescription = "Create",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            "CREATE",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            "New Character",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                            fontSize = 11.sp
                        )
                    }
                }
            }

            items(myCharacters, key = { it.id }) { char ->
                Box(
                    modifier = Modifier
                        .height(200.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
                        .clickable {
                            selectedCharForAction = char
                        }
                ) {
                    val url = SecureStore.safeImageUrl(char.imageUrl)
                    if (url != null) {
                        AsyncImage(
                            model = url,
                            contentDescription = char.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = char.name,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    // Modal / Dialog for Options: Chat, Modify, Delete
    selectedCharForAction?.let { char ->
        Dialog(onDismissRequest = { selectedCharForAction = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        char.name,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { selectedCharForAction = null },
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

                // 1. Chat
                Button(
                    onClick = {
                        selectedCharForAction = null
                        SessionManager.selectCharacter(char)
                        onOpenChat()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(LucideIcons.MessageSquare, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Chat", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }

                // 2. Modify
                Button(
                    onClick = {
                        selectedCharForAction = null
                        editingChar = char
                        showWizard = true
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(LucideIcons.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Modify", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }

                // 3. Delete
                Button(
                    onClick = {
                        selectedCharForAction = null
                        deleteCharError = ""
                        charToDelete = char
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KlieColors.Red.copy(alpha = 0.12f),
                        contentColor = KlieColors.Red
                    )
                ) {
                    Icon(LucideIcons.Trash, contentDescription = null, tint = KlieColors.Red, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Delete", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }

    // Delete Character Confirmation Dialog (Hold 5s to delete)
    charToDelete?.let { char ->
        AlertDialog(
            onDismissRequest = {
                if (!isDeletingChar) {
                    charToDelete = null
                    deleteCharError = ""
                }
            },
            title = { Text("Delete ${char.name}?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        "This action is permanent and cannot be undone. All chats and data associated with this character will be erased.\n\nHold the button below for 5 seconds to confirm deletion.",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )

                    HoldToConfirmButton(
                        label = "Hold 5s to Delete Character",
                        completedLabel = "Deleting Character...",
                        holdDurationMs = 5000L,
                        enabled = !isDeletingChar,
                        onConfirmed = {
                            isDeletingChar = true
                            deleteCharError = ""
                            scope.launch {
                                try {
                                    SessionManager.deleteCharacter(char.id)
                                    isDeletingChar = false
                                    charToDelete = null
                                } catch (e: Exception) {
                                    deleteCharError = e.message ?: "Failed to delete character."
                                    isDeletingChar = false
                                }
                            }
                        }
                    )

                    if (deleteCharError.isNotEmpty()) {
                        Text(deleteCharError, color = KlieColors.Red, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    enabled = !isDeletingChar,
                    onClick = {
                        charToDelete = null
                        deleteCharError = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showWizard) {
        Dialog(
            onDismissRequest = {
                showWizard = false
                editingChar = null
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                CreatorWizard(
                    editingCharacter = editingChar,
                    onDone = {
                        showWizard = false
                        editingChar = null
                    }
                )
            }
        }
    }
}

// 4. Offline Characters View
@Composable
private fun OfflineCharactersDetailView(
    onBack: () -> Unit,
    onOpenChat: () -> Unit,
    onExplore: () -> Unit
) {
    val downloaded by SessionManager.downloadedCharacters.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        SubViewHeader(title = "Offline Characters", onBack = onBack)

        if (downloaded.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        LucideIcons.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        "No Offline Characters",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Characters you download from their profile sheet will appear here so you can chat offline anytime.",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 17.sp
                    )

                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = onExplore,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(LucideIcons.Compass, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Explore Characters", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(downloaded, key = { it.id }) { char ->
                    Box(
                        modifier = Modifier
                            .height(200.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
                            .clickable {
                                SessionManager.selectCharacter(char)
                                onOpenChat()
                            }
                    ) {
                        val url = SecureStore.safeImageUrl(char.imageUrl)
                        if (url != null) {
                            AsyncImage(
                                model = url,
                                contentDescription = char.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                                .padding(10.dp)
                        ) {
                            Column {
                                Text(
                                    text = char.name,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        LucideIcons.Download,
                                        contentDescription = null,
                                        tint = KlieColors.Green,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "OFFLINE READY",
                                        color = KlieColors.Green,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// 5. Persona View (Multi-persona management + step-by-step wizard)
@Composable
private fun PersonaDetailView(onBack: () -> Unit) {
    val personas by SessionManager.personas.collectAsState()
    val activeId by SessionManager.activePersonaId.collectAsState()
    var showStepWizard by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            // Header with + circle button in top-right only when >= 1 persona exists
            SubViewHeader(
                title = "Persona",
                onBack = onBack,
                action = if (personas.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { showStepWizard = true },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(
                                LucideIcons.Plus,
                                contentDescription = "Add Persona",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else null
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                if (personas.isEmpty()) {
                    // When 0 personas, center message + button "Add a Persona"
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(
                                LucideIcons.User,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                                modifier = Modifier.size(56.dp)
                            )
                            Text(
                                "No Personas Yet",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Create personas so characters can personalize their interactions with you.",
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = { showStepWizard = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(LucideIcons.Plus, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Add a Persona", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    Text(
                        "SAVED PERSONAS",
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        personas.forEach { persona ->
                            val isActive = persona.id == activeId || (activeId.isEmpty() && personas.firstOrNull()?.id == persona.id)

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .border(
                                        1.5.dp,
                                        if (isActive) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                                        RoundedCornerShape(16.dp)
                                    )
                                    .clickable { SessionManager.selectPersona(persona.id) }
                                    .padding(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isActive) LucideIcons.RadioChecked else LucideIcons.RadioUnchecked,
                                        contentDescription = null,
                                        tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                                        modifier = Modifier.size(22.dp)
                                    )

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = persona.name.ifEmpty { "Unnamed Persona" },
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (persona.sex.isNotEmpty()) {
                                                Text(
                                                    text = persona.sex,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }

                                        if (persona.description.isNotEmpty()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = persona.description,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                                fontSize = 12.sp,
                                                maxLines = 2
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = { scope.launch { SessionManager.deletePersona(persona.id) } },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            LucideIcons.Trash,
                                            contentDescription = "Delete Persona",
                                            tint = KlieColors.Red.copy(alpha = 0.6f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showStepWizard,
            enter = slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)),
            exit = slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)),
            modifier = Modifier.fillMaxSize().zIndex(110f)
        ) {
            PersonaStepWizardContent(
                onDismiss = { showStepWizard = false },
                onSave = { newPersona ->
                    scope.launch {
                        SessionManager.savePersonaItem(newPersona)
                        showStepWizard = false
                    }
                }
            )
        }
    }
}

// Persona Step-by-Step Wizard Content (Full screen or dialog)
@Composable
internal fun PersonaStepWizardContent(
    initialPersona: UserPersona? = null,
    onDismiss: () -> Unit,
    onSave: (UserPersona) -> Unit
) {
    var step by remember { mutableIntStateOf(1) }
    val totalSteps = 5

    var name by remember { mutableStateOf(initialPersona?.name ?: "") }
    var sex by remember { mutableStateOf(initialPersona?.sex ?: "") }
    var description by remember { mutableStateOf(initialPersona?.description ?: "") }
    var personality by remember { mutableStateOf(initialPersona?.personality ?: "") }
    var body by remember { mutableStateOf(initialPersona?.body ?: "") }
    var clothing by remember { mutableStateOf(initialPersona?.clothing ?: "") }
    var gadgets by remember { mutableStateOf(initialPersona?.gadgets ?: "") }

    val personaStepLabels = listOf("Identity", "Backstory", "Traits", "Appearance", "Gear")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Wizard Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(LucideIcons.ArrowLeft, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                }
                Text(
                    if (initialPersona != null) "EDIT PERSONA" else "NEW PERSONA",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(start = 4.dp)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "${step} of $totalSteps",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Step Progress Component (React-drop inspired)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                personaStepLabels.forEachIndexed { index, label ->
                    val stepIndex = index + 1
                    val isCurrent = step == stepIndex
                    val isComplete = stepIndex <= step
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                if (stepIndex < step || (stepIndex == 2 && name.isNotBlank())) {
                                    step = stepIndex
                                }
                            },
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isComplete) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                                )
                        )
                        Text(
                            text = "${index + 1}. $label",
                            maxLines = 1,
                            fontSize = 10.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCurrent) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                        )
                    }
                }
            }

            // Step Contents
            when (step) {
                1 -> {
                    Text(
                        "Step 1: Identity & Name",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "How should the characters address you?",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        fontSize = 12.sp
                    )
                    MeTextField("Persona Name", "e.g. Alex", name) { name = it }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Gender / Orientation", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        var sexMenu by remember { mutableStateOf(false) }
                        Box {
                            OutlinedTextField(
                                value = sex.ifEmpty { "Select Gender" },
                                onValueChange = {},
                                readOnly = true,
                                shape = RoundedCornerShape(16.dp),
                                colors = meFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { sexMenu = true }
                            )
                            DropdownMenu(expanded = sexMenu, onDismissRequest = { sexMenu = false }) {
                                listOf("Male", "Female", "Non-binary", "Other").forEach { opt ->
                                    DropdownMenuItem(
                                        text = { Text(opt) },
                                        onClick = {
                                            sex = opt
                                            sexMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                2 -> {
                    Text(
                        "Step 2: Background & Bio",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Tell characters about your backstory and origin.",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        fontSize = 12.sp
                    )
                    MeTextArea("Bio & Backstory", "e.g. College student studying astrophysics...", description) { description = it }
                }
                3 -> {
                    Text(
                        "Step 3: Personality Traits",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Define your temperament and speech style.",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        fontSize = 12.sp
                    )
                    MeTextArea("Personality", "e.g. Calm, witty, sarcastic, empathetic...", personality) { personality = it }
                }
                4 -> {
                    Text(
                        "Step 4: Physical Appearance",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Describe height, eyes, hair color, physique.",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        fontSize = 12.sp
                    )
                    MeTextArea("Body & Appearance", "e.g. Tall, silver hair, blue eyes...", body) { body = it }
                }
                5 -> {
                    Text(
                        "Step 5: Outfit & Gadgets",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "What do you usually wear and carry around?",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        fontSize = 12.sp
                    )
                    MeTextArea("Clothing", "e.g. Leather jacket, hoodie, sneakers...", clothing) { clothing = it }
                    MeTextArea("Gadgets & Accessories", "e.g. Smartwatch, sketchbook, pocket knife...", gadgets) { gadgets = it }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Wizard Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (step > 1) Arrangement.SpaceBetween else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step > 1) {
                    TextButton(onClick = { step -= 1 }) {
                        Text("Back", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    }
                }

                if (step < totalSteps) {
                    Button(
                        onClick = { step += 1 },
                        enabled = if (step == 1) name.isNotBlank() else true,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text("Next →", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = {
                            onSave(
                                UserPersona(
                                    id = initialPersona?.id ?: UUID.randomUUID().toString(),
                                    name = name.trim(),
                                    sex = sex.trim(),
                                    description = description.trim(),
                                    personality = personality.trim(),
                                    body = body.trim(),
                                    clothing = clothing.trim(),
                                    gadgets = gadgets.trim()
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = KlieColors.Green,
                            contentColor = Color.White
                        )
                    ) {
                        Text("Save Persona", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// 6. Theme View
@Composable
private fun ThemeDetailView(onBack: () -> Unit) {
    val themeMode by SessionManager.themeMode.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        SubViewHeader(title = "Theme", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                "SELECT APP THEME",
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )

            listOf(
                Triple(ThemeMode.SYSTEM, "System Default", LucideIcons.Sliders),
                Triple(ThemeMode.LIGHT, "Light Theme", LucideIcons.Sun),
                Triple(ThemeMode.DARK, "Dark Theme", LucideIcons.Moon)
            ).forEach { (mode, label, icon) ->
                val isSelected = themeMode == mode

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .border(
                            1.5.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                            RoundedCornerShape(16.dp)
                        )
                        .clickable { SessionManager.setThemeMode(mode) }
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(24.dp)
                    )

                    Text(
                        text = label,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )

                    Icon(
                        imageVector = if (isSelected) LucideIcons.RadioChecked else LucideIcons.RadioUnchecked,
                        contentDescription = null,
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

// 7. Data View (Export & Sync optimized: local, zero Supabase egress)
@Composable
private fun DataDetailView(onBack: () -> Unit) {
    var iCloud by remember { mutableStateOf(false) }
    var gdrive by remember { mutableStateOf(false) }
    var dropbox by remember { mutableStateOf(false) }
    var proton by remember { mutableStateOf(false) }
    var exportSuccess by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        SubViewHeader(title = "Data & Backup", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Local Export & Import
            Text(
                "LOCAL BACKUP (ZERO CLOUD EGRESS)",
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = {
                        SessionManager.exportBackup()
                        exportSuccess = true
                        scope.launch {
                            kotlinx.coroutines.delay(2500)
                            exportSuccess = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (exportSuccess) KlieColors.Green else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (exportSuccess) Color.White else MaterialTheme.colorScheme.onSurface
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        if (exportSuccess) LucideIcons.Check else LucideIcons.Folder,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (exportSuccess) "Exported!" else "Export Data", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { SessionManager.importBackup() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(LucideIcons.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Import Data", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Text(
                "Data export runs 100% on-device from your local encrypted vault. It never downloads characters or assets from Supabase storage, preventing high egress costs.",
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                fontSize = 11.5.sp,
                lineHeight = 15.sp
            )

            // Cloud Sync Services
            Text(
                "CLOUD SYNCHRONIZATION",
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                MeToggleRow("iCloud Drive", iCloud) { iCloud = it }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.08f))
                MeToggleRow("Google Drive", gdrive) { gdrive = it }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.08f))
                MeToggleRow("Dropbox", dropbox) { dropbox = it }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.08f))
                MeToggleRow("Proton Drive", proton) { proton = it }
            }
        }
    }
}

// Helpers
@Composable
private fun MeToggleRow(label: String, isOn: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.weight(1f))
        Switch(checked = isOn, onCheckedChange = onChange)
    }
}

@Composable
private fun EditProfileDialog(onDismiss: () -> Unit) {
    val userName by SessionManager.currentUserName.collectAsState()
    var displayName by remember { mutableStateOf(userName) }
    var saveMessage by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("EDIT PROFILE", color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Black)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Display Name", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = displayName, onValueChange = { displayName = it }, singleLine = true, colors = meFieldColors(), modifier = Modifier.fillMaxWidth())
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Blocked Characters", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                MeButton("Unlock All Characters", fg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), bg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f), onClick = { SessionManager.clearBlocked() })
            }
            if (saveMessage.isNotEmpty()) {
                Text(saveMessage, color = if (isError) KlieColors.RoseLight else KlieColors.Green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                MeButton("Cancel", fg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), bg = MaterialTheme.colorScheme.surfaceVariant, fill = false, onClick = onDismiss)
                Spacer(Modifier.width(8.dp))
                MeButton("Save", fill = false, onClick = {
                    val targetName = displayName
                    onDismiss()
                    scope.launch {
                        try {
                            SessionManager.updateDisplayName(targetName)
                        } catch (e: Exception) {
                            // rollback handled by SessionManager
                        }
                    }
                })
            }
        }
    }
}

@Composable
private fun MeTextField(label: String, placeholder: String, value: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = value, onValueChange = onChange,
            placeholder = { Text(placeholder, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f), fontSize = 12.sp) },
            shape = RoundedCornerShape(16.dp),
            singleLine = true, colors = meFieldColors(), modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun MeTextArea(label: String, placeholder: String, value: String, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = value, onValueChange = onChange,
            placeholder = { Text(placeholder, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f), fontSize = 12.sp) },
            shape = RoundedCornerShape(16.dp),
            minLines = 2, maxLines = 4, colors = meFieldColors(), modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun MeButton(
    title: String,
    fg: Color = MaterialTheme.colorScheme.background,
    bg: Color = MaterialTheme.colorScheme.onSurface,
    fill: Boolean = true,
    disabled: Boolean = false,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = !disabled,
        colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg),
        modifier = if (fill) Modifier.fillMaxWidth() else Modifier
    ) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun meFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MaterialTheme.colorScheme.onSurface, unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
    unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
    cursorColor = MaterialTheme.colorScheme.primary,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
)

@Composable
fun HoldToConfirmButton(
    label: String,
    completedLabel: String = "Confirmed",
    holdDurationMs: Long = 5000L,
    enabled: Boolean = true,
    onConfirmed: () -> Unit
) {
    val progress = remember { Animatable(0f) }
    var isHolding by remember { mutableStateOf(false) }
    var isTriggered by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(isHolding, isTriggered) {
        if (isHolding && !isTriggered) {
            val remainingFraction = 1f - progress.value
            val timeToFinish = (holdDurationMs * remainingFraction).toLong()
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = timeToFinish.toInt().coerceAtLeast(10),
                    easing = LinearEasing
                )
            )
            if (progress.value >= 0.999f && !isTriggered) {
                isTriggered = true
                onConfirmed()
            }
        } else if (!isHolding && !isTriggered) {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 200, easing = LinearEasing)
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(KlieColors.Red.copy(alpha = 0.15f))
            .border(
                1.5.dp,
                if (isHolding) KlieColors.Red else KlieColors.Red.copy(alpha = 0.35f),
                RoundedCornerShape(14.dp)
            )
            .pointerInput(enabled, isTriggered) {
                if (!enabled || isTriggered) return@pointerInput
                detectTapGestures(
                    onPress = {
                        isHolding = true
                        val released = tryAwaitRelease()
                        isHolding = false
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        // Red progress fill bar growing horizontally
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction = progress.value)
                .height(52.dp)
                .background(KlieColors.Red)
        )

        // Text & percentage / count
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                LucideIcons.Trash,
                contentDescription = null,
                tint = if (progress.value > 0.45f) Color.White else KlieColors.Red,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            val currentSeconds = (progress.value * 5f).toInt()
            val text = when {
                isTriggered -> completedLabel
                isHolding -> "Hold... (${currentSeconds}s / 5s)"
                else -> label
            }
            Text(
                text = text,
                color = if (progress.value > 0.45f) Color.White else MaterialTheme.colorScheme.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
