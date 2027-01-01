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

    @Test fun streamReusesOnlyCompleteBlocksAndMatchesFullRender() {
        val stream = MarkdownParser.Stream()
        val source = "中文 [link](https://example.org)\r\n\r\n```kt\nval x = 1\n\n// body\n```\n\n" +
            "A | B\n--- | ---\none | two\n\n末尾 **加粗**"
        val first = stream.parse(source.substringBefore("```")).first()
        for (n in source.indexOf("```")..source.length) {
            val text = source.take(n)
            val blocks = stream.parse(text)
            assertEquals(MarkdownParser.parse(text), blocks)
            org.junit.Assert.assertSame(first, blocks.first())
        }
        assertEquals(MarkdownParser.parse("重试"), stream.parse("重试"))
    }

    @Test
    fun partialStreamTableCanBecomeCompleteWithoutStaleResults() {
        val prefix = "| A | B |\n| :--"
        assertFalse(MarkdownParser.parse(prefix).any { it is MarkdownBlock.Table })
        val completed = MarkdownParser.parse(prefix + "- | ---: |\n| x | y |")
        assertEquals(1, completed.filterIsInstance<MarkdownBlock.Table>().size)
    }
}
