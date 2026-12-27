package com.afyzfur.afyzhub.ui.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ModelIconRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun familiesRenderDistinctSymbolsAndUnknownNamesKeepTheOrbit() {
        val names = ModelIconKind.entries.map { it.names.first() } + listOf("custom", "c-local")
        compose.setContent {
            Column {
                for (dark in listOf(false, true)) {
                    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                        Column(Modifier.background(MaterialTheme.colorScheme.surface).testTag("marks-$dark")) {
                            for (group in names.chunked(6)) {
                                Row {
                                    for (name in group) ModelIcon(name, size = 20.dp, bare = true)
                                }
                            }
                        }
                    }
                }
            }
        }
        for (dark in listOf(false, true)) {
            val pixels = compose.onNodeWithTag("marks-$dark").captureToImage().toPixelMap()
            val side = pixels.width / 6
            val background = pixels[0, 0].toArgb()
            val tiles = names.indices.map { index ->
                val tile = IntArray(side * side) { i ->
                    pixels[index % 6 * side + i % side, index / 6 * side + i / side].toArgb()
                }
                assertTrue(names[index], tile.any { it != background })
                tile.contentHashCode()
            }
            assertEquals(tiles.last(), tiles[tiles.lastIndex - 1])
            assertEquals(ModelIconKind.entries.size + 1, tiles.distinct().size)
        }
    }

    @Test fun everyKnownFamilyHasLocalLightAndDarkResources() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (kind in ModelIconKind.entries) {
            val light = kind.logoResource(dark = false)
            val dark = kind.logoResource(dark = true)
            assertTrue("$kind light resource missing", light != 0)
            assertTrue("$kind dark resource missing", dark != 0)
            assertNotNull("$kind light drawable missing", context.getDrawable(light))
            assertNotNull("$kind dark drawable missing", context.getDrawable(dark))
        }
    }
}
