# TV맛집노트 (TV Matjip Note) — Android 프로토타입

TV 방송(생방송 투데이·2TV 생생정보·6시 내고향·동네 한 바퀴·생활의 달인·오늘N·전현무계획 등)에
소개된 맛집을 **날짜별로 모아 보고, 찜해 두고, 지도·전화·블로그 후기로 바로 이어 주는** 안드로이드 앱입니다.

- 패키지: `com.tvmatjip.android` / 앱 이름: **TV맛집노트** / 버전 **0.9.0** (versionCode 16)
- Kotlin + Jetpack Compose + Material 3 / minSdk 26, target·compile SDK 36 (AGP 8.10.1 · Gradle 8.11.1 · Kotlin 2.0.21)
- **v0.9.0 기능**:
  - **관심 알림**: 설정에서 관심 시도(8개 권역)와 프로그램을 여러 개 선택해 저장하고, `NewBroadcastWorker`가 조건에 맞는 새 맛집만 알림(미선택 시 기존처럼 전체 알림, 알림 제목에 조건 표시 "관심 지역 새 맛집 3곳 — 인천 · 생방송 투데이").
  - **내 주변 거리순**: 홈의 "내 주변 거리순으로 보기" 토글. 버튼을 눌렀을 때만 대략적 위치(`ACCESS_COARSE_LOCATION`, FINE 미사용) 권한을 요청하고, 하버사인 거리로 정렬(같은 좌표는 최근 방송일순). 거리는 "약 1.2km" / 1km 미만은 "약 500m 이내"로 표시, 위치는 기기 안에서만 계산·서버 미전송, 권한 거부 시 지역 칩으로 대체 안내.
  - **홈 위젯(Jetpack Glance)**: 최근 방송 맛집 3곳과 실제 방송일("최근 방송 맛집 · 12월 20일") 표시. 위젯은 원격 JSON을 직접 받지 않고 앱이 받아 둔 로컬 캐시를 읽으며, 앱 데이터 갱신(밤 WorkManager·앱 새로고침) 때 함께 갱신. 탭하면 앱 홈으로 열림.
- **Play Store 출시 준비(v0.7.1)**: compileSdk·targetSdk 를 36(Android 16)으로 올렸습니다. 지도 타일을 앱 배포가 제한되는 OpenStreetMap 재단 공개 타일에서 **OpenStreetMap France(osmfr)** 무료 타일로 바꾸고(출처 표기 · 앱 식별 User-Agent `TVMatjipNote/0.7.1` · WebView 캐시 `LOAD_DEFAULT`), 저장소 밖 업로드 키(`/workspace/.keys/tv-matjip-upload.jks`)로 서명한 `.aab`(Play App Bundle)를 만듭니다.
- **새 맛집 알림(v0.7.0)**: 유료 서버·FCM 없이 WorkManager 주기 작업이 매일 밤 21:40(KST) 이후 원격 피드를 확인해, 새 방영일이 올라오면 로컬 알림(NotificationCompat)을 띄웁니다. 설정에서 스위치(기본 ON)·알림 관심 지역·`지금 새 맛집 확인 / 테스트 알림` 버튼을 제공합니다. 알림을 탭하면 그 방영일 목록으로 이동합니다.
- **지도 위치 안내(v0.7.0)**: 지도 탭 상단에 “일부 위치는 동·구 단위 근사값이라 실제 가게와 차이가 있을 수 있어요” 안내를 넣고, `coordPrecision` 이 `exact` 가 아닌 마커 카드·상세 화면에는 "대략적 위치" 표시를 붙입니다.
- **지도 탭(v0.6.0)**: 앱에 내장한 **Leaflet 1.9.4 + MarkerCluster 1.5.3** + OpenStreetMap France(osmfr) 타일을 `WebView` 로 띄워 전국 방송 맛집을 마커·클러스터로 표시(API 키·유료 결제 없음). `broadcasts.json` 의 위경도(`lat`·`lng`)를 사용합니다.
- Google AdMob 하단 배너 광고 (`play-services-ads 23.6.0`) — 실 ID 전까지는 Google 공식 테스트 ID
- 방송 데이터는 코드에 넣지 않고 `app/src/main/assets/broadcasts.json` 에서 읽고,
  **기본 원격 피드** `https://jjeremy1206-dot.github.io/tv-matjip-note/broadcasts.json` 를 내장해
  앱을 열면(그리고 새로고침 버튼을 누르면) 매일 갱신되는 데이터를 자동으로 받아옵니다.
  (오프라인이거나 피드가 깨졌으면 내장 데이터로 조용히 폴백)

---

## 0. 배포와 자동 업데이트 (GitHub Pages)

