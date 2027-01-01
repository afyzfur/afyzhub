package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.data.repository.nextRevealEnd
import com.afyzfur.afyzhub.data.repository.safeRevealBoundary
import org.junit.Assert.assertEquals
import org.junit.Test

class StreamRevealBoundaryTest {
    @Test fun burstsAdvanceInBoundedFramesWithoutSplittingEmoji() {
        val text = "中😀abc🚀文".repeat(200)
        var shown = 0
        for (frames in 5 downTo 1) {
            val end = nextRevealEnd(text, shown, frames)
            org.junit.Assert.assertTrue(end > shown && !text[end - 1].isHighSurrogate())
            if (frames > 1) org.junit.Assert.assertTrue(end < text.length)
            shown = end
        }
        assertEquals(text, text.take(shown))
        assertEquals(3, nextRevealEnd("第一段", 0, 5))
    }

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
