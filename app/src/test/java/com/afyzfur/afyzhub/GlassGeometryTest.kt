package com.afyzfur.afyzhub

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.afyzfur.afyzhub.ui.components.glassGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassGeometryTest {
    @Test fun idleGeometryIsExactlyNeutral() {
        val geometry = glassGeometry(Offset.Zero, Size(240f, 64f), 1f, small = false)
        assertEquals(Offset.Zero, geometry.stretch)
        assertEquals(Offset.Zero, geometry.direction)
        assertEquals(0f, geometry.strain, 0f)
    }

    @Test fun deformationKeepsTheSignOfTheAppliedForce() {
        val right = glassGeometry(Offset(8f, 0f), Size(240f, 64f), 1f, small = false)
        val left = glassGeometry(Offset(-8f, 0f), Size(240f, 64f), 1f, small = false)
        val down = glassGeometry(Offset(0f, 8f), Size(240f, 64f), 1f, small = false)
        assertTrue(right.stretch.x > 0f)
        assertTrue(left.stretch.x < 0f)
        assertTrue(down.stretch.y > 0f)
        assertTrue(right.direction.x > 0f && left.direction.x < 0f)
    }

    @Test fun deformationIsBoundedForLargeInput() {
        val geometry = glassGeometry(Offset(10_000f, -10_000f), Size(240f, 64f), 3f, small = true)
        assertTrue(geometry.stretch.x in -0.016f..0.022f)
        assertTrue(geometry.stretch.y in -0.016f..0.022f)
        assertEquals(1f, geometry.strain, 0f)
    }
}
