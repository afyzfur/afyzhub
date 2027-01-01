package com.afyzfur.afyzhub

import android.app.UiModeManager
import android.content.res.Configuration
import android.graphics.Color
import android.util.TypedValue
import androidx.test.platform.app.InstrumentationRegistry
import com.afyzhub.chat.R
import com.afyzfur.afyzhub.data.settings.ColorMode
import com.afyzfur.afyzhub.ui.theme.StartupAppearance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import com.afyzfur.afyzhub.ui.theme.ThemePalette
import com.afyzfur.afyzhub.ui.theme.blackPages
import androidx.compose.ui.graphics.luminance
import org.junit.Test

class StartupThemeTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun contextFor(night: Boolean) = context.createConfigurationContext(
        Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
    )

    @Test fun darkStartingAndPostSplashWindowsNeverResolveToWhite() {
        val dark = contextFor(true)
        assertEquals(Color.BLACK, dark.getColor(R.color.splash_background))
        val theme = dark.resources.newTheme().apply { applyStyle(R.style.Theme_AfyzHub_Starting, true) }
        val value = TypedValue()
        assertTrue(theme.resolveAttribute(androidx.core.splashscreen.R.attr.windowSplashScreenBackground, value, true))
        assertEquals(Color.BLACK, value.data)
        val post = dark.resources.newTheme().apply { applyStyle(R.style.Theme_AfyzHub, true) }
        assertTrue(post.resolveAttribute(android.R.attr.windowBackground, value, true))
        assertEquals(Color.BLACK, value.data)
    }

    @Test fun darkPagesKeepLayeredReadableSurfacesAcrossPalettes() {
        val palettes = ThemePalette.entries.map { it.dark() }.toMutableList()
        if (android.os.Build.VERSION.SDK_INT >= 31) palettes += androidx.compose.material3.dynamicDarkColorScheme(context)
        palettes.forEach { palette ->
            val colors = palette.blackPages()
            assertEquals(palette.primary, colors.primary)
            assertEquals(androidx.compose.ui.graphics.Color.Black, colors.surfaceContainer)
            assertEquals(colors.surfaceContainer, colors.surface)
            val card = colors.surfaceContainerLowest.luminance()
            val field = colors.surfaceContainerHigh.luminance()
            assertTrue(card > 0f && card < field && field < colors.surfaceContainerHighest.luminance())
            assertTrue((colors.onSurfaceVariant.luminance() + 0.05f) / (field + 0.05f) >= 4.5f)
        }
        ThemePalette.entries.forEach {
            val colors = it.light()
            assertTrue((colors.surfaceContainerHigh.luminance() + 0.05f) / (colors.onSurface.luminance() + 0.05f) >= 4.5f)
        }
    }

    @Test fun lightLaunchKeepsWarmBrandBackground() {
        assertEquals(Color.rgb(253, 247, 234), contextFor(false).getColor(R.color.splash_background))
    }

    @Test fun forcedDarkThemeStaysDarkWithLightSystem() {
        val light = contextFor(false)
        val theme = light.resources.newTheme().apply { applyStyle(R.style.Theme_AfyzHub_Starting_Dark, true) }
        val value = TypedValue()
        assertTrue(theme.resolveAttribute(androidx.core.splashscreen.R.attr.windowSplashScreenBackground, value, true))
        assertEquals(Color.BLACK, value.data)
    }

    @Test fun applicationOverridesDoNotRequestGlobalNightMode() {
        assertEquals(UiModeManager.MODE_NIGHT_YES, StartupAppearance.platformMode(ColorMode.DARK))
        assertEquals(UiModeManager.MODE_NIGHT_NO, StartupAppearance.platformMode(ColorMode.LIGHT))
        assertEquals(UiModeManager.MODE_NIGHT_AUTO, StartupAppearance.platformMode(ColorMode.SYSTEM))
    }

    @Test fun launcherActivityUsesStartingTheme() {
        val activity = context.packageManager.getActivityInfo(android.content.ComponentName(context, MainActivity::class.java), 0)
        assertEquals(R.style.Theme_AfyzHub_Starting, activity.themeResource)
    }
}
