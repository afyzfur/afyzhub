package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.data.remote.provider.WebSearchService
import com.afyzfur.afyzhub.data.remote.provider.filterSearchResults
import com.afyzfur.afyzhub.data.remote.provider.isSearchResultRelevant
import com.afyzfur.afyzhub.data.remote.provider.searchTimelinePrefix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRelevanceTest {
    @Test fun queriesExcludePromptEchoesAndAnswerInstructions() {
        val question = "请帮我查询重庆明天天气，用表格回答。"
        fun extract(command: String) = WebSearchService.extractQuery(command, question, "你是我的天气助理")
        assertEquals("重庆明天天气", extract("<web_search>$question</web_search>"))
        assertEquals("重庆明天天气", extract("<web_search>完整搜索词</web_search>"))
        assertEquals("重庆明天天气", extract("<web_search>你是我的天气助理</web_search>"))
        assertEquals("Kotlin 2.2 release notes", extract("<think><web_search>不要搜索</web_search></think><WEB_SEARCH>Kotlin 2.2 release notes</WEB_SEARCH>"))
        assertEquals(null, extract("<web_search>未完成"))
        assertEquals(null, extract("<think><web_search>计划</web_search></think>直接回答"))
        assertEquals(null, WebSearchService.extractQuery("<web_search>系统提示：私有内容</web_search>"))
    }

    @Test fun cityWeatherSearchRejectsOtherCitiesAndCalendarPages() {
        assertTrue(isSearchResultRelevant("重庆今天的天气", "重庆天气预报", "重庆今天阴有小雨"))
        assertTrue(isSearchResultRelevant("重庆今天天气", "重庆天气预报", "重庆今天阴有小雨"))
        assertFalse(isSearchResultRelevant("重庆今天天气", "佛山禅城区天气预报", "禅城区今天多云"))
        assertFalse(isSearchResultRelevant("重庆今天天气", "今日黄历宜忌查询", "今天老黄历"))
        val items = listOf(
            WebSearchService.Result("重庆天气", "今日小雨", "https://example.test/chongqing"),
            WebSearchService.Result("禅城天气", "降雨", "https://example.test/foshan"),
            WebSearchService.Result("重庆黄历", "吉凶查询", "https://example.test/calendar")
        )
        assertEquals(listOf("重庆天气"), filterSearchResults("重庆今天天气", items).map { it.title })
    }

    @Test fun onlySearchProtocolPrefixIsCarriedIntoSecondRequest() {
        val original = "我暂时没拿到实时天气数据。<web_search>重庆今天天气</web_search>我来继续查。"
        assertEquals("<web_search>重庆今天天气</web_search>", searchTimelinePrefix(original, "重庆今天天气"))
        assertEquals(null, WebSearchService.extractQuery("我现在去查一下。"))
        val upper = "草稿\n<WEB_SEARCH>天气</WEB_SEARCH>后续草稿"
        assertEquals("<web_search>天气</web_search>", searchTimelinePrefix(upper, checkNotNull(WebSearchService.extractQuery(upper))))
    }
    @Test fun bingUsesHeadingLinkRatherThanFaviconAndTavilyRequestsAdvanced() {
        val html = """<li class="b_algo"><a href="https://favicon.test">图标</a><h2><a href="https://weather.test/cq">重庆天气预报</a></h2><p>重庆今日降雨</p></li>"""
        val results = com.afyzfur.afyzhub.data.remote.provider.SearchResultParser.parseBing(html, 5, "重庆今日天气")
        assertEquals("https://weather.test/cq", results.single().url)
        assertEquals("重庆天气预报", results.single().title)
        assertEquals("advanced", com.afyzfur.afyzhub.data.remote.provider.TavilyRequest("key", "query", 5).searchDepth)
    }

    @Test fun redirectsDoNotTurnWrongCityIntoARelevantResult() {
        assertFalse(isSearchResultRelevant("重庆今日天气", "佛山天气", "佛山降雨", "https://search.test/?q=重庆今日天气"))
        assertTrue(isSearchResultRelevant("今天重庆天气", "重庆天气预报", "重庆阴天"))
        assertTrue(isSearchResultRelevant("我查一下重庆今天的天气", "重庆天气预报", "重庆阴天"))
        assertTrue(isSearchResultRelevant("weather London today", "London forecast", "cloudy"))
        assertTrue(isSearchResultRelevant("Kotlin coroutines", "Coroutine guide", "Programming"))
        assertTrue(filterSearchResults("重庆天气", listOf(WebSearchService.Result("搜索失败", "重庆天气诊断", ""))).isEmpty())
        assertEquals("<think>分析</think><web_search>重庆天气</web_search>",
            searchTimelinePrefix("<think>分析</think>我猜是晴天<web_search>重庆天气</web_search>又猜一次", "重庆天气"))
    }

}