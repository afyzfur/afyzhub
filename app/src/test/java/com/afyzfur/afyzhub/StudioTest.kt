package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.ui.theme.*
import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.util.zip.*

class StudioTest {
    @Test fun palettesAndSchema() {
        assertEquals(30,ThemePalette.entries.size)
        assertEquals(12,builtInPlans.size)
        assertEquals(fields.size,schema.size)
        for(plan in builtInPlans.values) for((k,v) in plan) assertTrue("$k=$v",schema.getValue(k).accepts(v))
        assertEquals(Color.Red,hexColor("#FF0000"))
        assertEquals(Color.Red,hexColor("#FFFF0000"))
        assertNull(hexColor("#777"))
        assertTrue(contrast(Color.Gray,Color.Gray)<4.5f)
        assertTrue(contrast(Color.White,Color.Black)>7f)
    }
    @Test fun sparseChangesPersistIndependently() {
        val state=Studio().change(1L,mapOf("aiSize" to "23","dark.wall" to "private1"))
            .change(2L,mapOf("dark.wall" to "private2"))
            .change(null,mapOf("aiSize" to "18","dark.wall" to "global","userSize" to "19","light.palette" to "mint","dark.palette" to "ink"))
        val loaded=readStudio(state.encode())
        val prefs=UiPreferences().withStudio(loaded)
        assertEquals(2,loaded.overrides(1L).size)
        assertEquals(23,prefs.resolve(1L,true).look.n("aiSize"))
        assertEquals(19,prefs.resolve(1L,true).look.n("userSize"))
        assertEquals(18,prefs.resolve(2L,true).look.n("aiSize"))
        assertEquals("private2",prefs.resolve(2L,true).chatAppearance.backgroundPath)
        assertEquals("global",prefs.resolve(null,true).chatAppearance.backgroundPath)
        assertEquals(ThemePalette.MINT,prefs.resolve(null,false).palette)
        assertEquals(ThemePalette.INK,prefs.resolve(null,true).palette)
        val reset=loaded.change(1L,remove=setOf("aiSize"))
        assertEquals(18,UiPreferences().withStudio(reset).resolve(1L,true).look.n("aiSize"))
        assertFalse(reset.change(1L,remove=schema.keys).sessions.containsKey(1L))
        assertTrue(reset.uses("private2"))
    }
    @Test fun packageOnlyCarriesWhitelistedAppearance() {
        val root=java.nio.file.Files.createTempDirectory("theme-test").toFile()
        try {
            val state=Studio(global=defaults+mapOf("aiSize" to "22","light.wall" to "/private/avatar.jpg","font" to "/private/secret.ttf","apiKey" to "secret-value"),sessions=mapOf(111111L to mapOf("userSize" to "28")))
            val output=ByteArrayOutputStream()
            ThemeArchive.write(root,output,"demo",state.global)
            ZipInputStream(output.toByteArray().inputStream()).use { zip ->
                assertEquals("theme.json",zip.nextEntry.name)
                val json=zip.readBytes().decodeToString()
                for(key in listOf("private","secret","apiKey","111111")) assertFalse(key in json)
                assertNull(zip.nextEntry)
            }
            val candidate=ThemeArchive.read(root,output.toByteArray().inputStream())
            assertEquals("22",candidate.values["aiSize"])
            assertFalse("font" in candidate.values)
            assertEquals(2,candidate.missing.size)
            val broken=ByteArrayOutputStream()
            ZipOutputStream(broken).use { it.putNextEntry(ZipEntry("../evil")); it.write(1) }
            assertTrue(runCatching { ThemeArchive.read(root,broken.toByteArray().inputStream()) }.isFailure)
            assertTrue(runCatching { ThemeArchive.read(root,output.toByteArray().copyOf(32).inputStream()) }.isFailure)
            assertEquals(1,root.listFiles()?.size)
        } finally { root.deleteRecursively() }
    }
}
