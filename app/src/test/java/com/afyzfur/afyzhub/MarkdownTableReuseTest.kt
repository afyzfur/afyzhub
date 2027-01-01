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

    @Test fun bufferedFormattingDoesNotFlashHalfDelimitersOrLinkDestinations() {
        fun prefix(text: String) = text.take(com.afyzfur.afyzhub.data.repository.nextRevealEnd(text, 0, 20))
        assertEquals("文字**", prefix("文字**加粗**"))
        assertEquals("[x](https://example.org)", prefix("[x](https://example.org)正文"))
        assertEquals("a\n```", prefix("a\n```kt\nval x = 1"))
    }

    @Test fun streamedHeadersListsAndInlineTailsMatchCompletedMarkdown() {
        val stream = MarkdownParser.Stream()
        val text = "# 标题\n- 列表 **加粗**\n> 引用 *文字*\n1. 链接 [示例](https://example.org)\n" +
            "a|b\n---|---\nc|d\n下一个段落\n```kt\nval x = 42\n```\n结尾"
        for (n in 1..text.length) {
            val prefix = text.take(n)
            assertEquals(prefix, MarkdownParser.parse(prefix), stream.parse(prefix))
        }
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
