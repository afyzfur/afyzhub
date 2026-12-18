package com.afyzfur.afyzhub.ui.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlin.math.exp
import kotlin.math.sqrt

/** Pointer updates own tracking. Only a released surface needs a frame clock. */
@Stable
internal class GlassMotion(private val stiffness: Float, private val damping: Float, private val limit: Float) {
    var position by mutableStateOf(Offset.Zero)
        private set
    var velocity by mutableStateOf(Offset.Zero)
        private set
    private var tracking by mutableStateOf(false)
    private var sampleTime = 0L
    private var sample = Offset.Zero
    private var origin = Offset.Zero
    val returning: Boolean get() = !tracking && (position != Offset.Zero || velocity != Offset.Zero)

    fun begin() {
        origin = position
        sample = position
        sampleTime = 0L
    }

    fun drag(target: Offset, timeMillis: Long) {
        // Catch a moving surface where it is, without snapping on the next gesture.
        val weight = (1f - target.getDistance() / limit).coerceIn(0f, 1f)
        val next = target + origin * weight
        val elapsed = (timeMillis - sampleTime) / 1000f
        velocity = if (sampleTime != 0L && elapsed in 0.001f..0.1f) {
            val measured = (next - sample) / elapsed
            val bounded = if (measured.getDistance() > limit * 18f)
                measured * (limit * 18f / measured.getDistance()) else measured
            velocity * 0.3f + bounded * 0.7f
        } else Offset.Zero
        position = next
        tracking = true
        sample = next
        sampleTime = timeMillis
    }

    fun release(timeMillis: Long) {
        if (!tracking) return
        // A pause before lifting must not fling using a stale fast movement.
        if (timeMillis - sampleTime > 80L) velocity = Offset.Zero
        tracking = false
    }

    fun reset() {
        tracking = false
        position = Offset.Zero
        velocity = Offset.Zero
        origin = Offset.Zero
        sampleTime = 0L
    }

    fun advance(seconds: Float) {
        if (!returning) return
        // Analytic damped spring: stable across missed frames and independent of refresh rate.
        val dt = seconds.coerceIn(0f, 0.064f)
        val omega = sqrt(stiffness)
        val decay = damping * omega
        val frequency = omega * sqrt(1f - damping * damping)
        val envelope = exp(-decay * dt)
        val cosine = kotlin.math.cos(frequency * dt)
        val sine = kotlin.math.sin(frequency * dt)
        val a = position
        val b = (velocity + position * decay) / frequency
        val next = (a * cosine + b * sine) * envelope
        val nextVelocity = ((b * frequency - a * decay) * cosine -
            (a * frequency + b * decay) * sine) * envelope
        position = next
        velocity = nextVelocity
        if (position.getDistance() < 0.025f && velocity.getDistance() < 0.3f) reset()
    }
}
