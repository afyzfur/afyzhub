package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.data.repository.safeRevealBoundary
import org.junit.Assert.assertEquals
import org.junit.Test

class StreamRevealBoundaryTest {
    @Test fun emojiIsRevealedAsAWholePair() {
        val text = "abc😀后续"
        assertEquals(3, safeRevealBoundary(text, 4))
        assertEquals(5, safeRevealBoundary(text, 5))
        assertEquals(6, safeRevealBoundary(text, 6))
    }
    @Test fun boundsAndOrdinaryTextRemainValid() {
        assertEquals(0, safeRevealBoundary("", 5))
        assertEquals(0, safeRevealBoundary("中文", -1))
        assertEquals(2, safeRevealBoundary("中文", 8))
        assertEquals(1, safeRevealBoundary("中文", 1))
    }
}
