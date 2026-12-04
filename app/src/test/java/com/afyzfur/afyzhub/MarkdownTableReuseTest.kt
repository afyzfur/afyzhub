package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.util.markdown.MarkdownBlock
import com.afyzfur.afyzhub.util.markdown.MarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MarkdownTableReuseTest {
    @Test
    fun sharedSeparatorPatternDoesNotLeakStateAcrossParses() {
        val source = "| A | B |\n| :--- | ---: |\n| one | two |"
        val expected = MarkdownParser.parse(source)
        repeat(100) {
            assertEquals(expected, MarkdownParser.parse(source))
            assertFalse(MarkdownParser.parse("a | b\nnot | a separator")
                .any { it is MarkdownBlock.Table })
        }
        val table = expected.single() as MarkdownBlock.Table
        assertEquals(2, table.headers.size)
        assertEquals("two", table.rows.single()[1].single().text)
    }

    @Test
    fun partialStreamTableCanBecomeCompleteWithoutStaleResults() {
        val prefix = "| A | B |\n| :--"
        assertFalse(MarkdownParser.parse(prefix).any { it is MarkdownBlock.Table })
        val completed = MarkdownParser.parse(prefix + "- | ---: |\n| x | y |")
        assertEquals(1, completed.filterIsInstance<MarkdownBlock.Table>().size)
    }
}
