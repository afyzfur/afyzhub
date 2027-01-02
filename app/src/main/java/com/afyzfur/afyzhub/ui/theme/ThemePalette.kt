package com.afyzfur.afyzhub.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

/** Explicit day/night inks and a separate paper tint. IDs belong to saved looks and archives. */
enum class ThemePalette(val id:String, val label:String, day:Int, night:Int, private val paper:Int) {
    GRAPHITE("graphite","石墨",0x505050,0xD2D2D2,0xF4F4F4),
    ORANGE("orange","暖橙",0x8B5000,0xFFB870,0xFBF3EA),
    BLUE("blue","静蓝",0x0B5180,0x76B3F9,0xEFF4FA),
    GREEN("green","松绿",0x266140,0x92D6A8,0xEFF6F0),
    PURPLE("purple","藤紫",0x654397,0xC9ADFF,0xF6F1FB),
    ROSE("rose","玫红",0x9D355F,0xFFA6C5,0xFBF0F4),
    SKY("sky","晴空蓝",0x006392,0x81D1FF,0xEDF6FC),
    SEA("sea","深海蓝",0x164779,0x92BDF3,0xEFF3F8),
    ICE("ice","冰川蓝",0x126278,0x9ADCE9,0xEFF7F9),
    INK("ink","墨水蓝",0x354789,0xACBBFF,0xF1F3FA),
    MINT("mint","薄荷青",0x096552,0x8EE1C6,0xEDF8F2),
    JADE("jade","翡翠绿",0x006447,0x6DDBAB,0xEEF7F1),
    TEAL("teal","孔雀青",0x006363,0x72D7D6,0xECF6F6),
    FOREST("forest","森林绿",0x34562E,0xADD29B,0xF1F5EC),
    LILAC("lilac","丁香紫",0x73508B,0xDDB9F2,0xF7F2FA),
    NEBULA("nebula","星云紫",0x5346A8,0xBAAEFF,0xF3F1FB),
    DUSK("dusk","暮光紫",0x62517E,0xC5B5E1,0xF5F2F9),
    GRAPE("grape","葡萄紫",0x772D8B,0xE69DF5,0xF8EFFA),
    PEACH("peach","蜜桃橙",0x93472E,0xFFB399,0xFCF2EC),
    AMBER("amber","琥珀金",0x805608,0xF6C765,0xFAF5E9),
    CORAL("coral","珊瑚红",0xA43C39,0xFFA49C,0xFDF1EE),
    SUNSET("sunset","落日橙",0x9B401A,0xFFAB7C,0xFDF1E9),
    SAKURA("sakura","樱花粉",0x914665,0xF6B8D2,0xFCF1F6),
    PINK("pink","蔷薇粉",0x9B326D,0xFFA6D4,0xFBF0F7),
    BERRY("berry","莓果红",0x872746,0xFF9BB8,0xFAEFF3),
    BLUSH("blush","烟粉",0x805362,0xE6B7C4,0xF9F2F4),
    FOG("fog","雾霾蓝",0x455E77,0xABC7DF,0xF0F4F7),
    SAGE("sage","鼠尾草",0x4D6347,0xB9D1AC,0xF2F5EE),
    LATTE("latte","奶咖",0x765037,0xE7BD9C,0xF9F2E9),
    MOON("moon","月岩灰",0x565966,0xC4C6D4,0xF3F4F7);

    val swatch=Color(day or 0xFF000000.toInt())
    private val evening=Color(night or 0xFF000000.toInt())
    private val daylight by lazy { scheme(false) }
    private val moonlight by lazy { scheme(true) }
    fun light():ColorScheme=daylight
    fun dark():ColorScheme=moonlight

    private fun scheme(dark:Boolean):ColorScheme {
        val base=if(dark) DarkColors else LightColors
        val accent=if(dark) evening else swatch
        fun tone(gray:Int, amount:Float):Color {
            fun channel(c:Float)=gray/255f+(c-gray/255f)*amount
            return Color(channel(accent.red),channel(accent.green),channel(accent.blue))
        }
        val page=if(dark) tone(14,.038f) else Color(paper or 0xFF000000.toInt())
        val text=if(dark) tone(244,.085f) else tone(25,.12f)
        val sub=if(dark) tone(196,.16f) else tone(74,.16f)
        val strong=if(dark) tone(15,.09f) else Color.White
        val selected=if(dark) tone(28,.24f) else tone(255,.155f)
        val selectedInk=if(dark) tone(250,.23f) else tone(24,.55f)
        val secondary=if(dark) tone(40,.15f) else tone(250,.095f)
        val card=if(dark) tone(26,.045f) else Color.White
        val raised=if(dark) tone(44,.065f) else tone(250,.083f)
        val highest=if(dark) tone(53,.08f) else tone(246,.12f)
        val inverse=if(dark) tone(242,.08f) else tone(33,.08f)
        return base.copy(
            primary=accent,onPrimary=strong,primaryContainer=selected,onPrimaryContainer=selectedInk,
            secondary=if(dark) tone(212,.44f) else tone(75,.56f),onSecondary=strong,
            secondaryContainer=secondary,onSecondaryContainer=text,
            tertiary=if(dark) tone(224,.68f) else tone(60,.76f),onTertiary=strong,
            tertiaryContainer=selected,onTertiaryContainer=selectedInk,
            surface=page,background=page,onBackground=text,onSurface=text,
            surfaceTint=accent,surfaceDim=if(dark) page else highest,surfaceBright=if(dark) highest else card,
            surfaceContainerLowest=card,surfaceContainerLow=if(dark) tone(31,.05f) else tone(254,.021f),
            surfaceContainer=if(dark) tone(36,.055f) else page,
            surfaceContainerHigh=raised,surfaceContainerHighest=highest,
            surfaceVariant=highest,onSurfaceVariant=sub,
            outline=if(dark) tone(143,.19f) else tone(117,.17f),
            outlineVariant=if(dark) tone(65,.10f) else tone(226,.08f),
            inverseSurface=inverse,inverseOnSurface=page,inversePrimary=if(dark) swatch else evening
        )
    }
    companion object {
        val DEFAULT=GRAPHITE
        fun fromId(id:String?):ThemePalette=entries.firstOrNull { it.id==id } ?: DEFAULT
    }
}