| 항목 | 값 |
| --- | --- |
| 저장소 | https://github.com/jjeremy1206-dot/tv-matjip-note (public) |
| 피드(앱 기본값) | https://jjeremy1206-dot.github.io/tv-matjip-note/broadcasts.json |
| 개인정보처리방침 | https://jjeremy1206-dot.github.io/tv-matjip-note/privacy.html (`public/privacy.html` → `gh-pages` 루트) |
| Pages 설정 | `Deploy from a branch` → `gh-pages` /(root) |
| 배포된 브랜치 | `gh-pages` — `broadcasts.json`(2026-12-18 기준 1,687곳, 위경도 `lat`·`lng` 포함) + `.nojekyll` + `privacy.html` |
| 지오코딩 | `collector/geocode_broadcasts.py` — OpenStreetMap Nominatim(초당 1건 제한)으로 주소 → 위경도, 결과는 `collector/geocode_cache.json` 에 캐시 |
| 수집기 | `collector/fetch_broadcasts.py` — `collector/sources.json` 소스 + `collector/inbox/*.json` 병합 → 필수 항목·보관 기간(30일) 검증 → `public/broadcasts.json` 갱신 |

**자동 업데이트 방식:** 피클(Pickle) 예약 작업이 매일 **21:15(KST)** 에
① 그날 방영분을 조사해 `collector/inbox/YYYY-MM-DD.json` 에 넣고
② `fetch_broadcasts.py` 로 기존 데이터와 병합한 뒤
③ `gh-pages` 브랜치에 `broadcasts.json` 을 푸시합니다.
Pages 가 그 브랜치를 바라보고 있으므로 위 피드 주소가 바로 갱신됩니다.

`collector/update-broadcasts.yml` 은 같은 일을 GitHub Actions 로 돌리고 싶을 때 쓰는 워크플로 원본입니다
(저장소에 `.github/workflows/update-broadcasts.yml` 로 넣으면 매일 21:00 KST 자동 실행 + 수동 실행).
현재 이 저장소에는 등록하지 않았고, 예약 작업이 그 역할을 대신합니다.

> 현재 `collector/sources.json` 의 방송사 자동 수집 소스 4개는 모두 `enabled=false` 입니다.
> KBS 생생정보 페이지는 서버가 비정상 호출을 `403` 으로 막고, SBS 생방송 투데이 페이지는
> JS 렌더링 페이지라서 `entry_pattern` 으로 긁을 수 있는 정적 표가 없습니다(2026-12-14 확인).
> 그래서 새 회차는 `collector/inbox/YYYY-MM-DD.json` 으로 넣습니다(위 예약 작업이 이 일을 합니다).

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
- **상단 날짜 선택 버튼(v0.3.0)**: 달력 아이콘과 `전체 날짜` 또는 `2026-12-18 (금) · 17곳` 을 보여 주고, 누르면 **월간 달력 바텀시트**가 열립니다.
  - `<` / `>` 로 데이터가 있는 달(2026년 1월~12월)을 이동
  - 방영 데이터가 있는 날짜는 날짜 아래에 방영 건수 배지, 없는 날짜는 흐리게 비활성
  - 날짜를 누르면 그 날짜로 바로 필터링되고 달력이 닫힘 / 하단 **전체 날짜 보기** 로 날짜 필터 해제
  - 오늘 날짜는 테두리로 표시
- **지역 필터 칩 (v0.4.0)**: `전체`, `서울`, `인천`, `경기`, `강원`, `충청`, `전라`, `경상`, `제주`
  - `region`("서울 종로구", "전남광주 목포시" 등)을 먼저 보고, 비어 있으면 `address` 앞부분으로 8개 권역을 판단합니다.
    (대전·세종·충북·충남 → 충청 / 광주·전북·전남·전남광주 → 전라 / 부산·울산·대구·경북·경남 → 경상)
  - 2026-12-18 데이터 1,687곳 분포: 서울 514 · 경기 359 · 경상 241 · 충청 173 · 전라 163 · 인천 113 · 강원 103 · 제주 21 (분류 안 되는 항목이 생기면 `기타` 칩이 데이터에 있을 때만 추가됨)
  - 날짜·방송사·프로그램 필터와 **AND** 로 함께 걸러지고, 결과는 `derivedStateOf` 로 캐시해 1,687곳에서도 다시 계산이 필터 변경 시에만 일어납니다.
- **방송사 필터 칩**: `방송사 전체`, `SBS`, `KBS`, `MBC`, `MBN`, `코미디TV` — 데이터에 있는 방송사가 자동으로 모두 나옵니다.
- **프로그램 필터 칩**: `프로그램 전체`, `생생정보`, `생방송 투데이`, `오늘N`, `6시 내고향`, `동네 한 바퀴`,
  `생활의 달인`, `전현무계획4`, `1박 2일`, `맛있는 녀석들` — 데이터에 있는 프로그램이 빠짐없이 나오고,
  날짜·방송사·지역과 동시에 걸러집니다.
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

