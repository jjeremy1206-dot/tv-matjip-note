# TV맛집노트 (TV Matjip Note) — Android 프로토타입

TV 방송(생방송 투데이·2TV 생생정보·6시 내고향·동네 한 바퀴·생활의 달인·오늘N·전현무계획 등)에
소개된 맛집을 **날짜별로 모아 보고, 찜해 두고, 지도·전화·블로그 후기로 바로 이어 주는** 안드로이드 앱입니다.

- 패키지: `com.tvmatjip.android` / 앱 이름: **TV맛집노트** / 버전 **0.2.1** (versionCode 3)
- Kotlin + Jetpack Compose + Material 3 / minSdk 26, target·compile SDK 35
- 방송 데이터는 코드에 넣지 않고 `app/src/main/assets/broadcasts.json` 에서 읽고,
  **기본 원격 피드** `https://jjeremy1206-dot.github.io/tv-matjip-note/broadcasts.json` 를 내장해
  앱을 열면(그리고 새로고침 버튼을 누르면) 매일 갱신되는 데이터를 자동으로 받아옵니다.
  (오프라인이거나 피드가 깨졌으면 내장 데이터로 조용히 폴백)

---

## 0. 자동 업데이트 배포 (GitHub Actions + GitHub Pages)

| 항목 | 값 |
| --- | --- |
| 저장소 | https://github.com/jjeremy1206-dot/tv-matjip-note (public) |
| 피드(앱 기본값) | https://jjeremy1206-dot.github.io/tv-matjip-note/broadcasts.json |
| 워크플로 | `collector/update-broadcasts.yml` (실행본은 같은 내용을 `.github/workflows/update-broadcasts.yml` 로 저장소에 추가) — 매일 21:00 KST(cron `0 12 * * *`) + 수동 실행 |
| 수집기 | `collector/fetch_broadcasts.py` — `collector/sources.json` 소스 + `collector/inbox/*.json` 병합 → JSON 검증 → `peaceiris/actions-gh-pages@v4` 로 `gh-pages` 브랜치에 배포 |

매일 밤 워크플로가 돕니다.

1. 기존 `public/broadcasts.json` 을 읽고 `collector/sources.json` 의 `enabled=true` 소스와 `collector/inbox/*.json` 을 병합
2. 필수 항목(방영일·방송사·프로그램·상호·지역·출처)과 보관 기간(기본 30일)을 검증
3. 검증 스텝이 JSON 전체를 다시 확인한 뒤 `gh-pages` 브랜치로 배포 → 위 피드 주소가 갱신됨

> 현재 `collector/sources.json` 의 방송사 자동 수집 소스 4개는 모두 `enabled=false` 입니다.
> KBS 생생정보 페이지는 서버가 비정상 호출을 `403` 으로 막고, SBS 생방송 투데이 페이지는
> JS 렌더링 페이지라서 `entry_pattern` 으로 긁을 수 있는 정적 표가 없습니다(2026-12-14 확인).
> 그래서 지금은 **기존 90곳을 유지하면서 갱신 시각만 올리는 상태**이고, 새 회차는
> `collector/inbox/YYYY-MM-DD.json` 에 항목을 넣으면 다음 실행에서 자동 병합됩니다.
>
> `gh-pages` 브랜치에는 현재 `broadcasts.json`(90곳)이 배포되어 있습니다.
> 저장소에 `.github/workflows/update-broadcasts.yml` 을 추가하면 이후에는 Actions 가 매일 자동으로 갱신합니다.

---

## 1. 수록된 실제 방송 정보 (2026-12-01 ~ 12-14, 90곳)

방송사 공개 방송정보와 방송 직후 보도로 **방영일·상호·지역·주소가 확인된 것만** 넣었습니다.
확인되지 않은 전화·가격은 빈칸으로 두었고, 모든 항목에 원문 출처 링크가 붙어 있습니다.

