package com.tvmatjip.android.screenshots

import android.Manifest
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.tvmatjip.android.notify.NotificationPrefs
import com.tvmatjip.android.ui.AppViewModel
import com.tvmatjip.android.ui.FeedCategory
import com.tvmatjip.android.ui.TvMatjipApp
import com.tvmatjip.android.ui.theme.TvMatjipTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * Play 스토어 등록용 폰 스크린샷(store/screenshots/phone 폴더의 PNG 6장: 01·02·04·05·06·07).
 *
 * - 에뮬레이터·실기기 없이 **실제 앱 화면**(TvMatjipApp + 실제 AppViewModel + 번들/원격 2,253곳 데이터)을
 *   JVM Compose 렌더러(Robolectric 네이티브 그래픽 + Roborazzi)로 그대로 렌더해 캡처한다(가짜 목업 아님).
 * - 화면 설정: 432dp × 768dp · 400dpi → 1080 × 1920 px (9:16).
 * - 기기 안의 실제 화면 상태(원격 피드 갱신 완료, 빈 화면·토스트·키보드 없음)를 그대로 찍는다.
 * - 앱 프로덕션 코드는 한 줄도 바꾸지 않는다. 이 테스트는 `-PscreenshotTests` 를 붙였을 때만 컴파일된다.
 * - 캡처 결과는 RGBA PNG 이므로 `python3 store/process_screenshots.py` 로 알파를 제거해 24비트 RGB PNG 로 저장한다.
 *
 * 실행: ./gradlew --no-daemon testDebugUnitTest --tests "com.tvmatjip.android.screenshots.StoreScreenshotsTest" -PscreenshotTests
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w432dp-h768dp-400dpi")
class StoreScreenshotsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun outputFile(name: String): File {
        val storeDir = listOf(File("../store"), File("store"), File("../../store"))
            .first { it.isDirectory }
        val dir = File(storeDir, "screenshots/phone").apply { mkdirs() }
        return File(dir, name)
    }

    /**
     * 실제 AppViewModel 을 만든다.
     * - 알림 권한은 허용된 상태로 두고(설정 화면에 빨간 권한 경고가 뜨지 않게), 첫 실행 권한 요청은 건너뛴다.
     * - init 이 ① 원격 캐시 → ② 내장 assets/broadcasts.json(2,253곳) 순으로 읽고
     *   ③ 기본 원격 피드를 실제로 받아오는 것까지 기다린 뒤, 안내 스낵바 문구를 비운다.
     */
    private fun prepareViewModel(): AppViewModel {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        NotificationPrefs.setPermissionAsked(app)
        NotificationPrefs.setEnabled(app, true)
        val vm = AppViewModel(app)
        waitForFeed(vm)
        vm.consumeMessage()
        return vm
    }

    private fun waitForFeed(vm: AppViewModel) {
        val deadline = System.currentTimeMillis() + 45_000
        var sawRefreshLoading = false
        while (System.currentTimeMillis() < deadline) {
            ShadowLooper.idleMainLooper()
            if (vm.feed.items.isNotEmpty() && vm.loading) sawRefreshLoading = true
            if (vm.feed.items.isNotEmpty() && !vm.loading) {
                if (vm.dataSource == AppViewModel.DataSource.REMOTE_FRESH) break
                if (sawRefreshLoading) break // 원격 갱신 시도가 끝남(실패 시 내장 데이터 유지)
            }
            Thread.sleep(100)
        }
        ShadowLooper.idleMainLooper()
        println("FEED items=${vm.feed.items.size} source=${vm.dataSource} loading=${vm.loading} label=${vm.dataSourceLabel}")
    }

    private fun pump(millis: Long = 1_000) {
        val deadline = System.currentTimeMillis() + millis
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(200)
            ShadowLooper.idleMainLooper()
            composeRule.waitForIdle()
        }
    }

    private fun captureTo(file: File, name: String) {
        composeRule.waitForIdle()
        pump(1_200)
        captureScreenRoboImage(file.absolutePath)
        val bmp = BitmapFactory.decodeFile(file.absolutePath)
        println("CAPTURED $name ${bmp?.width}x${bmp?.height} ${file.length()} bytes -> ${file.absolutePath}")
    }

    private fun capture(name: String) = captureTo(outputFile(name), name)

    private val verticalScrollable =
        SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    // ── 01. 홈 — 방송·유튜브 최근 목록 (서울 선택) ─────────────────────────────
    @Test
    fun capture01_home() {
        val vm = prepareViewModel()
        // 지역 칩 '서울' 하나만 적용: 최근 방영순 상위 카드들이 전화·대표메뉴·요약이 모두 채워진 가게로 나온다.
        vm.selectedRegion = "서울"
        composeRule.setContent { TvMatjipTheme { TvMatjipApp(viewModel = vm) } }
        capture("01-home.png")
    }

    // ── 02. 홈 — 내 주변 거리순 ON (서울 시청 좌표 기준) ─────────────────────────
    @Test
    fun capture02_nearby() {
        val vm = prepareViewModel()
        // 공공장소 좌표(서울특별시청) 고정 — 개인 위치를 쓰지 않는다.
        vm.enableNearby(37.5665, 126.9780)
        vm.consumeMessage()
        composeRule.setContent { TvMatjipTheme { TvMatjipApp(viewModel = vm) } }
        capture("02-nearby.png")
    }

    // 03-map.png 은 넣지 않는다: 지도 탭은 Leaflet+OSM 타일을 WebView 로 그리는데, JVM(Robolectric)
    // 렌더에서는 WebView 내용이 빈 배경으로만 나와 실제 지도 타일·마커가 찍히지 않는다
    // (probe 캡처로 확인). 회색/빈 타일을 스토어에 올리지 않기 위해 제외했고, 에뮬레이터·실기기에서
    // 다시 캡처해야 한다. 08-widget.png 도 런처 환경이 없어 제외했다.

    // ── 04. 가게 상세 바텀시트 (전화·대표메뉴·주소·블로그 후기·지도 버튼) ─────────
    @Test
    fun capture04_detail() {
        val vm = prepareViewModel()
        vm.selectedRegion = "서울"
        composeRule.setContent { TvMatjipTheme { TvMatjipApp(viewModel = vm) } }
        composeRule.waitForIdle()
        // 최신 방영(2026-12-20 유튜브 쯔양) 서울 강동구 '굴한마당' — 전화·메뉴·가격·주소·요약이 모두 있다.
        composeRule.onNodeWithText("굴한마당").performClick()
        composeRule.waitForIdle()
        capture("04-detail.png")
    }

    // ── 05. 미쉐린 탭 — 빕 구르망 · 서울 ───────────────────────────────────────
    @Test
    fun capture05_michelin() {
        val vm = prepareViewModel()
        vm.feedCategory = FeedCategory.MICHELIN
        vm.selectedGrade = "빕 구르망"
        vm.selectedCity = "서울"
        composeRule.setContent { TvMatjipTheme { TvMatjipApp(viewModel = vm) } }
        capture("05-michelin.png")
    }

    // ── 06. 검색 탭 — '국수' 검색 결과 ───────────────────────────────────────────
    @Test
    fun capture06_search() {
        val vm = prepareViewModel()
        vm.query = "국수"
        composeRule.setContent { TvMatjipTheme { TvMatjipApp(viewModel = vm) } }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("검색", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        capture("06-search.png")
    }

    // ── 07. 설정 — 관심 알림 (시도·프로그램 다중선택 + 알림 스위치 ON) ────────────
    @Test
    fun capture07_alert() {
        val vm = prepareViewModel()
        listOf("서울", "인천", "경기").forEach { vm.toggleNotificationRegion(it) }
        listOf("생방송 투데이", "2TV 생생정보").forEach { vm.toggleNotificationProgram(it) }
        composeRule.setContent { TvMatjipTheme { TvMatjipApp(viewModel = vm) } }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("설정", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        // '매일 밤 새 맛집 알림' 카드(스위치 + 관심 조건)가 화면 가득 보이도록 스크롤한다.
        composeRule.onNodeWithText("관심 알림 조건 (여러 개 선택 가능)").performScrollTo()
        composeRule.waitForIdle()
        val scrollables = composeRule.onAllNodes(verticalScrollable).fetchSemanticsNodes().size
        println("VERTICAL SCROLLABLES: $scrollables")
        composeRule.onAllNodes(verticalScrollable)[0].performTouchInput {
            swipe(
                start = Offset(centerX, top + height * 0.42f),
                end = Offset(centerX, top + height * 0.30f),
                durationMillis = 500
            )
        }
        composeRule.waitForIdle()
        capture("07-alert.png")
    }
}