### 지도 탭 (v0.6.0) — 전국 방송 맛집 지도
- 하단 탭 바: `홈` · **`지도`** · `검색` · `찜` · `설정`
- **무료 지도**: Android `WebView` + 앱에 내장한 **Leaflet 1.9.4** + **MarkerCluster 1.5.3** (`app/src/main/assets/map.html`, `assets/map/leaflet.js` 등) + **OpenStreetMap France(osmfr) 타일** (`https://{s}.tile.openstreetmap.fr/osmfr/{z}/{x}/{y}.png`, 출처 `© OpenStreetMap contributors · Tiles OpenStreetMap France`). API 키·유료 결제가 필요 없습니다. (v0.7.1 에서 재단 공개 타일에서 교체 — 아래 ‘지도 타일’ 메모 참고)
- 좌표(`lat`·`lng`)가 있는 방송 맛집을 코랄 원형 마커로 표시하고, 가까운 곳은 숫자 클러스터로 묶습니다. 마커·클러스터를 탭하면 확대/펼침.
- **상단 토글**: `전체 보기` ↔ `현재 필터 적용` — 홈의 날짜·지역·방송사·프로그램 필터를 그대로 적용하고, 적용 중이면 어떤 필터인지 한 줄로 보여 줍니다.
- **지역 점프 칩**: `전국` `서울` `인천` `경기` `강원` `충청` `전라` `경상` `제주` — 누르면 해당 권역으로 지도를 옮깁니다.
- **마커 요약 카드**(팝업): 방송사·프로그램, 가게 이름, 방영일(요일)·지역, 대표 메뉴, 주소 + 버튼 3개
  - `상세 보기` → 앱의 상세 바텀시트(메뉴·가격·전화·블로그·출처·찜)
  - `네이버 지도` → 네이버 지도 앱/웹으로 길찾기 검색
  - `☆ 찜하기` → 찜 토글(지도 위치·열린 카드 유지, 마커가 금색 ★ 로 바뀜)
- 좌표를 찾지 못한 항목은 지도에 표시하지 않고 그 수를 안내합니다(목록·검색·찜 화면에는 그대로 보임).
- 외부 링크(© OpenStreetMap 등)는 WebView 안에서 열지 않고 기본 브라우저로 넘깁니다.
- 좌표 데이터: 1,687곳 중 **1,687곳 전부** 확보 (정확한 번지·건물 420 · 도로 중심 755 · 동·읍·면 129 · 시군구 379 · 시도 4) — 수집기 안내는 `collector/README.md`, 주소별 정밀도는 `collector/geocode_cache.json`.
- **위치 근사값 안내 (v0.7.0)**: 지도 위 상단에 `📍 일부 위치는 동·구 단위 근사값이라 실제 가게와 차이가 있을 수 있어요` 안내 배너를 항상 보여 주고(근사 좌표가 있으면 `(N곳 대략적 위치)` 를 덧붙임), 마커 요약 카드에서는 `coordPrecision` 이 `exact` 가 아닌 경우(예: `street`·`dong`·`region`·`sido`)에 연노랑 `📍 대략적 위치 · 동·구 단위 근사값` 배지를 붙입니다. 앱의 상세 화면 주소 아래에도 같은 안내가 나옵니다. 정밀도 값이 없으면 모르는 값이므로 표시를 붙이지 않습니다.

### 검색 탭
- 가게명·지역·메뉴·프로그램·코너·주소를 한 번에 검색 (대소문자 무시) + 방송사·프로그램·지역 필터 동시 적용
- 예: `성수`, `족발`, `오늘N`, `원주`

### 찜 탭
- 별표한 맛집만 모아 보기. 앱을 껐다 켜도 유지(SharedPreferences)

### 설정 탭 — 원격 JSON 동기화
- **데이터 상태**: 출처(내장/원격 캐시/방금 갱신), 마지막 갱신 시각, 수집 건수, 수록 방영일
- **매일 밤 새 맛집 알림 (v0.7.0)** — 설정 화면 맨 위 카드:
  - **매일 밤 새 맛집 알림** 스위치: 기본 **ON**. 끄면 예약된 WorkManager 작업을 취소하고, 켜면 다시 예약합니다(Android 13+ 에서 권한이 없으면 켜는 순간 `POST_NOTIFICATIONS` 권한을 요청).
  - **알림 관심 지역**: `전체` · `서울` · `인천` · `경기` · `강원` · `충청` · `전라` · `경상` · `제주` 칩. 처음 설정을 열 때 값이 없으면 그때의 홈 지역 필터(없으면 `전체`)를 기본값으로 저장합니다.
  - **지금 새 맛집 확인 / 테스트 알림** 버튼: 지금 바로 원격 피드를 확인해서 알림을 한 번 띄워 보여 줍니다. 새 방영일이 있으면 실제 새 맛집 알림으로 보내고(마지막 알림 날짜도 기록), 새 방영일이 없으면 최신 방영일 기준 테스트 알림을 띄웁니다(기록은 그대로).
  - 알림 권한이 없으면 카드에 경고와 `알림 권한 허용`(또는 `기기 알림 설정 열기`) 버튼을 보여 줍니다.
