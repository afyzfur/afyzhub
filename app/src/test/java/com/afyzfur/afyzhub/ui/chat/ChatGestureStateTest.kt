package com.afyzfur.afyzhub.ui.chat

import org.junit.Assert.*
import org.junit.Test

class ChatGestureStateTest {
    private fun state(edge: Boolean = true, open: Boolean = false) =
        ChatGestureState(8f, 32f, 72f, edge, open)

    @Test fun edgeRightSwipeOpensBeforeFingerUp() {
        val s = state()
        assertTrue(s.move(10f, 1f).consume)
        assertEquals(true, s.move(24f, 0f).drawerTarget)
        assertTrue(s.drawerTargetOpen)
    }
    @Test fun shortReverseClosesWithoutHalfWidthRequirement() {
        val s = state(open = true)
        assertEquals(false, s.move(-33f, 0f).drawerTarget)
        assertFalse(s.drawerTargetOpen)
    }
    @Test fun drawerCanOpenCloseOpenInOnePointerSequence() {
        val s = state()
        assertEquals(true, s.move(40f, 0f).drawerTarget)
        assertEquals(false, s.move(-40f, 0f).drawerTarget)
        assertEquals(true, s.move(40f, 0f).drawerTarget)
    }
    @Test fun keyboardCanShowHideShowInOnePointerSequence() {
        val s = state()
        assertEquals(-1, s.move(0f, -73f).keyboardAction)
        assertEquals(0, s.move(0f, -200f).keyboardAction)
        // Reversing needn't undo the preceding 200px.
        assertEquals(1, s.move(0f, 73f).keyboardAction)
        assertEquals(-1, s.move(0f, -73f).keyboardAction)
    }
    @Test fun verticalAtEdgeNeverConsumesOrOpensDrawer() {
        val s = state()
        val step = s.move(4f, -80f)
        assertFalse(step.consume)
        assertNull(step.drawerTarget)
        assertEquals(-1, step.keyboardAction)
        assertFalse(s.move(300f, 0f).consume)
    }
    @Test fun middleHorizontalDoesNotOpenOrChangeKeyboard() {
        val step = state(edge = false).move(100f, 1f)
        assertFalse(step.consume)
        assertNull(step.drawerTarget)
        assertEquals(0, step.keyboardAction)
    }
    @Test fun fullScreenHorizontalCanOpenAndCloseWithoutLifting() {
        // Root integration enables drawerEligible at every start position.
        val s = state(edge = true)
        assertEquals(true, s.move(40f, 1f).drawerTarget)
        assertEquals(false, s.move(-40f, 0f).drawerTarget)
        assertEquals(true, s.move(40f, 0f).drawerTarget)
        assertEquals(0, s.move(0f, -100f).keyboardAction)
    }
    @Test fun slopAccumulationIsNotLost() {
        val s = state()
        repeat(3) { assertEquals(0, s.move(0f, -2f).keyboardAction) }
        assertEquals(-1, s.move(0f, -67f).keyboardAction)
    }
    @Test fun keyboardShowRequiresListAtBottomAndGestureStartingOutsideInput() {
        val awayFromBottom = ChatGestureState(8f, 32f, 144f, drawerEligible = true, drawerInitiallyOpen = false, keyboardCanShow = false)
        assertEquals(0, awayFromBottom.move(0f, -200f).keyboardAction)

        val fromInput = ChatGestureState(8f, 32f, 72f, drawerEligible = true, drawerInitiallyOpen = false,
            keyboardCanShow = true, keyboardGestureEligible = false)
        assertEquals(0, fromInput.move(0f, -100f).keyboardAction)
        // Direction changes and crossing the plate boundary cannot enable either action.
        for (dy in listOf(72f, 300f, -400f)) {
            val step = fromInput.move(0f, dy)
            assertEquals(0, step.keyboardAction)
            assertFalse(step.consume)
        }

        // Eligibility is fixed at pointer-down; moving into the message area
        // cannot turn this gesture into a keyboard-show request.
        val startsInInput = ChatGestureState(8f, 32f, 72f, drawerEligible = true, drawerInitiallyOpen = false,
            keyboardCanShow = true, keyboardGestureEligible = false)
        assertEquals(0, startsInInput.move(0f, -40f).keyboardAction)
        assertEquals(0, startsInInput.move(0f, -80f).keyboardAction)

        val fromMessages = ChatGestureState(8f, 32f, 72f, drawerEligible = true, drawerInitiallyOpen = false,
            keyboardCanShow = true, keyboardGestureEligible = true)
        assertEquals(-1, fromMessages.move(0f, -73f).keyboardAction)
        assertEquals(1, fromMessages.move(0f, 73f).keyboardAction)
    }

    @Test fun inputStartDoesNotOpenDrawerButOutsideStartAndExistingCloseKeepWorking() {
        val input = state(edge = drawerGestureEligible(false, false, true))
        assertFalse(input.move(100f, 1f).consume)
        assertFalse(input.drawerTargetOpen)
        val outside = state(edge = drawerGestureEligible(false, false, false))
        assertEquals(true, outside.move(100f, 1f).drawerTarget)
        val closing = state(edge = drawerGestureEligible(true, true, true), open = true)
        assertEquals(false, closing.move(-100f, 1f).drawerTarget)
        val vertical = state(edge = drawerGestureEligible(false, false, true))
        assertEquals(-1, vertical.move(0f, -100f).keyboardAction)
    }
}
