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

    @Test fun familiesRenderDistinctSymbolsAndUnknownNamesKeepTheBoldInitial() {
        val columns = 10
        val names = ModelIconKind.entries.map { it.names.first() } +
            listOf("Tongyi-MAI/Z-Image-Turbo", "Z", "custom", "c-local")
        compose.setContent {
            Column {
                for (dark in listOf(false, true)) {
                    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                        Column(Modifier.background(MaterialTheme.colorScheme.surface).testTag("marks-$dark")) {
                            for (group in names.chunked(columns)) {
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
            val side = pixels.width / columns
            val background = pixels[pixels.width - 1, pixels.height - 1].toArgb()
            val tiles = names.indices.map { index ->
                val tile = IntArray(side * side) { i ->
                    pixels[index % columns * side + i % side, index / columns * side + i / side].toArgb()
                }
                assertTrue(names[index], tile.any { it != background })
                tile.contentHashCode()
            }
            val families = ModelIconKind.entries.size
            assertEquals(tiles[families + 1], tiles[families])
            assertEquals(tiles.last(), tiles[tiles.lastIndex - 1])
            assertEquals(families + 2, tiles.distinct().size)
        }
    }

    @Test fun everyKnownFamilyHasLocalLightAndDarkResources() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val assets = context.assets
        val paths = ModelIconKind.entries.map { it.logoAsset }
        assertEquals(paths.size, paths.distinct().size)
        assertEquals(paths.toSet(), assets.list("model-logos").orEmpty().map { "model-logos/$it" }.toSet())
        for (kind in ModelIconKind.entries) {
            val source = assets.open(kind.logoAsset).bufferedReader().use { it.readText() }
            assertTrue(kind.name, source.contains("<svg"))
            val light = kind.logoBitmap(assets, 48, android.graphics.Color.BLACK)
            val dark = kind.logoBitmap(assets, 48, android.graphics.Color.WHITE)
            assertNotNull("$kind light SVG missing", light)
            assertNotNull("$kind dark SVG missing", dark)
            assertEquals(kind.name, source.contains("currentColor"), !requireNotNull(light).sameAs(requireNotNull(dark)))
        }
    }
}
