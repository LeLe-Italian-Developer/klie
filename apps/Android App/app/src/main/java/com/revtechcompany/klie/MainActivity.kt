package com.revtechcompany.klie

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import coil.Coil
import coil.ImageLoader
import com.revtechcompany.klie.data.LiteRtEngine
import com.revtechcompany.klie.data.LlamaEngine
import com.revtechcompany.klie.data.SessionManager
import com.revtechcompany.klie.ui.App
import com.revtechcompany.klie.ui.theme.KlieTheme
import com.revtechcompany.klie.ui.theme.ThemeMode

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // BlueStacks & emulator safety: hardware bitmaps render black / corrupt
        // textures on translated GLES surfaces. Force software bitmaps globally.
        val imageLoader = ImageLoader.Builder(this)
            .allowHardware(false)
            .crossfade(true)
            .build()
        Coil.setImageLoader(imageLoader)

        LiteRtEngine.init(this)
        LlamaEngine.init(this)
        setContent {
            val ctx = LocalContext.current
            val themeMode by SessionManager.themeMode.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val dark = when (themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> systemDark
            }
            // Ensure the store exists early so the saved override loads
            // even before login (Onboarding must follow OS/override too).
            LaunchedEffect(ctx) {
                SessionManager.ensureStore(ctx.applicationContext)
                SessionManager.loadThemeMode()
            }
            // Keep status/navigation icon contrast correct in both schemes.
            LaunchedEffect(dark) {
                WindowCompat.getInsetsController(window, window.decorView)
                    ?.let {
                        it.isAppearanceLightStatusBars = !dark
                        it.isAppearanceLightNavigationBars = !dark
                    }
            }
            KlieTheme(themeMode = themeMode, systemDark = systemDark) {
                App()
            }
        }
    }
}