- **원격 JSON 피드 주소**: 앱에 기본값(`https://jjeremy1206-dot.github.io/tv-matjip-note/broadcasts.json`)이 들어 있어 따로 입력하지 않아도 됩니다.
  - 앱을 열면 조용히(스낵바 없이) 최신 피드를 확인하고, 새로고침 버튼을 누르면 결과를 스낵바로도 알려 줍니다.
  - `저장 후 새로고침` / `기본 피드 주소로 되돌리기` / `원격 주소 지우고 내장 데이터로 되돌리기`
  - 성공: 원격 데이터로 교체 + 내부 저장소(`filesDir/broadcasts_remote.json`)에 캐시
  - 실패/오프라인/주소 없음: **내장 `assets/broadcasts.json` 으로 조용히 폴백**
- 상단 앱바의 새로고침 버튼도 같은 동작
- **개인정보처리방침 (v0.5.0)**: `개인정보처리방침` 카드의 **개인정보처리방침 보기** 버튼을 누르면 기본 브라우저로
  https://jjeremy1206-dot.github.io/tv-matjip-note/privacy.html 이 열립니다. 방침 전문은 `public/privacy.html`(→ `gh-pages` 루트).
  v0.5.0 에서 **Google AdMob 광고 게재, 광고 식별자(ADID), 맞춤형 광고 거부 방법** 고지를 추가했습니다(5번 섹션).

### 하단 배너 광고 — Google AdMob (v0.5.0)
- **위치**: 홈 화면(`HomeScreen`) 최하단, 하단 탭 바 바로 위. 목록·빈 화면은 `Modifier.weight(1f)` 로 배너 위 공간만 쓰므로 **콘텐츠를 가리지 않습니다**.
- **구성**: `ui/components/AdBanner.kt`(AdView 320×50, 화면이 사라지면 `destroy()`) · `ads/AdsConfig.kt`(BuildConfig 값·형식 검사) · `AndroidManifest.xml`(`com.google.android.gms.ads.APPLICATION_ID` 메타데이터, `com.google.android.gms.permission.AD_ID`).
- **ID 교체 방법** (릴리스 빌드에 바로 반영, 우선순위 순):
  1. `local.properties` (저장소에 올라가지 않음 — 권장) 에 `ADMOB_APP_ID=ca-app-pub-…~…`, `ADMOB_BANNER_ID=ca-app-pub-…/…`
  2. `gradle.properties` 또는 `-PADMOB_APP_ID=… -PADMOB_BANNER_ID=…`
  3. 위가 모두 비어 있으면 **Google 공식 테스트 ID** 기본값: 앱 `ca-app-pub-3940256099942544~3347511713`, 배너 `ca-app-pub-3940256099942544/6300978111`
- `./gradlew :app:generateDebugBuildConfig` 후 `app/build/generated/source/buildConfig/debug/com/tvmatjip/android/BuildConfig.java` 의 `ADMOB_APP_ID`/`ADMOB_BANNER_ID` 와 APK 매니페스트의 `com.google.android.gms.ads.APPLICATION_ID` 로 반영 여부를 확인할 수 있습니다.
- Play Store 출시 자료는 `store/` 폴더에 정리했습니다(`store/store-listing-ko.md`, `store/icon-512.png`, `store/feature-graphic-1024x500.png`, 생성 스크립트 `store/make_store_graphics.py`, 폰 스크린샷 `store/screenshots/phone/` 6장 · 후처리/검증 `store/process_screenshots.py`).
- 폰 스크린샷은 에뮬레이터 없이 Robolectric + Roborazzi JVM 렌더 테스트(`app/src/screenshotTest/java/com/tvmatjip/android/screenshots/StoreScreenshotsTest.kt`)로 실제 앱 화면을 1080×1920으로 캡처합니다: `./gradlew --no-daemon testDebugUnitTest --tests "com.tvmatjip.android.screenshots.StoreScreenshotsTest" -PscreenshotTests` 후 `python3 store/process_screenshots.py`(RGBA → 24비트 RGB, 규격 검증). 지도(WebView)·홈 위젯(런처) 장면은 JVM에서 그려지지 않아 제외했고 `store-listing-ko.md` 9번에 적어 두었습니다.

