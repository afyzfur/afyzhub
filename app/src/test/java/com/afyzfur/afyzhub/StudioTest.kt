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
        assertEquals("28",defaults["expanded"])
        val old=defaults.filterKeys { !it.contains("translation") } + ("expanded" to "70")
        assertEquals("28",readStudio(Studio(global=old).encode()).global["expanded"])
        assertEquals("70",readStudio(Studio(global=mapOf("expanded" to "70")).encode()).global["expanded"])
        assertTrue(schema.getValue("expanded").accepts("20"))
        for(palette in ThemePalette.entries) for(s in listOf(palette.light(),palette.dark())) {
            for((ink,bg) in listOf(s.onSurface to s.surfaceContainer,s.onSurfaceVariant to s.surfaceContainerLowest,
                s.onPrimary to s.primary,s.onPrimaryContainer to s.primaryContainer,s.onSecondaryContainer to s.secondaryContainer)) {
                assertTrue("${palette.id} $ink on $bg",contrast(ink,bg)>=4.5f)
            }
        }
        for(plan in builtInPlans.values) for(dark in listOf(true,false)) {
            val look=UiPreferences().resolve(null,dark,plan).look
            assertEquals(plan.getValue(look.side+"palette"),look.palette.id)
            assertEquals(28,look.n("expanded"))
        }
        assertEquals(Color.Red,hexColor("#FF0000"))
        assertEquals(Color.Red,hexColor("#FFFF0000"))
        assertNull(hexColor("#777"))
        assertTrue(contrast(Color.Gray,Color.Gray)<4.5f)
        assertTrue(contrast(Color.White,Color.Black)>7f)
    }
    @Test fun translationOverridesAndLegacyArchives() {
        val global=mapOf("translationMode" to "替换原文","translationAlpha" to "76","expanded" to "23","light.translationPlate" to "#FF112233")
        val perChat=mapOf("translationBubble" to "0","translationSize" to "21","dark.translationInk" to "#FFAABBCC")
        val state=readStudio(Studio().change(null,global).change(9L,perChat).encode())
        val prefs=UiPreferences().withStudio(state)
        val chat=prefs.resolve(9L,true).look
        for((k,v) in global+perChat) assertEquals(v,chat[k])
        assertTrue(prefs.resolve(8L,true).look.on("translationBubble"))
        val root=java.nio.file.Files.createTempDirectory("translation-archive").toFile()
        try {
            for(values in listOf(global+perChat,mapOf("expanded" to "70","aiSize" to "19"))) {
                val output=ByteArrayOutputStream()
                ThemeArchive.write(root,output,"demo",values)
                val imported=ThemeArchive.read(root,output.toByteArray().inputStream())
                for((k,v) in values) assertEquals(v,imported.values[k])
                assertEquals("替换原文",prefs.resolve(null,false,imported.values).look["translationMode"])
            }
        } finally { root.deleteRecursively() }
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
