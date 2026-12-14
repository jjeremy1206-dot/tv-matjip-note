package com.tvmatjip.android.data

import com.tvmatjip.android.ui.AppViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

/**
 * 앱에 미리 넣어 둔 기본 원격 피드 주소가 GitHub Pages 배포 주소 형태를 지키는지 검증한다.
 * 주소를 고칠 때 저장소 이름·파일 이름이 어긋나면 여기서 먼저 걸린다.
 */
class DefaultFeedUrlTest {

    private val defaultUrl = BroadcastRepository.DEFAULT_REMOTE_URL

    @Test
    fun `기본 피드는 GitHub Pages 의 https broadcasts_json 주소다`() {
        assertEquals(
            "https://jjeremy1206-dot.github.io/tv-matjip-note/broadcasts.json",
            defaultUrl
        )
        assertTrue(defaultUrl.startsWith("https://"))
        assertTrue(defaultUrl.endsWith("/tv-matjip-note/broadcasts.json"))
        assertEquals("jjeremy1206-dot.github.io", URI(defaultUrl).host)
    }

    @Test
    fun `RemoteFeedLoader 가 받아들이는 http 주소 형식이다`() {
        // RemoteFeedLoader 는 http(s) 로 시작하지 않으면 require 로 거부한다.
        assertTrue(defaultUrl.startsWith("https://") || defaultUrl.startsWith("http://"))
        assertTrue(!defaultUrl.contains(" "))
    }

    @Test
    fun `설정 화면이 안내하는 주소와 기본 피드가 같다`() {
        assertEquals(BroadcastRepository.DEFAULT_REMOTE_URL, AppViewModel.DEFAULT_FEED_URL)
    }
}