| 방영일 | 곳 수 | 방송사 · 프로그램 |
| --- | --- | --- |
| 2026-12-01 (화) | 4 | KBS 2TV 생생정보 2656회(할매~ 밥 됩니까?·독한 인생), SBS 생방송 투데이 4137회(신촌) |
| 2026-12-02 (수) | 10 | 생생정보 2657회(가격파괴 Why·핫 플레이스 NOW·장PD의 AI 여행기), 생방송 투데이 4138회, KBS 1TV 6시 내고향 8675회 |
| 2026-12-03 (목) | 5 | 생생정보 2658회(결정적 한 수·교통카드면 충분해), 생방송 투데이 4139회(텍사스 바비큐·멕시코 타코) |
| 2026-12-04 (금) | 11 | 생생정보 2659회(新VJ특공대·스타밥집·정읍 쌍화차), 생방송 투데이 4140회, 6시 내고향 8677회 |
| 2026-12-05 (토) | 3 | KBS 1TV 동네 한 바퀴 397회 (충남 홍성) |
| 2026-12-07 (월) | 11 | 생생정보 2660회(맛집 맞수다·성남), SBS 생활의 달인 1058회(띤꾸이), MBC 오늘N, 생방송 투데이 4141회 |
| 2026-12-08 (화) | 9 | 생생정보 2661회(장사의 신·음식 X-파일), 생방송 투데이 4142회, 오늘N 2834회(춘천 손두부), 6시 내고향 8679회 |
| 2026-12-09 (수) | 7 | 생생정보 2662회(다슬기 밥상·고기케이크), 생방송 투데이 4143회, 6시 내고향 8680회, 오늘N |
| 2026-12-10 (목) | 13 | 생생정보 2663회(금산 인삼·은마종합상가·가격파괴 Why), 생방송 투데이 4144회(화성 퓨전 일식), 오늘N |
| 2026-12-11 (금) | 7 | 생생정보 2664회, 생방송 투데이 4145회(맛불 작전), 6시 내고향 8682회, MBN·채널S 전현무계획4 24회, 코미디TV 맛있는 녀석들 593회 |
| 2026-12-12 (토) | 2 | KBS 1TV 동네 한 바퀴 398회 (서울 성동구) |
| 2026-12-13 (일) | 1 | KBS 2TV 1박 2일 시즌4 (대구 서문시장) |
| 2026-12-14 (월) | 7 | 생방송 투데이 4146회, 생생정보 2665회, 생활의 달인 1059회 |

방송사 분포: **KBS 54 · SBS 25 · MBC 8 · MBN 2 · 코미디TV 1**
프로그램 분포: 생생정보 43 · 생방송 투데이 22 · 오늘N 8 · 동네 한 바퀴 5 · 6시 내고향 5 · 생활의 달인 3 ·
전현무계획4 2 · 1박 2일 시즌4 1 · THE 맛있는 녀석들 1

### 데이터 확인 메모

- **12/6(일)** 은 확인된 맛집 방영분이 없어 비워 두었습니다(1박 2일 강화 편은 식당 상호가 공개되지 않음).
  날짜 칩은 12.14 → 12.01 순서로 모두 선택할 수 있고, 12/6을 고르면 "아직 정보가 없어요" 안내가 나옵니다.
- 평일(12/1~12/14 중 월~금)은 모두 **2곳 이상** 수록했습니다(단위 테스트로 검증).
- **수록하지 않은 프로그램과 이유**
  - TV조선 `식객 허영만의 백반기행`: 시즌1이 2026-06-21 353회로 종영 → 12월 신규 방영분 없음(재방송만)
  - tvN `줄 서는 식당`: 2023-01-16 종영 → 12월 신규 방영분 없음
  - MBN `전현무계획4`: 12/11 24회가 시즌 마지막(시즌5는 12/18 시작) → 12/11만 해당, 이미 수록
  - 채널A `서민갑부`(토)·`건강한 식당`: 방송은 있으나 12월 방영분의 식당 상호·주소가 공개 자료로 확인되지 않음
  - EBS: 12월 방영분 중 상호·주소가 확인되는 맛집 소개 프로그램 없음
  - 코미디TV `맛있는 녀석들` 592회(12/4): 매운탕 촬영이었으나 가게 상호가 보도자료에 없어 제외
- MBC 오늘N 회차는 12/8(2834회)만 MBC 클립으로 확인돼 적었고, 나머지 날짜는 회차를 비워 두었습니다(상호·주소·코너는 방송정보 기준 확인).
- 찹쌀프리오(가마솥도너츠)는 고정 매장이 없는 푸드트럭이라 주소 대신 **요일별 위치**를 적었습니다.

---

## 2. 화면과 기능

### 홈 — 날짜별 보기
- 상단 날짜 칩: `전체`, `12.14 (월) · 7`, `12.13 (일) · 1`, … `12.01 (화) · 4` (칩의 숫자는 그 날짜의 수집 건수)
- **방송사 필터 칩**: `방송사 전체`, `SBS`, `KBS`, `MBC`, `MBN`, `코미디TV` — 데이터에 있는 방송사가 자동으로 모두 나옵니다.
- **프로그램 필터 칩**: `프로그램 전체`, `생생정보`, `생방송 투데이`, `오늘N`, `6시 내고향`, `동네 한 바퀴`,
  `생활의 달인`, `전현무계획4`, `1박 2일`, `맛있는 녀석들` — 데이터에 있는 프로그램이 빠짐없이 나오고,
  날짜·방송사와 동시에 걸러집니다.
