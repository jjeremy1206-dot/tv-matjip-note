# 자동 수집 파이프라인 (무료: GitHub Actions + GitHub Pages)

매일 저녁 TV 방송에 나온 맛집 정보를 모아 `broadcasts.json` 을 갱신하고, 그 파일을
GitHub Pages 로 공개해 앱이 내려받게 하는 구조입니다. 유료 서버가 필요 없습니다.

```
[방송사 공개 페이지]  [수동/자동 인박스]
        │                     │
        └──── fetch_broadcasts.py ────┐
                                      ▼
                         public/broadcasts.json  (검증·병합·정리)
                                      │  GitHub Actions (매일 21:00 KST)
                                      ▼
                         GitHub Pages (gh-pages 브랜치)
                                      │  https://<아이디>.github.io/<저장소>/broadcasts.json
                                      ▼
                         TV맛집노트 앱 → 설정에 URL 입력 → 새로고침
```

## 폴더 구성

| 파일 | 역할 |
| --- | --- |
| `fetch_broadcasts.py` | 소스·인박스를 읽어 검증·병합하고 `broadcasts.json` 을 원자적으로 씀 |
| `geocode_broadcasts.py` | 주소 → 위경도(`lat`, `lng`) 일괄 지오코딩(OpenStreetMap Nominatim, 키·결제 불필요) |
| `geocode_cache.json` | 주소별 지오코딩 결과 캐시(다음 실행에서는 새 주소만 조회) |
| `sources.json` | 수집 소스 목록(방송사 페이지 URL + 추출 정규식). 기본은 모두 `enabled: false` |
| `inbox/*.json` | 화면에서 자동 추출이 어려운 회차를 사람이 확인해 넣는 통로 |
| `update-broadcasts.yml` | GitHub Actions 워크플로 예시(→ `.github/workflows/` 로 복사) |
| `tests/` | 네트워크 없이 수집기·지오코더 동작을 검증하는 단위 테스트와 픽스처 |
| `../public/broadcasts.json` | 배포되는 데이터 파일(워크플로가 갱신) |

## 5분 설정

1. 데이터 저장소를 하나 만듭니다(예: `tv-matjip-data`).
2. 이 프로젝트의 `collector/`, `public/` 을 그 저장소 루트에 같은 구조로 복사합니다.
   `collector/update-broadcasts.yml` 은 `.github/workflows/update-broadcasts.yml` 로 옮깁니다.
3. 저장소 **Settings → Pages** 에서 Source 를 `Deploy from a branch`, 브랜치를 `gh-pages` / `/ (root)` 로 지정합니다.
4. **Settings → Actions → General → Workflow permissions** 을 `Read and write permissions` 로 바꿉니다.
5. **Actions → update-broadcasts → Run workflow** 로 한 번 수동 실행합니다. `gh-pages` 브랜치가 생기면 배포 완료입니다.
6. 앱 → 설정 → **원격 JSON 피드** 에 아래 주소를 넣고 `저장 후 새로고침` 을 누릅니다.

   ```
   https://<아이디>.github.io/tv-matjip-data/broadcasts.json
   ```

> `public/broadcasts.json` 은 최초에 `app/src/main/assets/broadcasts.json` 을 복사해 두면 됩니다.
> 이후에는 워크플로가 이 파일을 갱신합니다.

## 매일의 흐름 (자동)

- **21:00 KST**(= 12:00 UTC)에 cron 실행. 생생정보(18:35), 생방송 투데이(18:10), 6시 내고향(18:00),
  생활의 달인(21:00) 방송이 끝난 뒤라 당일 회차를 담기 좋습니다.
- 소스 수집 → 인박스 병합 → 필수 항목 검증 → 보관 기간(기본 30일) 정리 → JSON 검증 → Pages 배포.
- 변경이 없으면 커밋하지 않습니다. 실패해도 기존 파일을 지우지 않습니다(원자적 쓰기, 병합 결과가 비면 중단).

## 데이터 형식

