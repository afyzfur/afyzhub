package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.domain.model.parseThinking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 思考标签解析的测试。
 *
 * 用例以实际遇到的输出为主——截图里出现过标签原样显示，
 * 说明这段逻辑此前完全缺失。
 */
class ThinkingContentTest {

    @Test
    fun `无标签时全部是回答`() {
        val result = parseThinking("我是 Grok。")
        assertNull(result.reasoning)
        assertEquals("我是 Grok。", result.answer)
        assertFalse(result.thinking)
    }

    @Test
    fun `闭合标签分离思考与回答`() {
        val raw = "<think>用户在问我是谁</think>我是 Grok，由 xAI 构建。"
        val result = parseThinking(raw)

        assertEquals("用户在问我是谁", result.reasoning)
        assertEquals("我是 Grok，由 xAI 构建。", result.answer)
        assertFalse(result.thinking)
    }

    @Test
    fun `未闭合标签视为思考进行中`() {
        val result = parseThinking("<think>让我想想这个问题")

        assertEquals("让我想想这个问题", result.reasoning)
        assertEquals("", result.answer)
        assertTrue(result.thinking)
    }

    @Test
    fun `多行思考内容完整保留`() {
        val raw = "<think>第一步：理解问题\n第二步：组织答案</think>答案在此"
        val result = parseThinking(raw)

        assertEquals("第一步：理解问题\n第二步：组织答案", result.reasoning)
        assertEquals("答案在此", result.answer)
    }

    @Test
    fun `空思考内容视为无思考`() {
        val result = parseThinking("<think></think>直接回答")

        assertNull(result.reasoning)
        assertEquals("直接回答", result.answer)
        assertFalse(result.hasReasoning)
    }

    @Test
    fun `回答中含有相同文本时不被误删`() {
        // 只移除标签覆盖的区间，保留回答里重复出现的文字。
        val raw = "<think>重复</think>重复"
        val result = parseThinking(raw)

        assertEquals("重复", result.reasoning)
        assertEquals("重复", result.answer)
    }

    @Test
    fun `开标签之前的内容归入回答`() {
        val result = parseThinking("前言<think>思考中")

        assertEquals("前言", result.answer)
        assertEquals("思考中", result.reasoning)
        assertTrue(result.thinking)
    }

    @Test
    fun `thinking 命名的标签也能解析`() {
        // 网络层统一拼 think，但模型可能自己在 content 里内嵌别的命名
        val raw = "<thinking>推理</thinking>答案"
        val result = parseThinking(raw)
        assertEquals("推理", result.reasoning)
        assertEquals("答案", result.answer)
        assertFalse(result.thinking)
    }

    @Test
    fun `reasoning 命名的标签也能解析`() {
        val raw = "<reasoning>推理</reasoning>答案"
        val result = parseThinking(raw)
        assertEquals("推理", result.reasoning)
        assertEquals("答案", result.answer)
    }

    @Test
    fun `标签名大小写不敏感`() {
        val raw = "<THINK>推理</THINK>答案"
        val result = parseThinking(raw)
        assertEquals("推理", result.reasoning)
        assertEquals("答案", result.answer)
    }

    @Test
    fun `不同命名的开闭标签不配对`() {
        // 只接受与开标签同名的闭标签。
        val raw = "<thinking>推理</reasoning>"
        val result = parseThinking(raw)
        assertTrue(result.thinking)
    }

    @Test fun ongoingSecondPassStaysOutOfPreviewAndAnswer() {
        val raw = "<think>第一段</think>回答<analysis type='summary'>第二段"
        val result = parseThinking(raw)
        assertTrue(result.thinking)
        assertEquals("第一段\n\n第二段", result.reasoning)
        assertEquals("回答", result.answer)
        val parts = com.afyzfur.afyzhub.domain.model.parseContentBlocks(raw)
        assertEquals(result.answer, com.afyzfur.afyzhub.domain.model.joinAnswerBlocks(parts))
        assertEquals(com.afyzfur.afyzhub.domain.model.ContentBlock.Think("第二段", true), parts.last())
    }

    @Test fun analysisAndAttributedThinkingAreRenderedAsReasoningNotBody() {
        val raw = "<analysis>public summary</analysis><thinking kind=\"summary\">more</thinking>answer"
        val parts = com.afyzfur.afyzhub.domain.model.parseContentBlocks(raw)
        org.junit.Assert.assertEquals(2, parts.filterIsInstance<com.afyzfur.afyzhub.domain.model.ContentBlock.Think>().size)
        org.junit.Assert.assertEquals("answer", com.afyzfur.afyzhub.domain.model.joinAnswerBlocks(parts))
    }
}