- 카드: 방송사 배지, 프로그램·회차, 방영일, 가게 이름, 지역·코너, 대표 메뉴, 방송 요약, 찜(별) 버튼
- 상단에 `수집 건수 · 데이터 출처 · 마지막 갱신 시각` 표시

### 상세 보기 — 바텀시트
- 방영일·방송사·프로그램/회차·코너·채널
- **찜하기** 버튼(가보고 싶은 맛집 저장)
- **📝 블로그 후기 (사진·메뉴)** — 방송 화면이 없어도 사진과 메뉴판을 바로 볼 수 있는 버튼
  - `blogUrl`(확인된 후기·방송정리 블로그 글)이 있으면 그 글로 바로 이동
  - 없으면 **네이버 블로그 모바일 검색** `https://m.search.naver.com/search.naver?where=blog&query=<상호>+<지역>+<프로그램>` 으로 이동
  - **[네이버 블로그 후기 검색]** 버튼은 어떤 가게에서나 항상 함께 눌러 바로 검색할 수 있습니다
- 대표 메뉴 / 가격 메모
- **주소 + 복사 버튼**
- **전화번호 + `ACTION_DIAL` 전화 걸기**
- **[네이버 지도] [카카오] [구글]** — 앱 스킴(`nmap://`, `kakaomap://`)을 먼저 시도하고, 앱이 없으면 웹 검색으로 폴백
- 방송 소개, **출처 링크 열기**, 정보 확인일

### 검색 탭
- 가게명·지역·메뉴·프로그램·코너·주소를 한 번에 검색 (대소문자 무시) + 방송사·프로그램 필터 동시 적용
- 예: `성수`, `족발`, `오늘N`, `원주`

### 찜 탭
- 별표한 맛집만 모아 보기. 앱을 껐다 켜도 유지(SharedPreferences)

### 설정 탭 — 원격 JSON 동기화
- **데이터 상태**: 출처(내장/원격 캐시/방금 갱신), 마지막 갱신 시각, 수집 건수, 수록 방영일
- **원격 JSON 피드 주소**: 앱에 기본값(`https://jjeremy1206-dot.github.io/tv-matjip-note/broadcasts.json`)이 들어 있어 따로 입력하지 않아도 됩니다.
  - 앱을 열면 조용히(스낵바 없이) 최신 피드를 확인하고, 새로고침 버튼을 누르면 결과를 스낵바로도 알려 줍니다.
  - `저장 후 새로고침` / `기본 피드 주소로 되돌리기` / `원격 주소 지우고 내장 데이터로 되돌리기`
  - 성공: 원격 데이터로 교체 + 내부 저장소(`filesDir/broadcasts_remote.json`)에 캐시
  - 실패/오프라인/주소 없음: **내장 `assets/broadcasts.json` 으로 조용히 폴백**
- 상단 앱바의 새로고침 버튼도 같은 동작

---

## 3. 코드 구조

```
tv-matjip-android/
├── .github/workflows/update-broadcasts.yml # 실제 실행되는 워크플로(매일 21:00 KST → gh-pages)
├── app/src/main/
│   ├── assets/broadcasts.json               # 방송 데이터(피드 스키마 v1, 90곳)
│   ├── java/com/tvmatjip/android/
│   │   ├── MainActivity.kt
│   │   ├── data/BroadcastItem.kt            # @Serializable 모델(BroadcastItem, BroadcastFeed, blogUrl)
│   │   ├── data/BroadcastFilters.kt         # 날짜·방송사·프로그램·검색·정렬 (순수 로직, 테스트 대상)
│   │   ├── data/BroadcastRepository.kt      # assets 로드, 원격 캐시, 폴백
│   │   ├── data/RemoteFeedLoader.kt         # 원격 HTTP 다운로드(Context 무관, 테스트 대상)
│   │   ├── ui/AppViewModel.kt               # 상태(피드·날짜/방송사/프로그램 필터·찜·원격URL·메시지)
│   │   ├── ui/TvMatjipApp.kt                # Scaffold + 하단 탭 + 상세 시트
│   │   ├── ui/screens/                      # Home / Search / Favorites / Settings
│   │   ├── ui/components/                   # 카드, 배지, 상세 시트(블로그 버튼 포함)
│   │   └── util/Links.kt                    # 전화·지도·블로그 검색·클립보드
│   └── res/                                 # 테마, 런처 아이콘(벡터 어댑티브)
├── app/src/test/java/.../data/              # BroadcastFilters/AssetsFeed/RemoteFeedLoader 테스트
├── app/src/test/java/.../util/LinksTest.kt  # 네이버 블로그 검색 주소 생성 테스트
├── collector/                               # 무료 자동 수집 파이프라인(GitHub Actions + Pages)
│   ├── fetch_broadcasts.py                  # 스키마에 blogUrl 선택 필드 반영
│   ├── sources.json
│   ├── inbox/                               # 수동 확인 항목 투입구
│   ├── update-broadcasts.yml
│   ├── README.md
│   └── tests/                               # 수집기 테스트 6개(네트워크 불필요)
├── public/broadcasts.json                   # Pages 로 배포되는 데이터 사본(앱 assets와 동일)
└── README.md
```

