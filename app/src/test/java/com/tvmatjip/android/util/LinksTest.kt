package com.tvmatjip.android.util

import com.tvmatjip.android.data.BroadcastItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 블로그 연동 주소 만들기. 안드로이드 없이 순수 문자열 로직만 검증한다. */
class LinksTest {

    private val item = BroadcastItem(
        id = "x",
        airDate = "2026-12-12",
        broadcaster = "KBS",
        program = "동네 한 바퀴",
        restaurant = "성수족발",
        region = "서울 성동구",
        blogUrl = ""
    )

    @Test
    fun `블로그 검색 주소는 네이버 모바일 블로그 검색이다`() {
        val url = Links.naverBlogSearchUrl(item)
        assertTrue(url.startsWith("https://m.search.naver.com/search.naver?where=blog&query="))
    }

    @Test
    fun `검색어는 상호 지역 프로그램 순서다`() {
        assertEquals("성수족발 서울 성동구 동네 한 바퀴", Links.blogSearchQuery(item))
    }

    @Test
    fun `검색어는 URL 인코딩되어 공백이 퍼센트 인코딩으로 바뀐다`() {
        val url = Links.naverBlogSearchUrl(item)
        val encoded = url.substringAfter("query=")
        assertTrue("공백이 + 로 남아 있다: $url", !encoded.contains("+"))
        assertTrue("인코딩되지 않았다: $url", encoded.contains("%20"))
        assertTrue("한글이 그대로 들어갔다: $url", !encoded.contains("성수"))
    }

    @Test
    fun `지역이 비면 상호와 프로그램만 검색어가 된다`() {
        assertEquals("성수족발 동네 한 바퀴", Links.blogSearchQuery(item.copy(region = "")))
    }

    @Test
    fun `개인정보처리방침 주소는 GitHub Pages 의 privacy_html 이다`() {
        assertEquals(
            "https://jjeremy1206-dot.github.io/tv-matjip-note/privacy.html",
            Links.PRIVACY_POLICY_URL
        )
        assertTrue(Links.PRIVACY_POLICY_URL.startsWith("https://"))
    }
}