```json
{
  "schemaVersion": 1,
  "updatedAt": "2026-12-14T21:30:00+09:00",
  "generatedBy": "github-actions-collector",
  "notes": "확인된 사실 정보만 수록",
  "items": [
    {
      "id": "sbs-생방송-투데이-20261214-1a2b3c4d",
      "airDate": "2026-12-14",
      "broadcaster": "SBS",
      "channel": "SBS",
      "program": "생방송 투데이",
      "episode": "4146회",
      "corner": "대식가",
      "restaurant": "가게 이름",
      "region": "서울 영등포구",
      "address": "서울 영등포구 OO로 1",
      "phone": "02-000-0000",
      "mainMenu": "대표 메뉴",
      "priceNote": "확인된 가격",
      "summary": "방송에 나온 내용 한 줄 요약",
      "sourceUrl": "https://...",
      "sourceName": "출처 이름",
      "verifiedAt": "2026-12-14",
      "blogUrl": "https://blog.naver.com/.../123",
      "lat": 37.5776302,
      "lng": 126.9865835
    }
  ]
}
```

- 필수: `airDate`, `broadcaster`, `program`, `restaurant`, `region`, `sourceUrl`
- 빈 문자열 허용: `channel`, `episode`, `corner`, `address`, `phone`, `mainMenu`, `priceNote`, `summary`, `blogUrl`
- `lat` · `lng` 은 **선택(숫자)**: 지도 탭에 마커를 띄우는 위경도(대한민국 범위만 인정). 좌표를 찾지 못한 항목은 필드가 빠지며,
  `fetch_broadcasts.py` 는 병합할 때 기존 항목의 좌표를 그대로 보존합니다. 좌표가 없어도 앱 목록·검색에는 그대로 보입니다.
- `blogUrl` 은 **선택**: 확인된 후기·방송정리 블로그 글 주소를 넣습니다. `http(s)://` 가 아니면 버리고,
  비어 있으면 앱이 네이버 블로그 모바일 검색(`where=blog`)으로 연결해 사진·메뉴를 보여줍니다.
- 나중에 DB/API 로 옮겨도 이 JSON 스키마만 유지하면 앱은 그대로 동작합니다.

## 지도 좌표(지오코딩) — `geocode_broadcasts.py`

앱의 지도 탭(Leaflet + OpenStreetMap)은 각 항목의 `lat` · `lng` 로 마커를 찍습니다.
키·결제가 필요 없는 **OpenStreetMap Nominatim** 공개 검색 API 를 쓰며, 이용 규칙에 따라
**초당 1건 이하(기본 1.15초 간격)** 로만 요청합니다.

```bash
# 새로 추가된 주소만 조회해서 public/broadcasts.json 에 좌표를 채운다(캐시에 이어서 처리)
python3 collector/geocode_broadcasts.py \
    --data public/broadcasts.json --out public/broadcasts.json \
    --cache collector/geocode_cache.json --verbose

# 시간 예산을 정해 나눠 실행(중간에 멈춰도 캐시에 저장)
python3 collector/geocode_broadcasts.py --time-budget 250

# 테스트(네트워크 불필요)
python3 collector/tests/test_geocode.py
```

- 주소별 결과를 `collector/geocode_cache.json` 에 저장하므로 다음 실행부터는 새 주소만 조회합니다.
- 폴백 순서: 도로명+번지 → 도로명만 → 동/읍/면 → 시·군·구 → 시·도 중심.
  정밀도(`exact`/`street`/`dong`/`region`/`sido`)는 캐시 파일에 남고, `broadcasts.json` 에는 숫자 `lat` · `lng` 만 들어갑니다.
- 결과가 없으면 지어내지 않고 좌표를 비워 둡니다(다음 실행에서 다시 시도).
- 앱 내장 데이터도 맞추려면 `app/src/main/assets/broadcasts.json` 에 `public/broadcasts.json` 을 복사합니다.

## 저작권·약관 안전 원칙

수집기와 인박스는 다음 원칙을 코드와 문서 양쪽에 강제합니다.

