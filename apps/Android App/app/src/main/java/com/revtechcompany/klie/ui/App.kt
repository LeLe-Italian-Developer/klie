package com.revtechcompany.klie.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.revtechcompany.klie.data.SessionManager

private val Tabs = listOf(
    GlassTabItem("home", "Home", LucideIcons.Home),
    GlassTabItem("chat", "Chat", LucideIcons.MessageSquare),
    GlassTabItem("create", "Create", LucideIcons.Sparkles),
    GlassTabItem("me", "Me", LucideIcons.User)
)

// CONTRACT with MainActivity: @Composable fun App()
@Composable
fun App() {
    val loggedIn by SessionManager.loggedIn.collectAsState()
    val ctx = LocalContext.current
    LaunchedEffect(ctx) {
        SessionManager.ensureStore(ctx.applicationContext)
        SessionManager.restore()
    }

    // Lock overlay: when the app goes to background, obscure content
    // (mirrors Swift ResignBlurGuard; MainActivity already sets FLAG_SECURE).
    var obscured by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> obscured = true
                Lifecycle.Event.ON_START -> obscured = false
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    var splashDone by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (!splashDone) {
            SplashScreen(onFinished = { splashDone = true })
        } else if (!loggedIn) {
            Onboarding()
        } else {
            val nav = rememberNavController()
            // Hoisted so Home can hand a character to Chat without state loss.
            val chatVm: ChatViewModel = viewModel()
            val backStack by nav.currentBackStackEntryAsState()
            val current = backStack?.destination?.route
            val chatState by chatVm.ui.collectAsState()

            fun tabIndex(route: String?): Int = when (route) {
                "home" -> 0
                "chat" -> 1
                "create" -> 2
                "me" -> 3
                else -> -1
            }

            fun tabTransitionDuration(fromRoute: String?, toRoute: String?): Int {
                val fromIdx = tabIndex(fromRoute)
                val toIdx = tabIndex(toRoute)
                val dist = if (fromIdx >= 0 && toIdx >= 0) kotlin.math.abs(toIdx - fromIdx) else 1
                return when (dist) {
                    1 -> 380
                    2 -> 300
                    else -> 220
                }
            }

            Box(Modifier.fillMaxSize()) {
                NavHost(
                    navController = nav,
                    startDestination = "home",
                    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                    enterTransition = {
                        val fromIdx = tabIndex(initialState.destination.route)
                        val toIdx = tabIndex(targetState.destination.route)
                        val direction = if (toIdx >= fromIdx) AnimatedContentTransitionScope.SlideDirection.Left
                                        else AnimatedContentTransitionScope.SlideDirection.Right
                        val duration = tabTransitionDuration(initialState.destination.route, targetState.destination.route)
                        slideIntoContainer(towards = direction, animationSpec = tween(duration))
                    },
                    exitTransition = {
                        val fromIdx = tabIndex(initialState.destination.route)
                        val toIdx = tabIndex(targetState.destination.route)
                        val direction = if (toIdx >= fromIdx) AnimatedContentTransitionScope.SlideDirection.Left
                                        else AnimatedContentTransitionScope.SlideDirection.Right
                        val duration = tabTransitionDuration(initialState.destination.route, targetState.destination.route)
                        slideOutOfContainer(towards = direction, animationSpec = tween(duration))
                    }
                ) {
                    composable("home") {
                        HomeScreen(onOpenChat = { char ->
                            chatVm.selectCharacter(char, fromHome = true)
                            nav.navigate("chat") {
                                popUpTo(nav.graph.startDestinationId) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        })
                    }
                    composable("chat") {
                        ChatScreen(
                            vm = chatVm,
                            onGoHome = {
                                nav.navigate("home") {
                                    popUpTo(nav.graph.startDestinationId) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        )
                    }
                    composable("create") {
                        CreatorWizard(onDone = {
                            nav.navigate("chat") {
                                popUpTo(nav.graph.startDestinationId) { saveState = true }
                                launchSingleTop = true
                            }
                        })
                    }
                    composable("me") {
                        MeScreen(
                            onOpenChat = {
                                nav.navigate("chat") {
                                    popUpTo(nav.graph.startDestinationId) { saveState = true }
                                    launchSingleTop = true
                                }
                            },
                            onNavigateHome = {
                                nav.navigate("home") {
                                    popUpTo(nav.graph.startDestinationId) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        )
                    }
                }

                // Floating glass navigation bar directly overlaid on content (no Scaffold background band)
                if (!(current == "chat" && chatState.openThreadId != null)) {
                    GlassTabBar(
                        items = Tabs,
                        currentRoute = current,
                        onSelect = { route ->
                            nav.navigate(route) {
                                popUpTo(nav.graph.startDestinationId) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
        if (obscured) {
            Box(Modifier.fillMaxSize().background(Color.Black))
        }
    }
}