### 매일 밤 새 맛집 로컬 알림 (v0.7.0)
- **무료·서버 없음**: FCM·유료 푸시 서버 없이 기기의 **WorkManager 주기 작업**(`PeriodicWorkRequest`, 24시간 간격)이 백그라운드에서 기본 원격 피드 `https://jjeremy1206-dot.github.io/tv-matjip-note/broadcasts.json`(설정에서 바꾼 주소가 있으면 그 주소)를 조회합니다.
- **예약**: 다음 `21:40(KST)` 까지의 초기 지연을 계산해 `enqueueUniquePeriodicWork("daily_new_broadcasts", ExistingPeriodicWorkPolicy.KEEP)` 로 예약합니다. 앱을 열 때(`MainActivity.onCreate`)와 설정 스위치를 켤 때 확인하고, 스위치를 끄면 `cancelUniqueWork` 합니다. KST 기준이라 기기 시간대와 무관합니다.
- **중복 방지**: `SharedPreferences("tvmatjip_prefs")` 의 `last_notified_date` 와 피드의 최신 방영일(`airDate` 최대값)을 비교해, 최신 방영일이 더 뒤일 때만 알림을 띄우고 `last_notified_date` 를 갱신합니다. 같은 날짜는 두 번 알리지 않습니다.
- **알림 문구** (`NotificationLogic.build`, 단위 테스트 대상):
  - 관심 지역이 있으면: `오늘 방송된 인천 맛집 3곳 (전체 17곳)` (그 지역 방송분이 없으면 `오늘 방송된 제주 맛집은 없어요 (전체 17곳)`)
  - 전체면: `오늘 방송된 TV 맛집 17곳이 올라왔어요`
  - 본문: `대표: 성수족발 · 진미평양냉면 · 우래옥 외 14곳` (중복 상호 제거, 앞 3곳 + `외 N곳`)
  - 최신 방영일이 오늘이 아니면 `오늘` 대신 `12.18 (금) 방송된 …` 처럼 날짜 라벨을 씁니다.
- **탭 동작**: 알림의 `PendingIntent` 는 `MainActivity` 에 `EXTRA_OPEN_DATE`(방영일)를 넘기며, 앱이 열리면 **홈 탭** 으로 이동해 그 방영일 목록을 보여 주고 다른 필터(지역·방송사·프로그램)는 풉니다. 앱이 이미 떠 있으면 `singleTop` + `onNewIntent` 로 같은 동작을 합니다. 피드를 아직 읽기 전에 열렸으면 피드를 읽은 뒤에 이동합니다.
- **Android 13+ 권한**: `AndroidManifest.xml` 에 `POST_NOTIFICATIONS` 를 선언하고, 첫 실행에서 알림이 기본 ON 상태이므로 **한 번만** 런타임 권한을 묻습니다(`notif_permission_asked` 기록). 설정 화면에서도 권한이 없으면 다시 요청할 수 있습니다.
- **파일**: `notify/NotificationContent.kt`(순수 문구·중복 방지·예약 시각 계산) · `notify/NotificationPrefs.kt` · `notify/NewBroadcastNotifier.kt`(채널·권한·알림 표시·확인) · `notify/NewBroadcastWorker.kt`(WorkManager 작업·예약) · `res/drawable/ic_stat_tv.xml`(상태바 흰 TV 아이콘).

### 앱 아이콘·브랜드 (v0.3.2)
- 굵은 3D 로고(`downloads/tv-matjip-logo-bold-1.png`, 전면 코랄 오렌지 그라데이션 + 중앙 흰 TV·짙은 화면·큰 포크/숟가락)를 앱 아이콘으로 적용했습니다.
- **적응형 아이콘(API 26+)** `mipmap-anydpi-v26/ic_launcher(.xml/_round)`: `drawable-*/ic_launcher_background.png`(108dp 전면 코랄 그라데이션 배경; 원본 1024px = 81.6dp 로 놓고 바깥 13.2dp 는 3차 다항식 그라데이션 모델로 연장) + `drawable-*/ic_launcher_foreground.png`(TV+그림자를 실제 원본 픽셀로 크롭·페더링한 108dp 전경).
  - 전경 TV 크기: 108dp 캔버스 기준 **폭 60.0dp × 높이 58.2dp**(요구 60~62dp 중 원형 마스크 안쪽 최대 안전값). TV 실루엣 최대 반경 35.6dp < 원형 마스크 반경 36dp(72dp 뷰포트)라 삼성 스쿼클·원형 마스크에서 모서리가 잘리지 않습니다.
  - 바깥쪽은 코랄 오렌지 그라데이션이 끊김 없이 채워집니다(배경↔전경 페더 경계 픽셀 차이 최대 3/255).
- **레거시 아이콘** `mipmap-*/ic_launcher.png`·`ic_launcher_round.png`(48/72/96/144/192px, 투명 라운드·원형) — 적응형 아이콘의 72dp 뷰포트(중앙 72dp)와 같은 구도를 원본에서 직접 잘라 적용했습니다.
- 앱 상단 앱바와 설정 탭 '정보 원칙' 카드에 `drawable-*/ic_brand_logo.png`(굵은 로고 기반 둥근 사각 타일 RGBA, 48~192px)를 함께 표시합니다.
- `tvmatjip_icon_background` 폴백 색을 새 로고 코랄 평균색 `#FC755D` 로 갱신했습니다.

---

## 3. 코드 구조

