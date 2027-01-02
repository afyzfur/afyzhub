package com.afyzfur.afyzhub.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.abs

/**
 * 可选的主题配色。
 *
 * 每套配色只需一个色相偏移量，色板由基准橙色色板旋转色相派生。
 *
 * 为什么不为每套手写完整色板：一套 Material 3 色板有 40 余个颜色值，
 * 手写六套近 250 个十六进制数，既易错也无法保证各套之间的明度与彩度一致。
 * 色相旋转保留了基准色板已调校好的明度层次与容器色阶差值，
 * 只改变色相，因此各套配色在深浅、对比度上表现一致。
 *
 * 为什么不用 material-color-utilities：那是 Material You 的官方生成库，
 * 但需要额外依赖，而它解决的问题（从任意种子色生成符合规范的色板）
 * 在这里被简化为「保持结构、只转色相」，旋转足够。
 */
enum class ThemePalette(
    val id: String,
    val label: String,
    /** 相对基准橙色的色相偏移（度）。0 即基准色板本身 */
    private val hueShift: Float,
    /** 该配色在设置页的代表色，用于色块预览 */
    val swatch: Color
) {
    GRAPHITE("graphite", "石墨", 0f, Color(0xFF7A7A7A)) {
        // 石墨是唯一的特例：它需要去饱和而非转色相，
        // 因此覆盖生成逻辑而不是给一个无意义的色相值
        override fun light(): ColorScheme = LightColors.desaturate()
        override fun dark(): ColorScheme = DarkColors.desaturate()
    },
    ORANGE("orange", "暖橙", 0f, Color(0xFFFCA43C)),
    BLUE("blue", "静蓝", 185f, Color(0xFF3C9CFC)),
    GREEN("green", "松绿", 105f, Color(0xFF4CAF50)),
    PURPLE("purple", "藤紫", 240f, Color(0xFF9C7CF4)),
    ROSE("rose", "玫红", 310f, Color(0xFFF45C8C)),
    SKY("sky", "晴空蓝", 172f, Color(0xFF459EEA)),
    SEA("sea", "深海蓝", 193f, Color(0xFF305CA6)),
    ICE("ice", "冰川蓝", 162f, Color(0xFF60C3D8)),
    INK("ink", "墨水蓝", 202f, Color(0xFF4857AC)),
    MINT("mint", "薄荷青", 133f, Color(0xFF51CDAA)),
    JADE("jade", "翡翠绿", 121f, Color(0xFF289963)),
    TEAL("teal", "孔雀青", 149f, Color(0xFF159C9D)),
    FOREST("forest", "森林绿", 94f, Color(0xFF498553)),
    LILAC("lilac", "薰衣草", 232f, Color(0xFF9984DD)),
    NEBULA("nebula", "星云紫", 222f, Color(0xFF7165DA)),
    DUSK("dusk", "暮光紫", 251f, Color(0xFF9C60CA)),
    GRAPE("grape", "葡萄紫", 264f, Color(0xFFAD43B4)),
    PEACH("peach", "蜜桃橙", -12f, Color(0xFFEF9168)),
    AMBER("amber", "琥珀金", 11f, Color(0xFFE2AA26)),
    CORAL("coral", "珊瑚红", -28f, Color(0xFFEA6563)),
    SUNSET("sunset", "落日橙", -18f, Color(0xFFF57645)),
    SAKURA("sakura", "樱花粉", 319f, Color(0xFFEC95AF)),
    PINK("pink", "蔷薇粉", 301f, Color(0xFFDB538F)),
    BERRY("berry", "莓果红", 325f, Color(0xFFB23657)),
    BLUSH("blush", "烟粉", 314f, Color(0xFFC28F9F)),
    FOG("fog", "雾霾蓝", 179f, Color(0xFF7592B1)),
    SAGE("sage", "鼠尾草", 77f, Color(0xFF8EA788)),
    LATTE("latte", "奶咖", -5f, Color(0xFFBD9274)),
    MOON("moon", "月岩灰", 199f, Color(0xFF858895));

    private fun scheme(base: ColorScheme): ColorScheme {
        val saturation = when (this) {
            MOON -> .16f
            FOG, SAGE, BLUSH -> .38f
            LATTE, FOREST, INK, SAKURA, LILAC, ICE, PEACH -> .65f
            else -> 1f
        }
        return base.shiftHue(hueShift, saturation)
    }
    open fun light(): ColorScheme = scheme(LightColors)
    open fun dark(): ColorScheme = scheme(DarkColors)

    companion object {
        /**
         * 默认石墨。
         *
         * 橙色作为品牌色出现在图标上就够了，铺满整个界面则过于抢眼——
         * 聊天内容本身才是要看的东西。石墨去饱和后不与任何内容争夺注意力，
         * 想要彩色的仍可自行切换。
         */
        val DEFAULT = GRAPHITE

        fun fromId(id: String?): ThemePalette =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/**
 * 旋转整套色板的色相。
 *
 * error 系不参与旋转——错误状态必须始终是红色，这是跨应用的通用约定，
 * 把它转成绿色会造成误解。
 */
private fun ColorScheme.shiftHue(degrees: Float, saturation: Float = 1f): ColorScheme {
    if (degrees == 0f) return this
    fun Color.s(): Color {
        val shifted = shiftColorHue(this, degrees)
        if (saturation == 1f) return shifted
        val gray = shifted.red * .299f + shifted.green * .587f + shifted.blue * .114f
        return androidx.compose.ui.graphics.lerp(Color(gray, gray, gray, alpha), shifted, saturation)
    }
    return copy(
        primary = primary.s(),
        onPrimary = onPrimary.s(),
        primaryContainer = primaryContainer.s(),
        onPrimaryContainer = onPrimaryContainer.s(),
        inversePrimary = inversePrimary.s(),
        secondary = secondary.s(),
        onSecondary = onSecondary.s(),
        secondaryContainer = secondaryContainer.s(),
        onSecondaryContainer = onSecondaryContainer.s(),
        tertiary = tertiary.s(),
        onTertiary = onTertiary.s(),
        tertiaryContainer = tertiaryContainer.s(),
        onTertiaryContainer = onTertiaryContainer.s(),
        background = background.s(),
        onBackground = onBackground.s(),
        surface = surface.s(),
        onSurface = onSurface.s(),
        surfaceVariant = surfaceVariant.s(),
        onSurfaceVariant = onSurfaceVariant.s(),
        surfaceContainerLowest = surfaceContainerLowest.s(),
        surfaceContainerLow = surfaceContainerLow.s(),
        surfaceContainer = surfaceContainer.s(),
        surfaceContainerHigh = surfaceContainerHigh.s(),
        surfaceContainerHighest = surfaceContainerHighest.s(),
        outline = outline.s(),
        outlineVariant = outlineVariant.s(),
        inverseSurface = inverseSurface.s(),
        inverseOnSurface = inverseOnSurface.s()
    )
}

/** 去饱和，用于石墨配色。error 系同样保留原色。 */
private fun ColorScheme.desaturate(): ColorScheme {
    fun Color.d() = desaturateColor(this)
    return copy(
        primary = primary.d(),
        onPrimary = onPrimary.d(),
        primaryContainer = primaryContainer.d(),
        onPrimaryContainer = onPrimaryContainer.d(),
        inversePrimary = inversePrimary.d(),
        secondary = secondary.d(),
        onSecondary = onSecondary.d(),
        secondaryContainer = secondaryContainer.d(),
        onSecondaryContainer = onSecondaryContainer.d(),
        tertiary = tertiary.d(),
        onTertiary = onTertiary.d(),
        tertiaryContainer = tertiaryContainer.d(),
        onTertiaryContainer = onTertiaryContainer.d(),
        background = background.d(),
        onBackground = onBackground.d(),
        surface = surface.d(),
        surfaceTint = primary.d(),
        surfaceBright = surfaceBright.d(),
        surfaceDim = surfaceDim.d(),
        onSurface = onSurface.d(),
        surfaceVariant = surfaceVariant.d(),
        onSurfaceVariant = onSurfaceVariant.d(),
        surfaceContainerLowest = surfaceContainerLowest.d(),
        surfaceContainerLow = surfaceContainerLow.d(),
        surfaceContainer = surfaceContainer.d(),
        surfaceContainerHigh = surfaceContainerHigh.d(),
        surfaceContainerHighest = surfaceContainerHighest.d(),
        outline = outline.d(),
        outlineVariant = outlineVariant.d(),
        inverseSurface = inverseSurface.d(),
        inverseOnSurface = inverseOnSurface.d()
    )
}

/**
 * 在 HSL 空间旋转单个颜色的色相，保持明度与饱和度。
 *
 * 近乎无彩的颜色（饱和度极低）跳过处理：纯白、纯黑及接近它们的
 * 中性色旋转色相不会有视觉变化，但浮点运算会引入微小偏差。
 */
private fun shiftColorHue(color: Color, degrees: Float): Color {
    val hsl = rgbToHsl(color)
    if (hsl[1] < 0.02f) return color
    val newHue = (hsl[0] + degrees).mod(360f)
    return hslToRgb(newHue, hsl[1], hsl[2], color.alpha)
}

/** 保留原色阶的 HSL 明度与透明度，石墨不混入基准色的彩度。 */
private fun desaturateColor(color: Color): Color {
    val gray = (maxOf(color.red, color.green, color.blue) + minOf(color.red, color.green, color.blue)) / 2f
    return Color(gray, gray, gray, color.alpha)
}

/** 返回 [hue(0..360), saturation(0..1), lightness(0..1)] */
private fun rgbToHsl(color: Color): FloatArray {
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val l = (max + min) / 2f

    if (delta == 0f) return floatArrayOf(0f, 0f, l)

    val s = if (l > 0.5f) delta / (2f - max - min) else delta / (max + min)
    val h = when (max) {
        r -> ((g - b) / delta + if (g < b) 6f else 0f)
        g -> ((b - r) / delta + 2f)
        else -> ((r - g) / delta + 4f)
    } * 60f

    return floatArrayOf(h, s, l)
}

private fun hslToRgb(h: Float, s: Float, l: Float, alpha: Float): Color {
    if (s == 0f) return Color(l, l, l, alpha)

    val c = (1f - abs(2f * l - 1f)) * s
    val hp = h / 60f
    val x = c * (1f - abs(hp.mod(2f) - 1f))
    val m = l - c / 2f

    val (r1, g1, b1) = when (hp.toInt().coerceIn(0, 5)) {
        0 -> Triple(c, x, 0f)
        1 -> Triple(x, c, 0f)
        2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c)
        4 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }

    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = alpha
    )
}
