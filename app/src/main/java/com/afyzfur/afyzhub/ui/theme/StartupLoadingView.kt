package com.afyzfur.afyzhub.ui.theme

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.animation.LinearInterpolator
import com.afyzhub.chat.R
import com.afyzfur.afyzhub.data.settings.ColorMode
import kotlin.math.min

/** In-app continuation of the system splash, while actual startup work is pending. */
internal class StartupLoadingView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val dark = when (StartupAppearance.cachedMode(context)) {
        ColorMode.DARK -> true
        ColorMode.LIGHT -> false
        ColorMode.SYSTEM -> resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }
    private val backdrop = context.getColor(if (dark) R.color.splash_dark else R.color.splash_light)
    private val track = if (dark) Color.rgb(72, 61, 47) else Color.rgb(237, 220, 196)
    private val accent = Color.rgb(252, 164, 60)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val icon = requireNotNull(context.getDrawable(R.mipmap.ic_launcher)).mutate()
    private val iconBounds = RectF()
    private val barBounds = RectF()
    private var copiedIconBounds = false
    private var phase = 0.25f
    private var ticker: ValueAnimator? = null
    internal val loadingAnimationRunning: Boolean get() = ticker?.isRunning == true

    init {
        isClickable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setBackgroundColor(backdrop)
    }

    /** Preserve the platform icon's exact location when handing off to the app overlay. */
    fun alignIconWith(source: View) {
        if (source.width <= 0 || source.height <= 0) return
        val from = IntArray(2)
        val here = IntArray(2)
        source.getLocationOnScreen(from)
        getLocationOnScreen(here)
        iconBounds.set(
            (from[0] - here[0]).toFloat(), (from[1] - here[1]).toFloat(),
            (from[0] - here[0] + source.width).toFloat(), (from[1] - here[1] + source.height).toFloat()
        )
        copiedIconBounds = true
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (!copiedIconBounds) {
            val side = min(192f * density, min(w, h) * 0.5f)
            iconBounds.set((w - side) / 2f, (h - side) / 2f, (w + side) / 2f, (h + side) / 2f)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        icon.setBounds(iconBounds.left.toInt(), iconBounds.top.toInt(), iconBounds.right.toInt(), iconBounds.bottom.toInt())
        icon.draw(canvas)
        val barWidth = min(160f * density, width * 0.6f)
        val barHeight = 4f * density
        val top = min(iconBounds.bottom + 24f * density, height - 32f * density)
        barBounds.set((width - barWidth) / 2f, top, (width + barWidth) / 2f, top + barHeight)
        paint.color = track
        canvas.drawRoundRect(barBounds, barHeight / 2f, barHeight / 2f, paint)
        val segment = barWidth * 0.32f
        val start = barBounds.left - segment + (barWidth + segment) * phase
        canvas.save()
        val clip = android.graphics.Path().apply { addRoundRect(barBounds, barHeight / 2f, barHeight / 2f, android.graphics.Path.Direction.CW) }
        canvas.clipPath(clip)
        paint.color = accent
        canvas.drawRoundRect(start, top, start + segment, top + barHeight, barHeight / 2f, barHeight / 2f, paint)
        canvas.restore()
    }

    private fun updateTicker() {
        if (!isAttachedToWindow || windowVisibility != VISIBLE || !isShown) {
            stopLoading()
            return
        }
        if (ticker != null) return
        // Respect reduced motion / developer animation settings; never busy-loop at scale zero.
        if (!ValueAnimator.areAnimatorsEnabled()) {
            phase = 0.5f
            invalidate()
            return
        }
        ticker = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1_100L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { phase = ((it.animatedValue as Float) + 0.25f) % 1f; invalidate() }
            start()
        }
    }

    fun stopLoading() {
        ticker?.cancel()
        ticker = null
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); updateTicker() }
    override fun onDetachedFromWindow() { stopLoading(); super.onDetachedFromWindow() }
    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); updateTicker() }
}