```
tv-matjip-android/
├── app/src/main/
│   ├── assets/broadcasts.json               # 방송 데이터(피드 스키마 v1, 1,687곳 · 오프라인 첫 화면용 · 위경도 포함)
│   ├── assets/map.html                      # 지도 WebView 페이지(Leaflet + MarkerCluster 로컬 자산)
│   ├── assets/map/                          # leaflet.js·css, leaflet.markercluster.js·css, map.js, map.css
│   ├── java/com/tvmatjip/android/
│   │   ├── MainActivity.kt                  # 알림 PendingIntent(EXTRA_OPEN_DATE) 수신·알림 작업 예약
│   │   ├── ads/AdsConfig.kt                 # AdMob 앱·배너 ID, 테스트 ID 판별·형식 검사
│   │   ├── notify/NotificationContent.kt    # 알림 문구 포맷·중복 방지·21:40 KST 예약 지연 계산 (테스트 대상)
│   │   ├── notify/NotificationPrefs.kt      # notif_enabled · notif_region · last_notified_date
│   │   ├── notify/NewBroadcastNotifier.kt   # 알림 채널·POST_NOTIFICATIONS 권한·알림 표시·원격 확인
│   │   ├── notify/NewBroadcastWorker.kt     # WorkManager 주기 작업(daily_new_broadcasts)·예약/취소
│   │   ├── data/BroadcastItem.kt            # @Serializable 모델(BroadcastItem, BroadcastFeed, blogUrl, lat·lng, coordPrecision)
│   │   ├── data/BroadcastFilters.kt         # 날짜·방송사·프로그램·지역(권역)·검색·정렬 (순수 로직, 테스트 대상)
│   │   ├── data/MapMarker.kt                # 지도 마커 모델·좌표 검증·근사 정밀도 판정·JSON 인코딩·지역 점프 좌표 (테스트 대상)
│   │   ├── data/BroadcastRepository.kt      # assets 로드, 원격 캐시, 폴백
│   │   ├── data/RemoteFeedLoader.kt         # 원격 HTTP 다운로드(Context 무관, 테스트 대상)
│   │   ├── ui/AppViewModel.kt               # 상태(피드·날짜/방송사/프로그램 필터·찜·원격URL·메시지·id 색인)
│   │   ├── ui/TvMatjipApp.kt                # Scaffold + 하단 탭(홈/지도/검색/찜/설정) + 상세 시트
│   │   ├── ui/screens/                      # Home / Map / Search / Favorites / Settings
│   │   ├── ui/components/                   # 카드, 배지, 상세 시트(블로그 버튼 포함), AdBanner(AdMob 배너)
│   │   └── util/Links.kt                    # 전화·지도·블로그 검색·클립보드
│   └── res/                                 # 테마, 앱 아이콘(적응형 PNG: 그라데이션 배경 + 로고 전경, 레거시 mipmap PNG)
├── app/src/test/java/.../data/              # BroadcastFilters/AssetsFeed/MapMarkers/RemoteFeedLoader 테스트
├── app/src/test/java/.../notify/NotificationLogicTest.kt  # 알림 문구·지역 카운트·중복 방지·예약 시각 테스트(12개)
├── app/src/test/java/.../util/LinksTest.kt  # 네이버 블로그 검색 주소 생성 테스트
├── app/src/test/java/.../ads/AdsConfigTest.kt # AdMob ID 형식·테스트 모드 테스트(5개)
├── collector/                               # 무료 자동 수집 파이프라인(GitHub Actions + Pages)
│   ├── fetch_broadcasts.py                  # 스키마에 blogUrl 선택 필드 반영, lat·lng 보존
│   ├── geocode_broadcasts.py                # 주소 → 위경도(OpenStreetMap Nominatim, 초당 1건 제한, 폴백)
│   ├── geocode_cache.json                   # 주소별 지오코딩 결과 캐시(정밀도 포함)
│   ├── sources.json
│   ├── inbox/                               # 수동 확인 항목 투입구
│   ├── update-broadcasts.yml
│   ├── README.md
│   └── tests/                               # 수집기·지오코더 테스트(네트워크 불필요)
├── public/broadcasts.json                   # Pages 로 배포되는 데이터 사본(앱 assets와 동일, 위경도 포함)
├── public/privacy.html                      # 개인정보처리방침 페이지(Pages gh-pages 루트로 복사 배포, v0.5.0 광고 고지 포함)
├── store/                                   # Play Store 출시 자료 (store-listing-ko.md, icon-512.png, feature-graphic-1024x500.png, make_store_graphics.py, process_screenshots.py, screenshots/phone/ 6장)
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
  "blogUrl": "https://aladum.com/lifemaster-1058-ddinggui-sinsa/",
  "lat": 37.5175,
  "lng": 127.0212,
  "coordPrecision": "exact"
}
```

