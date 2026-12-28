// SPDX-FileCopyrightText: 2026 afyzfur
// SPDX-License-Identifier: AGPL-3.0-only

package com.afyzfur.afyzhub.ui.components

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import com.caverock.androidsvg.SVG
import com.caverock.androidsvg.SVGParseException
import java.io.IOException

internal val ModelIconKind.logoAsset: String
    get() = "model-logos/" + when (this) {
        ModelIconKind.OPENAI -> "openai.svg"
        ModelIconKind.CLAUDE -> "claude-color.svg"
        ModelIconKind.GEMINI -> "gemini-color.svg"
        ModelIconKind.GEMMA -> "gemma-color.svg"
        ModelIconKind.DEEPSEEK -> "deepseek-color.svg"
        ModelIconKind.GROK -> "grok.svg"
        ModelIconKind.QWEN -> "qwen-color.svg"
        ModelIconKind.KIMI -> "kimi-color.svg"
        ModelIconKind.GLM -> "zhipu-color.svg"
        ModelIconKind.MINIMAX -> "minimax-color.svg"
        ModelIconKind.DOUBAO -> "doubao-color.svg"
        ModelIconKind.HUNYUAN -> "hunyuan-color.svg"
        ModelIconKind.MISTRAL -> "mistral-color.svg"
        ModelIconKind.META -> "meta-color.svg"
        ModelIconKind.STEPFUN -> "stepfun-color.svg"
        ModelIconKind.INTERNLM -> "internlm-color.svg"
        ModelIconKind.COHERE -> "cohere-color.svg"
        ModelIconKind.ANTHROPIC -> "anthropic.svg"
        ModelIconKind.NVIDIA -> "nvidia-color.svg"
        ModelIconKind.BYTEDANCE -> "bytedance-color.svg"
        ModelIconKind.ALIYUN -> "alibabacloud-color.svg"
        ModelIconKind.GOOGLE -> "google-color.svg"
        ModelIconKind.OPENROUTER -> "openrouter.svg"
        ModelIconKind.AIHUBMIX -> "aihubmix-color.svg"
        ModelIconKind.AI302 -> "ai302.svg"
        ModelIconKind.GROQ -> "groq.svg"
        ModelIconKind.CEREBRAS -> "cerebras-color.svg"
        ModelIconKind.OLLAMA -> "ollama.svg"
        ModelIconKind.FLUX -> "flux.svg"
        ModelIconKind.STABILITY -> "stability-color.svg"
        ModelIconKind.MIDJOURNEY -> "midjourney.svg"
        ModelIconKind.DALLE -> "dalle-color.svg"
        ModelIconKind.IDEOGRAM -> "ideogram.svg"
        ModelIconKind.RECRAFT -> "recraft.svg"
        ModelIconKind.KOLORS -> "kolors-color.svg"
        ModelIconKind.PIXART -> "afyz-pixart.svg"
        ModelIconKind.NANO_BANANA -> "nanobanana-color.svg"
        ModelIconKind.JIMENG -> "jimeng-color.svg"
        ModelIconKind.SORA -> "sora-color.svg"
        ModelIconKind.KLING -> "kling-color.svg"
        ModelIconKind.HAILUO -> "hailuo-color.svg"
        ModelIconKind.RUNWAY -> "runway.svg"
        ModelIconKind.PIKA -> "pika.svg"
        ModelIconKind.LUMA -> "luma-color.svg"
        ModelIconKind.PIXVERSE -> "pixverse-color.svg"
        ModelIconKind.COGVIDEO -> "cogvideo-color.svg"
        ModelIconKind.VIDU -> "vidu-color.svg"
        ModelIconKind.PERPLEXITY -> "perplexity-color.svg"
        ModelIconKind.YI -> "yi-color.svg"
        ModelIconKind.BAICHUAN -> "baichuan-color.svg"
        ModelIconKind.WENXIN -> "wenxin-color.svg"
        ModelIconKind.SPARK -> "spark-color.svg"
        ModelIconKind.LONGCAT -> "longcat-color.svg"
        ModelIconKind.SENSENOVA -> "sensenova-color.svg"
        ModelIconKind.BAIDU -> "baidu-color.svg"
        ModelIconKind.ALIBABA -> "alibaba-color.svg"
        ModelIconKind.DEEPMIND -> "deepmind-color.svg"
        ModelIconKind.VOLCENGINE -> "volcengine-color.svg"
        ModelIconKind.TOGETHER -> "together-color.svg"
        ModelIconKind.MODELSCOPE -> "modelscope-color.svg"
        ModelIconKind.SILICONCLOUD -> "siliconcloud-color.svg"
        ModelIconKind.FAL -> "fal-color.svg"
        ModelIconKind.COMFYUI -> "comfyui-color.svg"
    }

private data class LogoKey(val kind: ModelIconKind, val pixels: Int, val ink: Int)

// 同尺寸的消息头像与列表项共享栅格化结果，限制缓存的实际字节数。
private val logos = object : LruCache<LogoKey, Bitmap>(2 * 1024 * 1024) {
    override fun sizeOf(key: LogoKey, value: Bitmap): Int = value.byteCount
}

/** 只读取枚举指定的内置 SVG。替换 currentColor，不覆盖 Kimi 蓝点或其他品牌色。 */
internal fun ModelIconKind.logoBitmap(assets: AssetManager, pixels: Int, ink: Int): Bitmap? {
    val key = LogoKey(this, pixels, ink)
    logos.get(key)?.let { return it }
    return try {
        val source = assets.open(logoAsset).bufferedReader().use { it.readText() }
        val rgb = (ink and 0xffffff).toString(16).padStart(6, '0')
        val svg = SVG.getFromString(source.replace("currentColor", "#$rgb"))
        svg.setDocumentWidth(pixels.toFloat())
        svg.setDocumentHeight(pixels.toFloat())
        val bitmap = Bitmap.createBitmap(pixels, pixels, Bitmap.Config.ARGB_8888)
        svg.renderToCanvas(Canvas(bitmap))
        logos.put(key, bitmap)
        bitmap
    } catch (_: IOException) {
        null
    } catch (_: SVGParseException) {
        null
    }
}
