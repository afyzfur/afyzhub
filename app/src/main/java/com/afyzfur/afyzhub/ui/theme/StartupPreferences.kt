package com.afyzfur.afyzhub.ui.theme

import com.afyzfur.afyzhub.data.settings.UiPreferences
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Await disk, not stateIn's synthetic default; bound failure without swallowing cancellation. */
internal suspend fun Flow<UiPreferences>.awaitStartupPreferences(
    fallback: UiPreferences,
    timeoutMillis: Long = 3_000L
): UiPreferences = try {
    withTimeoutOrNull(timeoutMillis) { first() } ?: fallback
} catch (_: IOException) {
    fallback
}
