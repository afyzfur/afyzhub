package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.data.settings.ColorMode
import com.afyzfur.afyzhub.data.settings.UiPreferences
import com.afyzfur.afyzhub.ui.theme.awaitStartupPreferences
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class StartupPreferencesTest {
    private val dark = UiPreferences(colorMode = ColorMode.DARK)
    private val fallback = UiPreferences(colorMode = ColorMode.SYSTEM)

    @Test fun waitsForActualPersistedDarkAppearance() = runTest {
        val source = flow { delay(150); emit(dark) }
        assertEquals(dark, source.awaitStartupPreferences(fallback))
    }

    @Test fun stalledStorageUsesBoundedFallback() = runTest {
        val source = flow<UiPreferences> { awaitCancellation() }
        assertEquals(fallback, source.awaitStartupPreferences(fallback, timeoutMillis = 200))
    }

    @Test fun unreadableStorageUsesFallback() = runTest {
        val source = flow<UiPreferences> { throw IOException("read failed") }
        assertEquals(fallback, source.awaitStartupPreferences(fallback))
    }

    @Test fun lifecycleCancellationIsNotSwallowed() = runTest {
        val source = flow<UiPreferences> { throw CancellationException("destroyed") }
        try {
            source.awaitStartupPreferences(fallback)
            fail("Cancellation must propagate")
        } catch (_: CancellationException) {
            // Expected: do not show a stale Activity after its lifecycle ends.
        }
    }
}