- `coordPrecision` 은 **선택(문자열, v0.7.0)**: 지도 좌표의 정밀도. 수집기 지오코딩 결과로 `exact`(번지·건물) · `street`(도로 중심) · `dong`(동·읍·면) · `region`(시군구) · `sido`(시도) 등이 옵니다. 값이 없으면 빈 문자열이면 표시를 붙이지 않고, `exact` 가 아닌 값이면 지도 마커 카드와 상세 화면에 `대략적 위치` 표시를 붙입니다. 수집기(`collector/fetch_broadcasts.py`)·`public/broadcasts.json` 은 별도 작업에서 보강합니다.

- `lat` · `lng` 은 **선택(숫자, v0.6.0)**: 지도 탭 마커의 위경도. 대한민국 범위(위도 33~39, 경도 124~132)만 인정하며, 찾지 못한 항목은 필드가 없습니다.
  `fetch_broadcasts.py` 는 병합할 때 기존 항목의 좌표를 보존하고, 범위를 벗어난 값은 버립니다.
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
python3 collector/tests/test_geocode.py           # 지오코더 테스트(네트워크 불필요)
python3 collector/geocode_broadcasts.py --data public/broadcasts.json --out public/broadcasts.json  # 새 주소 좌표 채우기
```

이 저장소에서 확인한 결과(2026-12-19, v0.7.1):

| 항목 | 결과 |
| --- | --- |
| Android SDK | `platforms;android-36`(rev 2) · `build-tools;36.0.0` 설치 (`sdkmanager`, `/workspace/.toolchain/sdk`) |
| `:app:assembleDebug` | **BUILD SUCCESSFUL** — `app-debug.apk` 22.3MB(22,294,803 bytes), versionCode **11** / versionName **0.7.1** / compileSdk **36** / targetSdk **36** (`aapt2 dump badging` 확인) |
| APK 서명 | `$HOME/.android/debug.keystore`(CN=Android Debug, SHA-256 `6da23e5e…bbb0`) 로 서명(v0.6.0 과 같은 공용 디버그 키) |
| `:app:bundleRelease` | **BUILD SUCCESSFUL** — `app-release.aab` 15.2MB(15,181,035 bytes), 업로드 키 `CN=TVMatjipNote`(SHA-256 `6C:E9:D5:D0:…:87:50:F7`) 로 서명, `jarsigner -verify` → **jar verified.** |
| 단위 테스트 | **83개 통과 / 0 실패** (`./gradlew test` — debug·release 각각 실행해 결과 XML 18개 / 테스트 166건 · 실패 0) |
| 지도 타일 | APK·AAB 안 `assets/map/map.js` 에서 재단 공개 타일 주소가 사라지고 `https://{s}.tile.openstreetmap.fr/osmfr/{z}/{x}/{y}.png` 로 교체됨. 앱 User-Agent 를 붙인 타일 요청(서울 z12·z16, 전국 z7 등)이 모두 HTTP 200 PNG 로 내려옴(실제 타일 그림 확인) |
| 릴리스 서명 설정 | `local.properties` 에 `RELEASE_STORE_FILE/PASSWORD/KEY_ALIAS/KEY_PASSWORD` 가 있으면 `signingConfigs.release` 를 쓰고, 없으면 release 서명 없이 빌드(`:app:signingReport` 로 `Store: null` 확인). 키·비밀번호·`local.properties` 는 `.gitignore` 로 제외 |
| 산출물 | `downloads/tv-matjip-note-v0.7.1.apk` · `downloads/tv-matjip-note-v0.7.1.aab` (이전: v0.7.0 APK) |

> 메모: 메모리 4GB 환경에서 AdMob SDK 추가 후 `mergeExtDexDebug` 단계가 OS 메모리 부족으로 JVM 이 죽어,
> `gradle.properties` 의 `org.gradle.jvmargs` 에 `-XX:ActiveProcessorCount=1 -XX:+UseSerialGC -XX:CICompilerCount=2 -Xss512k` 를 더해
> 네이티브 메모리를 줄였습니다(`kotlin.compiler.execution.strategy=in-process`, `org.gradle.workers.max=1`, `--no-daemon` 유지).
> v0.7.1 에서 **AGP 8.10.1 + Gradle 8.11.1**(compileSdk 36 지원)로 올린 뒤 `-Xmx1024m` 로는 Kotlin 컴파일 직후 데몬이 메모리 부족으로 사라져
> 힙을 **`-Xmx1536m` / `-XX:MaxMetaspaceSize=512m`** 로 늘렸고, 같은 4GB 환경에서 debug APK·release AAB·단위 테스트가 모두 성공했습니다.
> AdMob SDK 는 **23.6.0** — 24.x 이상은 Kotlin metadata 2.1+ 로 컴파일되어 이 프로젝트의 Kotlin 2.0.21 컴파일러가 읽지 못합니다.
> v0.7.0 에서 추가한 WorkManager 는 **`androidx.work:work-runtime-ktx:2.9.1`** 입니다.
>
> **업로드 키(릴리스 서명)** — 2026-12-19 생성, RSA 2048bit, 유효기간 2026-12-19 ~ 2056-12-11(30년).
> - 키스토어: `/workspace/.keys/tv-matjip-upload.jks` (저장소 밖, 저장소에 커밋하지 않음)
> - 별칭: `tvmatjip-upload` · 비밀번호 보관: `/workspace/.keys/tv-matjip-upload.txt` (둘 다 chmod 600)
> - Gradle 은 `local.properties` 의 `RELEASE_STORE_FILE` · `RELEASE_STORE_PASSWORD` · `RELEASE_KEY_ALIAS` · `RELEASE_KEY_PASSWORD`(또는 같은 이름의 환경변수)을 읽습니다.
> - Play Console **업로드 키 인증서 SHA-256**: `6C:E9:D5:D0:44:C4:94:5F:A0:05:4A:50:AB:7A:C0:5E:EA:BA:75:36:D6:60:B9:77:BB:D7:88:FE:40:87:50:F7` (SHA-1 `6F:E8:2D:5C:24:DE:6F:53:C4:90:DE:E0:A3:9E:37:10:E2:19:85:C6`)
> - 이 키를 잃어버리면 Play Console 에서 업로드 키 재설정을 요청해야 하므로 안전하게 백업하세요.

