package com.revtechcompany.klie.ui

import android.content.Intent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.revtechcompany.klie.R
import com.revtechcompany.klie.data.ModelDownloader
import com.revtechcompany.klie.data.deviceRamGb
import com.revtechcompany.klie.data.NeedsVerification
import com.revtechcompany.klie.data.SessionManager
import com.revtechcompany.klie.ui.theme.KlieColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class OnboardingStep { Splash, Features, Auth, Verify }

@Composable
fun Onboarding(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val ramGb = remember { ctx.deviceRamGb() }
    val hasEnoughRam = remember { ramGb >= 5.5 }

    // The wizard always opens on the branded splash, then the feature tour,
    // then signup/login. Low-RAM devices still get the cloud-key step so the
    // app has a usable AI backend before authentication.
    var step by remember { mutableStateOf(OnboardingStep.Features) }
    var verifyEmail by remember { mutableStateOf("") }
    var authMode by remember { mutableStateOf("signup") }

    // Start background setup: initialize local on-device engine
    LaunchedEffect(Unit) {
        SessionManager.ensureStore(ctx.applicationContext)
        SessionManager.setModelDownloaded(true)
        SessionManager.setAiEngine("local")
    }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (step) {
            OnboardingStep.Splash -> SplashScreen(
                onFinished = { step = OnboardingStep.Features }
            )
            OnboardingStep.Features -> FeaturesScreen(
                onContinue = {
                    authMode = "signup"
                    step = OnboardingStep.Auth
                },
                onLogin = {
                    authMode = "login"
                    step = OnboardingStep.Auth
                }
            )
            OnboardingStep.Auth -> {
                // Ensure click ripple effect is gray instead of cyan
                val currentScheme = MaterialTheme.colorScheme
                val grayRippleScheme = currentScheme.copy(
                    primary = Color(0xFF757575)
                )
                MaterialTheme(colorScheme = grayRippleScheme) {
                    AuthScreen(
                        initialMode = authMode,
                        showBack = true,
                        onBack = {
                            step = OnboardingStep.Features
                        },
                        onNeedsVerification = { email ->
                            verifyEmail = email
                            step = OnboardingStep.Verify
                        }
                    )
                }
            }
            OnboardingStep.Verify -> VerifyCodeScreen(
                email = verifyEmail,
                onBack = { step = OnboardingStep.Auth },
                // Code accepted — account now verified, land on Log In.
                onVerified = {
                    authMode = "login"
                    step = OnboardingStep.Auth
                }
            )
        }
    }
}

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val alpha = remember { Animatable(1f) }
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val themeParam = if (isLight) "light" else "dark"
    val bgColor = if (isLight) android.graphics.Color.parseColor("#F4F4F6") else android.graphics.Color.BLACK
    val composeBg = MaterialTheme.colorScheme.background
    var webReady by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(3000)
        alpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing)
        )
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(composeBg)
            .graphicsLayer { this.alpha = alpha.value },
        contentAlignment = Alignment.Center
    ) {
        // No fallback icon to avoid flashing static logo before liquid glass animation

        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(bgColor)
                    setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowFileAccess = true
                        allowContentAccess = true
                        allowFileAccessFromFileURLs = true
                        allowUniversalAccessFromFileURLs = true
                        loadWithOverviewMode = true
                        useWideViewPort = true
                    }
                    addJavascriptInterface(object {
                        @JavascriptInterface
                        fun onReady() {
                            post { webReady = true }
                        }
                    }, "AndroidBridge")
                    webViewClient = WebViewClient()
                    webChromeClient = WebChromeClient()
                    loadUrl("file:///android_asset/splash/index.html?theme=$themeParam")
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { this.alpha = if (webReady) 1f else 0f }
        )
    }
}

