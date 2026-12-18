package com.afyzfur.afyzhub

import androidx.compose.ui.geometry.Offset
import com.afyzfur.afyzhub.ui.components.GlassMotion
import com.afyzfur.afyzhub.ui.components.glassRubberBand
import org.junit.Assert.*
import org.junit.Test

class GlassMotionTest {
    @Test fun dragAndReversalRenderImmediatelyWithoutAdvancingAClock() {
        val motion = GlassMotion(480f, 0.78f, 8f)
        motion.begin()
        motion.drag(Offset(3f, -2f), 100L)
        assertEquals(Offset(3f, -2f), motion.position)
        motion.drag(Offset(-4f, 3f), 116L)
        assertEquals(Offset(-4f, 3f), motion.position)
        assertFalse(motion.returning)
    }

    @Test fun rubberBandTracksNearFingerThenAddsSoftEdgeResistance() {
        assertEquals(4f, glassRubberBand(4f, 8f, 0.52f), 0.5f)
        assertEquals(-4f, glassRubberBand(-4f, 8f, 0.52f), 0.5f)
        val nearEdge = glassRubberBand(8f, 8f, 0.52f)
        val far = glassRubberBand(40f, 8f, 0.52f)
        assertTrue(nearEdge > 5f && nearEdge < 9f)
        assertTrue(far > nearEdge && far < 13f)
        assertTrue(glassRubberBand(-40f, 8f, 0.52f) < 0f)
    }
    @Test fun releasedMotionKeepsVelocityAndCanBeCaughtDuringReturn() {
        val motion = GlassMotion(480f, 0.78f, 8f)
        motion.begin()
        motion.drag(Offset(2f, 0f), 100L)
        motion.drag(Offset(5f, 0f), 116L)
        val position = motion.position
        val velocity = motion.velocity
        motion.release(120L)
        assertEquals(position, motion.position)
        assertEquals(velocity, motion.velocity)
        assertTrue(motion.returning)
        motion.advance(1f / 120f)
        val caught = motion.position
        motion.begin()
        motion.drag(Offset.Zero, 140L)
        assertEquals(caught, motion.position)
        assertFalse(motion.returning)
        motion.release(160L)
        repeat(240) { motion.advance(1f / 120f) }
        assertEquals(Offset.Zero, motion.position)
        assertFalse(motion.returning)
    }


    @Test fun pausedFingerDoesNotReleaseWithStaleFlingVelocity() {
        val motion = GlassMotion(480f, 0.78f, 8f)
        motion.begin()
        motion.drag(Offset(2f, 0f), 100L)
        motion.drag(Offset(5f, 0f), 116L)
        motion.release(300L)
        assertEquals(Offset.Zero, motion.velocity)
        motion.advance(1f / 60f)
        assertTrue(motion.position.x in 0f..5f)
    }

    @Test fun springResponseAgreesAcross60And120HzAndResetStopsIt() {
        fun released(): GlassMotion = GlassMotion(600f, 0.82f, 6f).also {
            it.begin()
            it.drag(Offset(3f, -2f), 100L)
            it.release(200L)
        }
        val slow = released()
        val fast = released()
        repeat(12) { slow.advance(1f / 60f) }
        repeat(24) { fast.advance(1f / 120f) }
        assertEquals(slow.position.x, fast.position.x, 0.001f)
        assertEquals(slow.position.y, fast.position.y, 0.001f)
        fast.reset()
        fast.advance(1f / 60f)
        assertEquals(Offset.Zero, fast.position)
        assertEquals(Offset.Zero, fast.velocity)
        assertFalse(fast.returning)
    }
}