1. **사실 정보만** 옮깁니다: 방송사, 프로그램·회차·코너, 방영일, 가게 이름, 지역, 주소, 전화, 대표 메뉴, 가격.
2. **기사 본문·방송 영상·방송 화면을 복제하지 않습니다.** `summary` 는 160자 이내의 직접 작성한 한 줄 요약입니다.
3. **모든 항목에 원문 출처 링크**(`sourceUrl`)를 남깁니다. 사용자는 앱에서 원문으로 이동해 확인합니다.
4. **이미지·로고·영상 파일을 저장하거나 재배포하지 않습니다.** 앱에도 방송사 로고 이미지를 넣지 않습니다.
5. **각 사이트의 robots.txt 와 이용약관을 먼저 확인**하고, 요청은 하루 1회 수준으로 제한합니다(스크립트는 소스당 1회만 요청).
6. 확인되지 않은 주소·전화·가격은 **비워 둡니다.** 추측값을 채우면 안 됩니다.
7. 방송 직후 가게 사정으로 정보가 바뀔 수 있으므로, 앱 화면에도 "방문 전 전화 확인" 안내를 둡니다.

> 정리: 이 파이프라인은 **메타데이터(사실) 색인**이지 방송 콘텐츠 재배포가 아닙니다.
> 방송사가 수집을 원치 않는 경우 해당 소스를 `enabled: false` 로 끄면 즉시 중단됩니다.

## 수집 한계 (알고 있어야 하는 것)

- 방송은 상호를 끝까지 공개하지 않는 회차가 많습니다. 그런 회차는 자동 추출로 잡히지 않으므로 인박스로 보완합니다.
- 방송사 페이지 개편 시 `entry_pattern` 이 깨집니다. 이때는 `--verbose` 로 소스별 결과를 보며 패턴만 고치면 됩니다.
- 지역 방송·케이블 프로그램은 편성표가 공개되지 않는 경우가 있어 소스에서 제외했습니다.
- GitHub Actions cron 은 혼잡하면 몇 분~수십 분 늦게 돌 수 있습니다. 정시성이 필요하면 `workflow_dispatch` 로 수동 실행합니다.

## 직접 실행·검증

```bash
# 수집(실제 네트워크). 아직 소스가 꺼져 있으면 "변경 없음" 또는 인박스만 반영됩니다.
python3 collector/fetch_broadcasts.py --config collector/sources.json \
  --inbox-dir collector/inbox --data public/broadcasts.json --out public/broadcasts.json --verbose

# 결과만 확인(파일 쓰지 않음)
python3 collector/fetch_broadcasts.py --dry-run

# 단위 테스트(네트워크 불필요)
python3 collector/tests/test_fetch_broadcasts.py
```

종료 코드: `0` 정상, `1` 예상 못한 오류, `2` 설정 오류, `3` 병합 결과가 비어 중단(기존 파일 유지).

## 소스 추가 예시

`sources.json` 의 항목을 채우고 `enabled` 를 `true` 로 바꿉니다.

```json
{
  "id": "kbs-saengsaeng-board",
  "enabled": true,
  "kind": "html",
  "broadcaster": "KBS",
  "channel": "KBS 2TV",
  "program": "2TV 생생정보",
  "sourceName": "KBS 생생정보 방송정보",
  "url": "https://program.kbs.co.kr/...",
  "entry_pattern": "<tr[^>]*>.*?(?P<airDate>\\d{4}[.-]\\d{1,2}[.-]\\d{1,2}).*?<td[^>]*>(?P<corner>[^<]*)</td>.*?<td[^>]*>(?P<restaurant>[^<]*)</td>.*?<td[^>]*>(?P<region>[^<]*)</td>.*?<td[^>]*>(?P<address>[^<]*)</td>.*?<td[^>]*>(?P<phone>[^<]*)</td>.*?</tr>"
}
```

`kind: "json"` 소스는 `{"items":[...]}` 형태의 JSON 을 그대로 받습니다(자체 배포 피드나 제휴 API 연결용).