// MARK: Features — three promise cards, then signup/login.
@Composable
private fun FeaturesScreen(onContinue: () -> Unit, onLogin: () -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val titleSize = if (maxHeight < 700.dp) 28.sp else 33.sp
        Column(
            modifier = Modifier.fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(top = 40.dp, bottom = 18.dp)
        ) {
            Text(
                "Everything you were looking for,\nfinally in your hands.",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = titleSize,
                lineHeight = titleSize * 1.12f,
                fontWeight = FontWeight.Black
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Your characters, your AI, your style — all together in one place.",
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
            Spacer(Modifier.height(26.dp))

            FeatureCard(
                icon = LucideIcons.AutoAwesome,
                title = "Import your characters",
                chips = listOf("Swerve", "Chai", "Emochi")
            )
            Spacer(Modifier.height(12.dp))
            FeatureCard(
                icon = LucideIcons.WifiOff,
                title = "Works offline"
            )
            Spacer(Modifier.height(12.dp))
            FeatureCard(
                icon = LucideIcons.Sliders,
                title = "Customize every detail"
            )

            Spacer(Modifier.height(26.dp))
            Button(
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.onBackground,
                    contentColor = MaterialTheme.colorScheme.background
                )
            ) {
                Text("Get started", fontWeight = FontWeight.Black, fontSize = 14.sp)
                Spacer(Modifier.width(8.dp))
                Icon(LucideIcons.ArrowRight, contentDescription = null, modifier = Modifier.size(15.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Already have an account?",
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                    fontSize = 12.sp
                )
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = onLogin) {
                    Text(
                        "Log in",
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    chips: List<String> = emptyList()
) {
    val onBg = MaterialTheme.colorScheme.onBackground
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val gradient = if (isLight) {
        Brush.linearGradient(listOf(Color(0xFFF7F8FA), Color(0xFFE7E9ED)))
    } else {
        Brush.linearGradient(listOf(Color(0xFF1A1C21), Color(0xFF0A0B0E)))
    }
    val borderColor = if (isLight) Color(0xFFE0E2E7) else MaterialTheme.colorScheme.outline

    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(gradient)
            .border(1.dp, borderColor, RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(38.dp).clip(CircleShape)
                .background(onBg.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = onBg, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = onBg, fontSize = 15.sp, fontWeight = FontWeight.Black)
            if (chips.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    chips.forEach { chip ->
                        Text(
                            chip,
                            color = onBg.copy(alpha = 0.8f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(CircleShape)
                                .background(onBg.copy(alpha = 0.07f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

private val CloudProviders = listOf(
    "gemini", "cerebras", "groq", "openrouter", "openai", "anthropic", "mistral", "deepseek"
)

// MARK: Auth — "All Ready, sign in and start!" / "Welcome back" + illustration + social
@Composable
private fun AuthScreen(
    initialMode: String = "signup",
    showBack: Boolean = true,
    onBack: () -> Unit,
    onNeedsVerification: (String) -> Unit
) {
    var mode by remember(initialMode) { mutableStateOf(initialMode) }
    var loginIdx by remember(initialMode) { mutableStateOf(0) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordFocused by remember { mutableStateOf(false) }
    var referredBy by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // Login greeting: a different phrase every app open (persisted rotation).
    LaunchedEffect(initialMode) {
        if (initialMode == "login") loginIdx = SessionManager.nextLoginGreeting()
    }

    fun submit() {
        if (busy) return
        error = ""
        busy = true
        scope.launch {
            try {
                if (mode == "login") {
                    SessionManager.login(email.trim(), password)
                } else {
                    SessionManager.signup(email.trim(), password, referredBy.trim().ifEmpty { null })
                }
            } catch (e: NeedsVerification) {
                onNeedsVerification(e.email)
            } catch (e: Exception) {
                var msg = e.message ?: "Something went wrong."
                if (msg.contains("401")) msg = "Invalid email or password."
                error = msg
            } finally {
                busy = false
            }
        }
    }

    fun social(provider: String) {
        if (busy) return
        busy = true
        error = ""
        scope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val client = okhttp3.OkHttpClient()
                    val bodyJson = """{"provider":"$provider","callbackURL":"https://www.revtechcompany.com/"}"""
                    val req = okhttp3.Request.Builder()
                        .url("https://www.revtechcompany.com/api/auth/sign-in/social")
                        .post(with(okhttp3.RequestBody.Companion) {
                            with(okhttp3.MediaType.Companion) {
                                bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType())
                            }
                        })
                        .header("User-Agent", "Klie-Android/1.0")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        val text = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) error("HTTP ${resp.code}: $text")
                        val obj = org.json.JSONObject(text)
                        obj.optString("url")
                    }
                }
            }
            busy = false
            result.onSuccess { oauthUrl ->
                if (oauthUrl.isNotBlank()) {
                    context.startActivity(Intent(Intent.ACTION_VIEW, oauthUrl.toUri()))
                } else {
                    error = "OAuth URL missing for $provider"
                }
            }.onFailure { e ->
                error = e.message ?: "Social login failed"
            }
        }
    }

    // Adaptive: read the real window and scale hero, type, CTA and circles.
    // Short screens (<640dp) compact; narrow screens (<360dp) shrink circles;
    // wide screens (tablet/landscape/desktop window) cap the form at 480dp.
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val compactH = maxHeight < 640.dp
        val titleSize = if (compactH) 22.sp else 26.sp
        val ctaH = if (compactH) 48.dp else 52.dp
        val circle = if (maxWidth < 360.dp) 56.dp else 64.dp
        val sectionGap = if (compactH) 10.dp else 14.dp
    Column(
        modifier = Modifier.align(Alignment.TopCenter)
            .widthIn(max = 480.dp).fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp).padding(top = 16.dp, bottom = 24.dp)
            .navigationBarsPadding()
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(sectionGap)
    ) {
        if (showBack) {
            IconButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp)) {
                Icon(LucideIcons.ArrowLeft, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
            }
        } else {
            // Same height as the button row so the layout doesn't shift.
            Spacer(Modifier.height(48.dp))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.klie_logo_trimmed),
                contentDescription = "Klie Logo",
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .width(170.dp)
                    .height(65.dp)
            )
        }
            if (mode == "signup") {
                RotatingHeadline(fontSize = titleSize)
            } else {
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn(animationSpec = tween(800))
                ) {
                    Text(
                        LoginPhrases[loginIdx % LoginPhrases.size],
                        color = MaterialTheme.colorScheme.onBackground, fontSize = titleSize, fontWeight = FontWeight.Black
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    AuthFieldLabel("Email")
                    OutlinedTextField(
                        value = email, onValueChange = { email = it },
                        placeholder = { Text("name@example.com", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f)) },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = RoundedCornerShape(14.dp),
                        colors = authFieldColors(), modifier = Modifier.fillMaxWidth()
                    )
                }
                Column {
                    AuthFieldLabel("Password")
                    Spacer(Modifier.height(7.dp))
                    OutlinedTextField(
                        value = password,
                        // Passwords never accept whitespace (typing or paste).
                        onValueChange = { password = it.filterNot { ch -> ch.isWhitespace() } },
                        placeholder = { Text("••••••••", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f)) },
                        singleLine = true, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(14.dp),
                        colors = authFieldColors(),
                        modifier = Modifier.fillMaxWidth().onFocusChanged {
                            passwordFocused = it.isFocused
                        }
                    )
                    // Strength meter: appears while typing, collapses when the
                    // field loses focus so the form returns to its old position.
                    // No spacedBy here: the collapsed AnimatedVisibility must
                    // leave zero extra gap above the next field.
                    AnimatedVisibility(
                        // Signup only: the login password field stays clean.
                        visible = mode == "signup" && passwordFocused && password.isNotEmpty(),
                        enter = fadeIn(tween(160)) +
                            expandVertically(tween(220), expandFrom = Alignment.Top),
                        exit = fadeOut(tween(140)) +
                            shrinkVertically(tween(200), shrinkTowards = Alignment.Top)
                    ) {
                        PasswordStrength(password)
                    }
                }
                if (mode == "signup") {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        AuthFieldLabel("Promo code (optional)")
                        OutlinedTextField(
                            value = referredBy, onValueChange = { referredBy = it },
                            placeholder = { Text("KLIE-XXXXXX", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f), fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = authFieldColors(), modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                if (error.isNotEmpty()) {
                    Text(error, color = KlieColors.Red, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            var isOver18 by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier.fillMaxWidth().clickable { isOver18 = !isOver18 },
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.material3.Checkbox(
                    checked = isOver18,
                    onCheckedChange = { isOver18 = it }
                )
                Text(
                    "I confirm I am 18 years old or older",
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                    fontSize = 12.sp
                )
            }
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = ::submit,
                enabled = !busy && isOver18,
                modifier = Modifier.fillMaxWidth().height(ctaH),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onBackground, contentColor = MaterialTheme.colorScheme.background)
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.Black)
                } else {
                    Text(
                        if (mode == "login") "Log In" else "Sign Up",
                        fontWeight = FontWeight.Black, fontSize = 14.sp
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (mode == "signup") "Already have an account?" else "Need an account?",
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f), fontSize = 12.sp
                )
                Spacer(Modifier.width(6.dp))
                TextButton(onClick = { mode = if (mode == "signup") "login" else "signup" }) {
                    Text(if (mode == "signup") "Log In" else "Sign Up", color = MaterialTheme.colorScheme.onBackground, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(1.dp).background(MaterialTheme.colorScheme.outline))
                Text("or continue with", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f), fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp))
                Box(Modifier.weight(1f).height(1.dp).background(MaterialTheme.colorScheme.outline))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SocialCircleButton(
                    background = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    diameter = circle,
                    onClick = { social("google") },
                    contentDescription = "Continue with Google"
                ) {
                    Image(
                        painter = painterResource(R.drawable.google_thesvg),
                        contentDescription = null,
                        modifier = Modifier.size(32.dp)
                    )
                }
                SocialCircleButton(
                    background = Color(0xFF5865F2),
                    diameter = circle,
                    onClick = { social("discord") },
                    contentDescription = "Continue with Discord"
                ) {
                    Icon(
                        BrandIcons.Discord, contentDescription = null,
                        tint = Color.White, modifier = Modifier.size(width = 32.dp, height = 25.dp)
                    )
                }
                SocialCircleButton(
                    background = Color(0xFF24292F),
                    diameter = circle,
                    onClick = { social("github") },
                    contentDescription = "Continue with GitHub"
                ) {
                    Icon(
                        BrandIcons.Github, contentDescription = null,
                        tint = Color.White, modifier = Modifier.size(30.dp)
                    )
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun SocialCircleButton(
    background: Color,
    border: androidx.compose.foundation.BorderStroke? = null,
    diameter: Dp = 64.dp,
    onClick: () -> Unit,
    contentDescription: String,
    content: @Composable () -> Unit
) {
    var mod = Modifier.size(diameter).clip(CircleShape).background(background)
    if (border != null) {
        mod = mod.then(Modifier.border(border, CircleShape))
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = mod.clickable(onClickLabel = contentDescription, onClick = onClick)
    ) {
        content()
    }
}

@Composable
private fun authFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MaterialTheme.colorScheme.onBackground,
    unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
    focusedBorderColor = MaterialTheme.colorScheme.outline,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
)

@Composable
private fun AuthFieldLabel(text: String) {
    Text(
        text.uppercase(),
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
        fontSize = 10.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = 0.8.sp
    )
}

private fun passwordScore(password: String): Int {
    if (password.isEmpty()) return 0
    var score = 0
    if (password.length >= 8) score++
    if (password.length >= 12) score++
    if (password.any { it.isUpperCase() } && password.any { it.isLowerCase() }) score++
    if (password.any { it.isDigit() }) score++
    if (password.any { !it.isLetterOrDigit() }) score++
    return score.coerceAtMost(4)
}

@Composable
private fun PasswordStrength(password: String) {
    val score = passwordScore(password)
    val onBg = MaterialTheme.colorScheme.onBackground
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val color = when (score) {
        1 -> if (isLight) Color(0xFFDC2626) else KlieColors.Red
        2 -> if (isLight) Color(0xFFD97706) else KlieColors.Amber
        else -> if (isLight) Color(0xFF059669) else KlieColors.Green
    }
    val label = when (score) {
        1 -> "Weak"
        2 -> "Fair"
        3 -> "Good"
        4 -> "Strong enough"
        else -> ""
    }
    val hint = when (score) {
        4 -> "You're good to go."
        3 -> "Add a symbol to make it stronger."
        2 -> "Mix uppercase, numbers and symbols."
        else -> "Use 8+ characters, numbers and symbols."
    }
    Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(4) { i ->
                Box(
                    Modifier.weight(1f).height(4.dp).clip(CircleShape)
                        .background(if (i < score) color else onBg.copy(alpha = 0.12f))
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = color, fontSize = 11.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(8.dp))
            Text(
                hint,
                color = onBg.copy(alpha = 0.55f),
                fontSize = 10.5.sp,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private val SignupPhrases = listOf(
    "Ready to Start?",
    "The Limit? Your Imagination",
    "Made for you"
)
private val LoginPhrases = listOf(
    "Happy to see you",
    "Welcome to Klie",
    "Comeback?"
)

// Signup headline: rotates forever — 5s hold, 2s blur-vaporize out,
// 2s unblur-in for the next phrase.
@Composable
private fun RotatingHeadline(fontSize: TextUnit) {
    var idx by remember { mutableStateOf(0) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            visible = true
            delay(2000 + 5000) // unblur + 5s hold
            visible = false
            delay(2000) // vaporize out
            idx = (idx + 1) % SignupPhrases.size
        }
    }
    // 0 = sharp, 1 = fully vaporized. Animates both ways on the same flag.
    val vapor by animateFloatAsState(
        targetValue = if (visible) 0f else 1f,
        animationSpec = tween(2000), label = "vapor"
    )
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(2000)),
        exit = fadeOut(animationSpec = tween(2000))
    ) {
        Text(
            SignupPhrases[idx],
            color = MaterialTheme.colorScheme.onBackground, fontSize = fontSize, fontWeight = FontWeight.Black,
            // Bleed room so the blur isn't cut at the glyph edges: symmetric
            // padding for the blur to dissolve into, shifted back so the text
            // stays aligned with the fields below.
            modifier = Modifier.offset(x = (-16).dp)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .blur((vapor * 12).dp)
        )
    }
}

// MARK: Verify — 6-digit code after signup
@Composable
private fun VerifyCodeScreen(email: String, onBack: () -> Unit, onVerified: () -> Unit) {
    val boxes = remember { List(6) { mutableStateOf("") } }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun code() = boxes.joinToString("") { it.value }
    fun submit() {
        if (busy || code().length != 6) return
        busy = true
        error = ""
        scope.launch {
            try {
                SessionManager.verifyCode(email, code())
                onVerified()
            } catch (e: Exception) {
                error = e.message ?: "Invalid code. Try again."
            } finally {
                busy = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack) {
                Icon(LucideIcons.ArrowLeft, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
            }
        }
        Spacer(Modifier.height(24.dp))
        Image(
            painter = painterResource(R.drawable.klie_logo_white),
            contentDescription = "Klie",
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
            modifier = Modifier.height(28.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text("Check your inbox", color = MaterialTheme.colorScheme.onBackground, fontSize = 22.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(6.dp))
        Text(
            "We sent a 6-digit code to $email",
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f), fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            boxes.forEachIndexed { i, state ->
                OutlinedTextField(
                    value = state.value,
                    onValueChange = { v ->
                        val digit = v.filter { it.isDigit() }.takeLast(1)
                        state.value = digit
                        if (digit.isNotEmpty() && code().length == 6) submit()
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    colors = authFieldColors(),
                    modifier = Modifier.width(48.dp)
                )
                @Suppress("UNUSED_EXPRESSION") i
            }
        }
        if (error.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(error, color = KlieColors.Red, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = ::submit,
            enabled = !busy && code().length == 6,
            modifier = Modifier.fillMaxWidth(0.9f),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onBackground, contentColor = MaterialTheme.colorScheme.background)
        ) {
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
            } else {
                Text("Verify", fontWeight = FontWeight.Black, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = {
            scope.launch {
                try {
                    SessionManager.resendVerification(email)
                } catch (e: Exception) {
                    error = e.message ?: "Could not resend code."
                }
            }
        }) {
            Text("Resend code", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f), fontSize = 12.sp)
        }
    }
}