### 데이터 스키마에 추가된 필드

```json
{
  "id": "sbs-lifemaster-1058-ddinggui",
  "airDate": "2026-12-07",
  "broadcaster": "SBS",
  "program": "생활의 달인",
  "restaurant": "띤꾸이",
  "blogUrl": "https://aladum.com/lifemaster-1058-ddinggui-sinsa/"
}
```

- `blogUrl` 은 **선택 필드**(기본 `""`). 비어 있으면 앱이 네이버 블로그 모바일 검색으로 대신 연결합니다.
- 수집기(`collector/fetch_broadcasts.py`)도 같은 필드를 읽고, `http(s)://` 가 아닌 값은 버립니다.

---

## 4. 빌드와 검증

```bash
export JAVA_HOME=/workspace/.toolchain/jdk17
export ANDROID_HOME=/workspace/.toolchain/sdk

./gradlew --no-daemon :app:assembleDebug          # APK
./gradlew --no-daemon :app:testDebugUnitTest      # 단위 테스트
python3 collector/tests/test_fetch_broadcasts.py  # 수집기 테스트
```

이 저장소에서 확인한 결과(2026-12-14):

| 항목 | 결과 |
| --- | --- |
| `:app:assembleDebug` | **BUILD SUCCESSFUL** — `app-debug.apk` 16.7MB, versionCode 3 / versionName 0.2.1 |
| APK 서명 | **`$HOME/.android/debug.keystore`**(CN=Android Debug, SHA-256 `6D:A2:3E:…:BB:B0`) 로 서명 확인(apksigner) |
| 단위 테스트 | **37개 통과 / 0 실패** — 내장 JSON 파싱·필수 필드·blogUrl 형식·12/1~14 수록 범위·평일 2곳 이상, 날짜/방송사/프로그램/검색/정렬/칩 라벨, 블로그 검색 URL 인코딩, 원격 HTTP(200·404·깨진 JSON·연결 실패), 원격 스키마 확장 대응, 기본 피드 URL 형식 |
| 수집기 테스트 | **6개 통과** — 소스 파싱, 인박스 병합, blogUrl 보존·비정상 값 제거, 만료 정리, 정렬, dry-run, 소스 실패 시 기존 데이터 보존 |
| 산출물 | `downloads/tv-matjip-android-debug.apk`, `downloads/tv-matjip-android.zip` |

> 메모: 메모리 4GB 환경에서 Gradle 데몬이 OOM 으로 죽는 문제가 있어
> `gradle.properties` 에 `-Xmx1024m`, `kotlin.compiler.execution.strategy=in-process`,
> `org.gradle.workers.max=1` 을 두고 `--no-daemon` 으로 빌드합니다.

---

## 5. 알려진 한계

- 방송 직후 가게 정보(영업시간·메뉴·가격)는 바뀔 수 있습니다. 앱도 "방문 전 전화 확인"을 안내합니다.
- 블로그 후기 글은 방송 직후 작성된 것이라 **광고·협찬 글일 수 있습니다.** 앱은 확인된 글 주소만 넣고,
  나머지는 네이버 블로그 검색으로 넘깁니다.
- 자동 수집은 방송사 페이지 구조에 의존합니다. 사이트 개편 시 `collector/sources.json` 의
  `entry_pattern` 을 고쳐야 하며, 그 전까지는 인박스(`collector/inbox/`)로 보완합니다.
- 방송에서 상호를 공개하지 않은 회차는 자동 수집 대상이 아닙니다(추측 금지 원칙).
- 앱은 프로토타입이라 로그인·서버 푸시·리뷰 작성 기능이 없습니다. 데이터만 원격으로 갱신합니다.
