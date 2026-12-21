package com.tvmatjip.android.notify

import android.content.Context
import android.content.SharedPreferences

/**
 * 새 맛집 알림 설정값(SharedPreferences). AppViewModel 과 같은 `tvmatjip_prefs` 파일을 쓴다.
 * - `notif_enabled`: 매일 밤 새 맛집 알림 스위치(기본 ON)
 * - `notif_regions`: 알림 관심 시도(권역) 다중선택. 비어 있으면 전체.
 * - `notif_programs`: 알림 관심 프로그램 다중선택. 비어 있으면 전체.
 * - `notif_region`(v0.7~0.8): 예전 단일 관심 지역. 새 설정이 없을 때만 이어받는다.
 * - `last_notified_date`: 마지막으로 알림을 띄운 방영일(YYYY-MM-DD). 중복 알림 방지용.
 */
object NotificationPrefs {

    const val PREFS = "tvmatjip_prefs"
    const val KEY_ENABLED = "notif_enabled"
    const val KEY_REGION = "notif_region"
    const val KEY_REGIONS = "notif_regions"
    const val KEY_PROGRAMS = "notif_programs"
    const val KEY_LAST_DATE = "last_notified_date"
    const val KEY_PERMISSION_ASKED = "notif_permission_asked"
    const val KEY_REMOTE_URL = "remote_url"

    const val DEFAULT_REMOTE_URL = "https://jjeremy1206-dot.github.io/tv-matjip-note/broadcasts.json"

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 기본 ON: 사용자가 끄지 않았으면 매일 밤 알림을 준비한다. */
    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    /** 관심 지역. 저장된 값이 없으면 null(→ 전체). 예전 단일 선택 설정 호환용. */
    fun region(context: Context): String? =
        prefs(context).getString(KEY_REGION, null)?.trim()?.takeIf { it.isNotEmpty() }

    fun setRegion(context: Context, region: String) {
        prefs(context).edit().putString(KEY_REGION, region.trim()).apply()
    }

    /**
     * 관심 시도(권역) 다중선택(v0.9.0). 비어 있으면 전체.
     * `notif_regions` 를 한 번도 저장하지 않았으면 예전 단일 선택(`notif_region`)을 이어받는다.
     */
    fun regions(context: Context): Set<String> {
        val p = prefs(context)
        val stored = p.getStringSet(KEY_REGIONS, null)
        if (stored != null) return stored.cleanSet()
        val legacy = p.getString(KEY_REGION, null)?.trim()
        return if (legacy.isNullOrEmpty() || legacy == "전체") emptySet() else setOf(legacy)
    }

    fun setRegions(context: Context, regions: Set<String>) {
        prefs(context).edit().putStringSet(KEY_REGIONS, regions.cleanSet()).apply()
    }

    /** 관심 프로그램 다중선택(v0.9.0). 비어 있으면 전체. */
    fun programs(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_PROGRAMS, null)?.cleanSet() ?: emptySet()

    fun setPrograms(context: Context, programs: Set<String>) {
        prefs(context).edit().putStringSet(KEY_PROGRAMS, programs.cleanSet()).apply()
    }

    private fun Set<String>.cleanSet(): Set<String> =
        map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun lastNotifiedDate(context: Context): String? =
        prefs(context).getString(KEY_LAST_DATE, null)?.trim()?.takeIf { it.isNotEmpty() }

    fun setLastNotifiedDate(context: Context, dateIso: String) {
        prefs(context).edit().putString(KEY_LAST_DATE, dateIso.trim()).apply()
    }

    /** Android 13+ 알림 권한을 앱 첫 실행에서 한 번만 물어보기 위한 기록. */
    fun wasPermissionAsked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PERMISSION_ASKED, false)

    fun setPermissionAsked(context: Context) {
        prefs(context).edit().putBoolean(KEY_PERMISSION_ASKED, true).apply()
    }

    /**
     * 백그라운드 확인에 쓸 피드 주소. 설정에서 주소를 지웠으면("") 빈 문자열을 그대로 돌려준다.
     * 한 번도 건드리지 않았으면(값 없음) 기본 피드 주소를 쓴다.
     */
    fun remoteUrl(context: Context): String =
        prefs(context).getString(KEY_REMOTE_URL, null)?.trim() ?: DEFAULT_REMOTE_URL
}
