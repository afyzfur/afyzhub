// SPDX-FileCopyrightText: 2026 afyzfur
// SPDX-License-Identifier: AGPL-3.0-only
// AfyzHub — https://github.com/afyzfur/afyzhub

package com.afyzfur.afyzhub

import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import com.afyzfur.afyzhub.ui.theme.StartupLoadingView
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.animation.PathInterpolator
// Display modes are read from the Activity display
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import kotlinx.coroutines.flow.catch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.afyzfur.afyzhub.data.settings.ColorMode
import com.afyzfur.afyzhub.data.settings.SettingsRepository
import com.afyzfur.afyzhub.ui.navigation.NavGraph
import com.afyzfur.afyzhub.ui.theme.AfyzHubTheme
import com.afyzfur.afyzhub.ui.theme.LookTheme
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.afyzfur.afyzhub.data.settings.UiPreferences
import com.afyzfur.afyzhub.ui.theme.StartupAppearance
import com.afyzfur.afyzhub.ui.theme.awaitStartupPreferences
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    @Volatile private var startupPreferencesReady = false
    private var startupPreferences by mutableStateOf<UiPreferences?>(null)
    private var startupReveal by mutableStateOf(0f)
    private var startupAnimator: ValueAnimator? = null
    private var startupLoading: StartupLoadingView? = null
    private var systemSplashExited = false
    private var recreatingStartup = false
    internal val startupTransitionFinished: Boolean
        get() = startupReveal == 1f && startupAnimator?.isRunning != true && startupLoading == null

    override fun onDestroy() {
        // Cancellation must also remove the overlay and release the content layer.
        startupAnimator?.cancel()
        startupAnimator = null
        removeStartupLoading()
        super.onDestroy()
    }

    /**
     * Eager stateIn still starts with defaults. Startup reads the first persisted emission
     * before composing the themed content, rather than mistaking defaults for loaded settings.
     */
    private val settingsRepository: SettingsRepository by inject()

    private val memoryRepository: com.afyzfur.afyzhub.data.memory.MemoryRepository by inject()

    override fun onStart() {
        super.onStart()
        // Only new messages are sent, so frequent foreground checks cost nothing without new chats.
        memoryRepository.onTrigger(com.afyzfur.afyzhub.domain.model.MemoryTrigger.APP_OPEN)
    }

    override fun onResume() {
        super.onResume()
        requestHighestRefreshRate()
    }

    /**
     * 请求当前分辨率下屏幕支持的最高刷新率。省电模式、温控等系统限制仍会生效，
     * 动画按实际帧时间推进，在被限制为 60Hz 时时长不变。
     */
    @Suppress("DEPRECATION")
    private fun requestHighestRefreshRate() {
        val display = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else windowManager.defaultDisplay) ?: return
        val toSpec = { mode: android.view.Display.Mode ->
            com.afyzfur.afyzhub.util.DisplayModeSpec(mode.modeId, mode.physicalWidth, mode.physicalHeight, mode.refreshRate)
        }
        val best = com.afyzfur.afyzhub.util.highestRefreshMode(toSpec(display.mode), display.supportedModes.map(toSpec)) ?: return
        val attributes = window.attributes
        if (attributes.preferredDisplayModeId == best.id) return
        window.attributes = attributes.apply {
            preferredDisplayModeId = best.id
            preferredRefreshRate = best.refreshRate
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            when (StartupAppearance.cachedMode(this)) {
                ColorMode.DARK -> setTheme(com.afyzhub.chat.R.style.Theme_AfyzHub_Starting_Dark)
                ColorMode.LIGHT -> setTheme(com.afyzhub.chat.R.style.Theme_AfyzHub_Starting_Light)
                ColorMode.SYSTEM -> Unit
            }
        }
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        recreatingStartup = savedInstanceState != null
        startupReveal = if (recreatingStartup) 1f else 0f
        startupLoading = StartupLoadingView(this)
        // The native overlay can draw immediately, including while DataStore is still loading.
        splashScreen.setKeepOnScreenCondition {
            !systemSplashExited && (startupLoading?.isLaidOut != true || (recreatingStartup && !startupPreferencesReady))
        }
        splashScreen.setOnExitAnimationListener { provider ->
            runCatching { provider.iconView }.getOrNull()?.let { icon ->
                startupLoading?.alignIconWith(icon)
            }
            systemSplashExited = true
            provider.remove()
            revealStartupContent()
        }
        lifecycleScope.launch {
            // A damaged/unavailable preferences file must never leave the splash stuck forever.
            startupPreferences = settingsRepository.uiPreferencesFlow.awaitStartupPreferences(
                UiPreferences(colorMode = StartupAppearance.cachedMode(this@MainActivity))
            )
        }
        enableEdgeToEdge()
        requestHighestRefreshRate()
        setContent {
            val initialPrefs = startupPreferences ?: return@setContent
            val appearanceFlow = remember(initialPrefs) {
                settingsRepository.uiPreferencesFlow.catch { error ->
                    if (error is java.io.IOException) emit(initialPrefs) else throw error
                }
            }
            val prefs by appearanceFlow.collectAsState(initial = initialPrefs)
            // Release the pre-draw gate only after the persisted theme has been composed.
            SideEffect {
                startupPreferencesReady = true
                startupLoading?.postOnAnimation { revealStartupContent() }
            }

            val darkTheme = when (prefs.colorMode) {
                ColorMode.SYSTEM -> isSystemInDarkTheme()
                ColorMode.LIGHT -> false
                ColorMode.DARK -> true
            }

            AfyzHubTheme(
                darkTheme = darkTheme,
                dynamicColor = prefs.dynamicColor,
                palette = prefs.palette
            ) {
                LookTheme(prefs.look.copy(dark = darkTheme)) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    val entranceOffset = with(LocalDensity.current) { 8.dp.toPx() }
                    androidx.compose.foundation.layout.Column(
                        Modifier.fillMaxSize().graphicsLayer {
                            alpha = startupReveal
                            translationY = (1f - startupReveal) * entranceOffset
                        }
                    ) {
                        val unavailable by settingsRepository.credentialsUnavailable.collectAsState()
                        if (unavailable) {
                            androidx.compose.material3.Text(
                                androidx.compose.ui.res.stringResource(com.afyzhub.chat.R.string.credential_recovery_message),
                                modifier = Modifier.padding(16.dp).statusBarsPadding(),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { NavGraph() }
                    }
                    }
                }
            }
        }
        startupLoading?.let { loading ->
            addContentView(loading, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
    }

    private fun removeStartupLoading() {
        startupLoading?.let { loading ->
            loading.stopLoading()
            (loading.parent as? ViewGroup)?.removeView(loading)
        }
        startupLoading = null
    }

    private fun revealStartupContent() {
        if (!startupPreferencesReady || startupAnimator != null || startupLoading == null) return
        if (recreatingStartup) {
            // Android may not dispatch a system-splash exit callback for Activity recreation.
            // Release the recreated content directly after its persisted theme is composed.
            systemSplashExited = true
            startupReveal = 1f
            removeStartupLoading()
            return
        }
        if (!systemSplashExited) return
        // No minimum display time: finish as soon as the actual first themed content is ready.
        startupAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 360L
            interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
            addUpdateListener { animation ->
                val progress = animation.animatedValue as Float
                startupLoading?.alpha = 1f - progress
                startupReveal = progress
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    startupReveal = 1f
                    removeStartupLoading()
                    startupAnimator = null
                }
            })
            start()
        }
    }
}
