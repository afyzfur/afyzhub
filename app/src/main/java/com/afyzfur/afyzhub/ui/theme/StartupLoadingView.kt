package com.afyzfur.afyzhub.ui.theme

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Outline
import android.graphics.RectF
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import com.afyzhub.chat.R
import com.afyzfur.afyzhub.data.settings.ColorMode
import kotlin.math.min

/** Static splash artwork with an independently invalidated loading track. */
internal class StartupLoadingView(context: Context) : FrameLayout(context) {
    private val density = resources.displayMetrics.density
    private val dark = when (StartupAppearance.cachedMode(context)) {
        ColorMode.DARK -> true
        ColorMode.LIGHT -> false
        ColorMode.SYSTEM -> resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }
    private val iconView = ImageView(context).apply {
        setImageResource(R.mipmap.ic_launcher)
        scaleType = ImageView.ScaleType.FIT_CENTER
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val trackView = LoadingTrackView(context, dark)
    private var nativeIconBounds: RectF? = null
    internal val loadingAnimationRunning: Boolean get() = trackView.loadingAnimationRunning

    init {
        setBackgroundColor(context.getColor(if (dark) R.color.splash_dark else R.color.splash_light))
        isClickable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        addView(iconView, LayoutParams(1, 1))
        addView(trackView, LayoutParams(1, (4f * density).toInt()))
    }

    fun alignIconWith(source: View) {
        if (source.width <= 0 || source.height <= 0) return
        val from = IntArray(2)
        val here = IntArray(2)
        source.getLocationOnScreen(from)
        getLocationOnScreen(here)
        nativeIconBounds = RectF(
            (from[0] - here[0]).toFloat(), (from[1] - here[1]).toFloat(),
            (from[0] - here[0] + source.width).toFloat(), (from[1] - here[1] + source.height).toFloat()
        )
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(width, height)
        val icon = iconBounds(width, height)
        iconView.measure(MeasureSpec.makeMeasureSpec(icon.width().toInt(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(icon.height().toInt(), MeasureSpec.EXACTLY))
        val barWidth = min(160f * density, width * 0.6f).toInt()
        trackView.measure(MeasureSpec.makeMeasureSpec(barWidth, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec((4f * density).toInt(), MeasureSpec.EXACTLY))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val icon = iconBounds(width, height)
        iconView.layout(icon.left.toInt(), icon.top.toInt(), icon.right.toInt(), icon.bottom.toInt())
        val barTop = min(icon.bottom + 24f * density, height - 32f * density).toInt()
        val barLeft = (width - trackView.measuredWidth) / 2
        trackView.layout(barLeft, barTop, barLeft + trackView.measuredWidth, barTop + trackView.measuredHeight)
    }

    private fun iconBounds(width: Int, height: Int): RectF = nativeIconBounds ?: run {
        val side = min(192f * density, min(width, height) * 0.5f)
        RectF((width - side) / 2f, (height - side) / 2f, (width + side) / 2f, (height + side) / 2f)
    }

    fun stopLoading() = trackView.stopLoading()
}

private class LoadingTrackView(context: Context, dark: Boolean) : View(context) {
    private val trackColor = if (dark) Color.rgb(72, 61, 47) else Color.rgb(237, 220, 196)
    private val accentColor = Color.rgb(252, 164, 60)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackBounds = RectF()
    init {
        clipToOutline = true
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, view.height / 2f)
            }
        }
    }

    private var phase = 0.25f
    private var ticker: ValueAnimator? = null
    val loadingAnimationRunning: Boolean get() = ticker?.isRunning == true

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val radius = height / 2f
        trackBounds.set(0f, 0f, width.toFloat(), height.toFloat())
        paint.color = trackColor
        canvas.drawRoundRect(trackBounds, radius, radius, paint)
        val segment = width * 0.32f
        val left = (width + segment) * phase - segment
        canvas.save()
        canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())
        paint.color = accentColor
        canvas.drawRoundRect(left, 0f, left + segment, height.toFloat(), radius, radius, paint)
        canvas.restore()
    }

    private fun startLoading() {
        if (!isAttachedToWindow || windowVisibility != VISIBLE || !isShown || ticker != null) return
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

    override fun onAttachedToWindow() { super.onAttachedToWindow(); startLoading() }
    override fun onDetachedFromWindow() { stopLoading(); super.onDetachedFromWindow() }
    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); if (visibility == VISIBLE) startLoading() else stopLoading() }
}