---

## 5. 알려진 한계

- 방송 직후 가게 정보(영업시간·메뉴·가격)는 바뀔 수 있습니다. 앱도 "방문 전 전화 확인"을 안내합니다.
- 블로그 후기 글은 방송 직후 작성된 것이라 **광고·협찬 글일 수 있습니다.** 앱은 확인된 글 주소만 넣고,
  나머지는 네이버 블로그 검색으로 넘깁니다.
- 자동 수집은 방송사 페이지 구조에 의존합니다. 사이트 개편 시 `collector/sources.json` 의
  `entry_pattern` 을 고쳐야 하며, 그 전까지는 인박스(`collector/inbox/`)로 보완합니다.
- 방송에서 상호를 공개하지 않은 회차는 자동 수집 대상이 아닙니다(추측 금지 원칙).
- 지도 좌표는 OpenStreetMap Nominatim 검색 결과입니다. 도로명·번지를 정확히 찾은 곳(`exact`) 외에,
  도로 중심(`street`)·동/읍/면(`dong`)·시군구(`region`)·시도(`sido`) 중심점으로 대신 대응한 곳이 있어
  실제 가게 위치와 수십~수 km 차이가 날 수 있습니다. 정확한 위치는 마커 카드의 `네이버 지도` 버튼으로 확인하세요.
- 지도 타일은 **OpenStreetMap France(osmfr)** 타일(`https://{s}.tile.openstreetmap.fr/osmfr/{z}/{x}/{y}.png`)을 불러오므로 지도 화면은 인터넷이 필요합니다.
  (데이터 자체와 목록·검색·찜은 오프라인에서도 동작) OSM France 정책은 **무료·비영리 앱**에서 출처 표시, 앱을 식별하는 User-Agent(`TVMatjipNote/0.7.1`), 서버 캐시 헤더 준수를 조건으로 무료 사용을 허용합니다.
  지도 WebView 는 `LOAD_DEFAULT` 캐시로 타일을 기기에 캐시합니다(서버 응답 `Cache-Control: max-age=864000`, 약 10일).
  앱은 무료이지만 AdMob 배너 광고가 붙어 있어, **실제 광고 ID 로 수익을 내는 단계**에서는 OSM France 의 비영리 조건을 다시 확인하거나 유료·키 발급 타일(예: MapTiler·Stadia·Geoapify 무료 티어)로 옮기는 것을 검토하세요.
  (CartoDB Voyager 는 2026-12 기준 API 키 없이 요청하면 빈 “API KEY REQUIRED” 타일만 반환해 사용하지 않았습니다. OpenStreetMap 재단 공개 타일은 앱에서 직접 타일을 내려받는 용도가 정책상 허용되지 않아 v0.7.1 에서 제거했습니다.)
- 매일 밤 새 맛집 알림은 **로컬 WorkManager 작업**이라 정확한 시각(21:40 정각) 보장은 없습니다. Android 의 배터리 최적화(Doze)에 따라 몇십 분~몇 시간 늦게 울릴 수 있고, 기기 절전/앱 강제 종료 상태에서는 다음에 기기가 깨어난 뒤에 울립니다. 알림을 받으려면 기기 인터넷과 앱 알림 권한(`POST_NOTIFICATIONS`)이 있어야 합니다.
- `coordPrecision` 값이 없는 항목(정밀도 필드 이전 피드)에는 개별 `대략적 위치` 배지가 붙지 않고 안내 배너만 보입니다. 피드에 정밀도가 들어오면 앱 수정 없이 자동으로 배지가 표시됩니다.
- 앱은 프로토타입이라 로그인·서버 푸시·리뷰 작성 기능이 없습니다. 데이터만 원격으로 갱신합니다.
