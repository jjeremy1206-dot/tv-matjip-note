package com.tvmatjip.android.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.tvmatjip.android.data.BroadcastItem

/**
 * 전화·지도·출처 링크 연결. 앱이 없으면 웹으로 폴백한다.
 */
object Links {

    private const val APP_NAME = "com.tvmatjip.android"

    /** GitHub Pages 에 배포한 개인정보처리방침 주소. */
    const val PRIVACY_POLICY_URL = "https://jjeremy1206-dot.github.io/tv-matjip-note/privacy.html"

    fun searchQuery(item: BroadcastItem): String =
        listOf(item.restaurant, item.address.ifBlank { item.region })
            .filter { it.isNotBlank() }
            .joinToString(" ")

    fun openUrl(context: Context, url: String): Boolean {
        if (url.isBlank()) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /** 설정의 '개인정보처리방침 보기' — 기본 브라우저로 방침 페이지를 연다. */
    fun openPrivacyPolicy(context: Context): Boolean = openUrl(context, PRIVACY_POLICY_URL)

    /** 전화 앱을 연다(발신은 사용자가 누른다). */
    fun dial(context: Context, phone: String): Boolean {
        val normalized = phone.replace(" ", "").replace("-", "")
        if (normalized.isBlank()) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$normalized"))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openNaverMap(context: Context, item: BroadcastItem): Boolean {
        val query = Uri.encode(searchQuery(item))
        val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse("nmap://search?query=$query&appname=$APP_NAME"))
        appIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opened = runCatching { context.startActivity(appIntent); true }.getOrDefault(false)
        if (opened) return true
        return openUrl(context, "https://map.naver.com/p/search/$query")
    }

    fun openKakaoMap(context: Context, item: BroadcastItem): Boolean {
        val query = Uri.encode(searchQuery(item))
        val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse("kakaomap://search?q=$query"))
        appIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opened = runCatching { context.startActivity(appIntent); true }.getOrDefault(false)
        if (opened) return true
        return openUrl(context, "https://map.kakao.com/link/search/$query")
    }

    fun openGoogleMap(context: Context, item: BroadcastItem): Boolean {
        val query = Uri.encode(searchQuery(item))
        return openUrl(context, "https://www.google.com/maps/search/?api=1&query=$query")
    }

    /**
     * 네이버 블로그 모바일 검색 주소. 사진과 메뉴판이 바로 뜨는 화면으로 보낸다.
     * 예: https://m.search.naver.com/search.naver?where=blog&query=성수족발+서울+성동구+동네+한+바퀴
     */
    fun naverBlogSearchUrl(item: BroadcastItem): String =
        "https://m.search.naver.com/search.naver?where=blog&query=" +
            encodeQuery(blogSearchQuery(item))

    /** 검색어: 상호 + 지역 (+ 방송 프로그램). */
    fun blogSearchQuery(item: BroadcastItem): String =
        listOf(item.restaurant, item.region, item.program)
            .filter { it.isNotBlank() }
            .joinToString(" ")

    /** 확인된 블로그 후기 글이 있으면 그 글로, 없으면 네이버 블로그 검색으로 연다. */
    fun openBlog(context: Context, item: BroadcastItem): Boolean =
        openUrl(context, item.blogUrl.ifBlank { naverBlogSearchUrl(item) })

    /** 네이버 블로그 후기 검색을 연다. */
    fun openNaverBlogSearch(context: Context, item: BroadcastItem): Boolean =
        openUrl(context, naverBlogSearchUrl(item))

    private fun encodeQuery(text: String): String =
        java.net.URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    fun copy(context: Context, text: String, label: String = "주소"): Boolean {
        if (text.isBlank()) return false
        return runCatching {
            val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            manager.setPrimaryClip(ClipData.newPlainText(label, text))
            true
        }.getOrDefault(false)
    }
}
