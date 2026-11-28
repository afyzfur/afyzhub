package com.afyzfur.afyzhub.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import com.afyzfur.afyzhub.data.settings.ColorMode

/** Only the color-mode id is mirrored; DataStore remains the authoritative preference. */
internal object StartupAppearance {
    private const val FILE = "startup_appearance"
    private const val KEY = "color_mode"

    fun cachedMode(context: Context): ColorMode =
        ColorMode.fromId(context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null))

    fun remember(context: Context, mode: ColorMode) {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (prefs.getString(KEY, null) != mode.id) prefs.edit().putString(KEY, mode.id).apply()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(UiModeManager::class.java)
            val targetMode = platformMode(mode)
            if (manager.applicationNightMode != targetMode) manager.setApplicationNightMode(targetMode)
        }
    }

    fun platformMode(mode: ColorMode): Int = when (mode) {
        ColorMode.DARK -> UiModeManager.MODE_NIGHT_YES
        ColorMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
        ColorMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
    }
}
