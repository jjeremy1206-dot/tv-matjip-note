#!/usr/bin/env python3
"""TV맛집노트 방송 맛집 주소 → 위도/경도(lat/lng) 지오코딩.

지도 탭(Leaflet + OpenStreetMap)에 마커를 띄우려면 `broadcasts.json` 의 각 항목에
위경도가 있어야 한다. 이 스크립트는 키·결제가 필요 없는 OpenStreetMap Nominatim
공개 검색 API 로 주소를 좌표로 바꿔 `public/broadcasts.json` 에 `lat` · `lng` 를 채운다.

원칙
- 공개 API 이용 규칙을 지켜 **초당 1건 이하**(기본 1.15초 간격)로만 요청한다.
- 주소별 결과를 `collector/geocode_cache.json` 에 저장해, 다음 실행부터는 새 주소만 조회한다.
- 도로명+번지 → 도로명만 → 동/읍/면 → 시·군·구 → 시·도 순으로 폴백해
  최대한 많은 곳에 좌표를 붙인다(정밀도는 캐시에 precision 으로 남긴다).
- 결과가 없으면 지어내지 않고 lat/lng 를 비워 둔다.

사용 예:
    python3 collector/geocode_broadcasts.py \\
        --data public/broadcasts.json --out public/broadcasts.json --verbose

시간 예산을 정해 나눠 실행(캐시에서 이어서):
    python3 collector/geocode_broadcasts.py --time-budget 250
"""

from __future__ import annotations

import argparse
import json
import os
import re
import signal
import sys
import tempfile
import time
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Callable
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import Request, urlopen

KST = timezone(timedelta(hours=9))
NOMINATIM_ENDPOINT = "https://nominatim.openstreetmap.org/search"
USER_AGENT = "TVMatjipNote-Geocoder/0.6 (+https://github.com/jjeremy1206-dot/tv-matjip-note)"
DEFAULT_RATE_SECONDS = 1.15
CACHE_VERSION = 1

# 대한민국 범위(위도 33~39, 경도 124~132)만 좌표로 인정한다.
LAT_RANGE = (33.0, 39.0)
LNG_RANGE = (124.0, 132.0)

# 시·도 약칭 → 공식 명칭(Nominatim 에서 잘 찾히는 표기)
SIDO_FULL: dict[str, str] = {
    "서울": "서울특별시",
    "부산": "부산광역시",
    "대구": "대구광역시",
    "인천": "인천광역시",
    "광주": "광주광역시",
    "대전": "대전광역시",
    "울산": "울산광역시",
    "세종": "세종특별자치시",
    "경기": "경기도",
    "강원": "강원특별자치도",
    "충북": "충청북도",
    "충남": "충청남도",
    "전북": "전북특별자치도",
    "전남": "전라남도",
    "전남광주": "전남광주통합특별시",
    "경북": "경상북도",
    "경남": "경상남도",
    "제주": "제주특별자치도",
}

# 도로명주소(도로명 + 건물번호). 예: "평촌대로217번길 27", "계동길 5"
ROAD_RE = re.compile(
    r"(?P<road>[가-힣A-Za-z0-9·]+(?:로|길))\s*(?P<number>\d+(?:-\d+)?)"
)
# 뒤에 붙는 층·호·건물명 같은 참고 정보를 잘라 낼 때 쓰는 토큰
TRAILING_NOISE_RE = re.compile(
    r"\s+(?:지하\s*)?\d+\s*층.*$|\s+지하\s*\d*층.*$|\s+\d+\s*호.*$"
)
# 행정구역 경계 토큰(동/가/읍/면/리)
ADMIN_TOKEN_ENDINGS = ("동", "가", "읍", "면", "리")

PRECISION_RANK = {"exact": 4, "street": 3, "dong": 2, "region": 1, "sido": 0, "area": 0, "none": -1}

# 건물·시설로 볼 수 있는 OSM 분류
BUILDING_CATEGORIES = {
    "building", "amenity", "shop", "tourism", "office", "leisure", "healthcare",
    "craft", "historic", "club", "military", "man_made",
}


# ── 문자열 정리 ─────────────────────────────────────────────────────────────

def clean_text(text: str) -> str:
    return re.sub(r"\s+", " ", (text or "").replace("\u00a0", " ")).strip()


def clean_address(address: str) -> str:
    """주소에서 괄호 메모·층/호 표기 같은 꼬리를 정리한다(도로명·번지는 유지)."""
    text = clean_text(address)
    text = re.sub(r"\([^()]*\)", " ", text)
    text = clean_text(text)
    return text


def parse_road(address: str) -> tuple[str, str, str]:
    """주소에서 (도로명, 건물번호, '도로명 번호') 를 뽑는다. 없으면 빈 문자열."""
    match = ROAD_RE.search(address or "")
    if not match:
        return "", "", ""
    road = match.group("road")
    number = match.group("number")
    return road, number, f"{road} {number}"


def road_core_address(address: str) -> str:
    """주소에서 도로명 앞부분(시·도·시·군·구) + '도로명 번호' 만 남긴다.

    예: "경기도 안양시 동안구 평촌대로217번길 27 백두프라자6층"
        → "경기도 안양시 동안구 평촌대로217번길 27"
    """
    text = clean_address(address)
    match = ROAD_RE.search(text)
    if not match:
        return ""
    return clean_text(text[: match.end()])


def admin_prefix(address: str) -> str:
    """주소를 첫 동/가/읍/면/리 까지만 남긴다. 예: "서울 강남구 대치동 316 …" → "서울 강남구 대치동"."""
    tokens = clean_address(address).split(" ")
    for index, token in enumerate(tokens):
        if index == 0:
            continue  # 맨 앞 시·도 토큰은 동/가 등으로 끝나지 않지만 건너뛴다
        if token.endswith(ADMIN_TOKEN_ENDINGS) and not token.endswith("특별자치시"):
            return " ".join(tokens[: index + 1])
    return ""


def normalize_region(region: str) -> str:
    """'서울 마포구' → '서울특별시 마포구' 처럼 시·도 약칭을 공식 명칭으로 바꾼다."""
    tokens = clean_text(region).split(" ")
    if not tokens or not tokens[0]:
        return ""
    first = tokens[0]
    full = SIDO_FULL.get(first, first)
    return " ".join([full] + tokens[1:]).strip()


def sido_of_region(region: str) -> str:
    tokens = clean_text(region).split(" ")
    if not tokens or not tokens[0]:
        return ""
    return SIDO_FULL.get(tokens[0], tokens[0])


# ── Nominatim 응답 평가 ─────────────────────────────────────────────────────

def _has_number(display: str, number: str) -> bool:
    if not number:
        return False
    return re.search(r"(?<!\d)" + re.escape(number) + r"(?!\d)", display) is not None


def classify_candidate(candidate: dict[str, Any], road_name: str, house_no: str) -> str:
    """후보 하나의 정밀도: exact(번지·건물) / street(도로) / dong(동·읍·면) / region 이하."""
    display = str(candidate.get("display_name", ""))
    category = str(candidate.get("category", ""))
    kind = str(candidate.get("type", ""))
    has_road = bool(road_name) and road_name in display
    has_no = _has_number(display, house_no)

    if has_road and has_no:
        return "exact"
    if category in BUILDING_CATEGORIES and has_no and (not road_name or has_road):
        return "exact"
    if has_road and category == "highway":
        return "street"
    if category == "highway":
        return "street"
    if kind in {"quarter", "neighbourhood", "suburb", "hamlet", "village", "isolated_dwelling"}:
        return "dong"
    if has_road:
        return "street"
    if category == "place" and kind in {"city", "town", "county", "city_district", "district", "borough"}:
        return "region"
    if category == "boundary":
        return "region"
    return "area"


def pick_best_candidate(
    candidates: list[dict[str, Any]], road_name: str, house_no: str
) -> dict[str, Any] | None:
    """후보 목록에서 가장 정밀한 것을 고른다. 같은 정밀도면 Nominatim 순서를 따른다."""
    best: dict[str, Any] | None = None
    best_rank = -1
    for candidate in candidates:
        precision = classify_candidate(candidate, road_name, house_no)
        rank = PRECISION_RANK.get(precision, 0)
        if rank > best_rank:
            best_rank = rank
            best = {
                "lat": round(float(candidate["lat"]), 7),
                "lng": round(float(candidate["lon"]), 7),
                "precision": precision,
                "display": str(candidate.get("display_name", ""))[:120],
            }
            if precision == "exact":
                break
    return best


def valid_kr_coord(lat: Any, lng: Any) -> bool:
    try:
        nlat, nlng = float(lat), float(lng)
    except (TypeError, ValueError):
        return False
    return LAT_RANGE[0] <= nlat <= LAT_RANGE[1] and LNG_RANGE[0] <= nlng <= LNG_RANGE[1]


# ── 네트워크 호출 ────────────────────────────────────────────────────────────

class RateLimiter:
    """요청 시작 사이 최소 간격을 보장한다."""

    def __init__(self, min_interval: float) -> None:
        self.min_interval = max(0.0, min_interval)
        self.last = 0.0

    def wait(self) -> None:
        now = time.monotonic()
        delay = self.min_interval - (now - self.last)
        if delay > 0:
            time.sleep(delay)
        self.last = time.monotonic()


def nominatim_search(
    query: str,
    limiter: RateLimiter,
    retries: int = 4,
    limit: int = 5,
    timeout: float = 25.0,
) -> list[dict[str, Any]]:
    """Nominatim 검색. 실패가 잦으면 예외를 던진다(호출자가 중단하고 캐시를 저장)."""
    params = urlencode(
        {
            "q": query,
            "format": "jsonv2",
            "limit": limit,
            "countrycodes": "kr",
            "accept-language": "ko",
            "addressdetails": 0,
            "namedetails": 0,
        }
    )
    url = f"{NOMINATIM_ENDPOINT}?{params}"
    last_error: Exception | None = None
    for attempt in range(retries + 1):
        limiter.wait()
        request = Request(url, headers={"User-Agent": USER_AGENT, "Accept": "application/json"})
        try:
            with urlopen(request, timeout=timeout) as response:  # noqa: S310 (공개 검색 API)
                payload = json.loads(response.read().decode("utf-8", errors="replace"))
            if isinstance(payload, list):
                return payload
            return []
        except HTTPError as error:
            last_error = error
            if error.code in (429, 503, 502, 504):
                wait = 10.0 * (attempt + 1)
                print(f"  [대기] HTTP {error.code} — {wait:.0f}초 뒤 재시도 ({query[:40]})", file=sys.stderr)
                time.sleep(wait)
                continue
            if error.code in (403, 401):
                # 차단 신호가 오면 길게 쉰 뒤 한 번 더 시도한다.
                time.sleep(30.0 * (attempt + 1))
                continue
            raise
        except (URLError, TimeoutError, OSError) as error:
            last_error = error
            time.sleep(3.0 * (attempt + 1))
    raise RuntimeError(f"Nominatim 요청 실패: {last_error}")


# ── 주소 하나 처리 ───────────────────────────────────────────────────────────

def plan_queries(address: str, region: str) -> list[tuple[str, str]]:
    """주소에 대해 시도할 검색어 목록(우선순위 순)."""
    queries: list[tuple[str, str]] = []
    seen: set[str] = set()

    def add(kind: str, text: str) -> None:
        key = clean_text(text)
        if key and key not in seen:
            seen.add(key)
            queries.append((kind, key))

    full = clean_address(address)
    add("address", full)
    core = road_core_address(address)
    if core and core != full:
        add("road", core)
    admin = admin_prefix(address)
    if admin and admin != full and admin != core:
        add("dong", admin)
    road, _, _ = parse_road(address)
    if road and core == "":
        # 번지가 없는 주소(시장·항구 등)도 도로명이 있으면 도로명+지역으로 시도
        add("road", f"{normalize_region(region)} {road}")
    return queries


def geocode_address(
    address: str,
    region: str,
    cache: dict[str, Any],
    limiter: RateLimiter,
    search: Callable[[str, RateLimiter], list[dict[str, Any]]] = nominatim_search,
    request_counter: list[int] | None = None,
) -> dict[str, Any]:
    """주소 하나를 지오코딩해 캐시 항목(dict)을 돌려준다."""
    road_name, house_no, _ = parse_road(address)
    full = clean_address(address)
    core = road_core_address(address)
    candidates_tried: list[str] = []

    def run_search(query: str) -> list[dict[str, Any]]:
        if request_counter is not None:
            request_counter[0] += 1
        candidates_tried.append(query)
        return search(query, limiter)

    best: dict[str, Any] | None = None
    best_query = ""

    first_pass = plan_queries(address, region)
    # 1차: 도로명 주소(전체 → 도로명+번지). exact 를 찾으면 바로 끝낸다.
    for kind, query in first_pass:
        if kind == "dong":
            continue
        found = pick_best_candidate(run_search(query), road_name, house_no)
        if found and PRECISION_RANK[found["precision"]] > (
            PRECISION_RANK[best["precision"]] if best else -1
        ):
            best, best_query = found, query
        if best and best["precision"] == "exact":
            break

    # 2차: 동/읍/면 단위 (정확한 번지·도로를 못 찾았을 때)
    # 같은 행정동·읍·면 검색어는 여러 주소가 공유하므로 결과를 searches 캐시에 남긴다.
    if not best or PRECISION_RANK[best["precision"]] < PRECISION_RANK["dong"]:
        admin = admin_prefix(address)
        if admin and admin != full and admin != core:
            searches = cache.setdefault("searches", {})
            if admin in searches:
                stored = searches[admin]
                found = stored.get("result") if isinstance(stored, dict) else None
            else:
                found = pick_best_candidate(run_search(admin), "", "")
                searches[admin] = {"result": found}
            if found and (
                not best or PRECISION_RANK[found["precision"]] > PRECISION_RANK[best["precision"]]
            ):
                best, best_query = found, admin

    # 3차: 시·군·구 단위(지역 필드) — 캐시된 지역 중심점 재사용
    if not best or PRECISION_RANK[best["precision"]] < PRECISION_RANK["dong"]:
        region_full = normalize_region(region)
        point = region_point(region_full, cache, limiter, search, request_counter)
        if point and (
            not best or PRECISION_RANK[point["precision"]] > PRECISION_RANK[best["precision"]]
        ):
            best, best_query = point, region_full

    # 4차: 시·도 중심점
    if not best or PRECISION_RANK[best["precision"]] < PRECISION_RANK["region"]:
        sido_full = sido_of_region(region)
        point = region_point(sido_full, cache, limiter, search, request_counter, kind_hint="sido")
        if point and (
            not best or PRECISION_RANK[point["precision"]] > PRECISION_RANK[best["precision"]]
        ):
            best, best_query = point, sido_full

    if not best or not valid_kr_coord(best["lat"], best["lng"]):
        return {
            "status": "not_found",
            "tried": candidates_tried,
            "at": datetime.now(KST).date().isoformat(),
        }
    return {
        "status": "ok",
        "lat": best["lat"],
        "lng": best["lng"],
        "precision": best["precision"],
        "query": best_query,
        "display": best.get("display", ""),
        "at": datetime.now(KST).date().isoformat(),
    }


def region_point(
    region_query: str,
    cache: dict[str, Any],
    limiter: RateLimiter,
    search: Callable[[str, RateLimiter], list[dict[str, Any]]] = nominatim_search,
    request_counter: list[int] | None = None,
    kind_hint: str = "region",
) -> dict[str, Any] | None:
    """시·군·구/시·도 중심점을 캐시(queries)에서 찾거나 한 번 검색해 저장한다."""
    if not region_query:
        return None
    queries_cache: dict[str, Any] = cache.setdefault("queries", {})
    cached = queries_cache.get(region_query)
    if isinstance(cached, dict) and valid_kr_coord(cached.get("lat"), cached.get("lng")):
        return {
            "lat": cached["lat"],
            "lng": cached["lng"],
            "precision": cached.get("precision", kind_hint),
            "display": cached.get("display", region_query),
        }
    if isinstance(cached, dict) and cached.get("missing"):
        return None
    if request_counter is not None:
        request_counter[0] += 1
    try:
        # '대한민국'을 붙이면 오히려 결과가 비는 경우가 있어 지역명만 검색한다
        # (countrycodes=kr 로 이미 국내 결과만 받는다).
        candidates = search(region_query, limiter)
    except Exception as error:  # noqa: BLE001
        print(f"  [경고] 지역 검색 실패 {region_query}: {error}", file=sys.stderr)
        candidates = []
    chosen: dict[str, Any] | None = None
    for candidate in candidates:
        if not valid_kr_coord(candidate.get("lat"), candidate.get("lon")):
            continue
        category = str(candidate.get("category", ""))
        kind = str(candidate.get("type", ""))
        display = str(candidate.get("display_name", ""))
        precision = kind_hint
        if kind in {"quarter", "neighbourhood", "suburb", "hamlet", "village"}:
            precision = "dong"
        if category == "boundary" and kind == "administrative" and region_query.endswith(("시", "군", "구")):
            precision = "region"
        chosen = {
            "lat": round(float(candidate["lat"]), 7),
            "lng": round(float(candidate["lon"]), 7),
            "precision": precision,
            "display": display[:120],
        }
        break
    if chosen is None:
        queries_cache[region_query] = {"missing": True, "at": datetime.now(KST).date().isoformat()}
        return None
    queries_cache[region_query] = chosen
    return chosen


# ── 파일 입출력 ─────────────────────────────────────────────────────────────

def load_json(path: Path) -> Any:
    if not path.exists():
        return None
    return json.loads(path.read_text(encoding="utf-8"))


def write_json_atomic(path: Path, payload: Any, indent: int = 2) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(payload, ensure_ascii=False, indent=indent) + "\n"
    handle, temp_name = tempfile.mkstemp(dir=str(path.parent), prefix=".geo-", suffix=".json")
    try:
        with os.fdopen(handle, "w", encoding="utf-8") as stream:
            stream.write(text)
        os.chmod(temp_name, 0o644)
        os.replace(temp_name, path)
    finally:
        if os.path.exists(temp_name):
            os.unlink(temp_name)


def load_cache(path: Path) -> dict[str, Any]:
    raw = load_json(path)
    if not isinstance(raw, dict):
        return {
            "version": CACHE_VERSION, "provider": "OpenStreetMap Nominatim",
            "addresses": {}, "queries": {}, "searches": {},
        }
    raw.setdefault("version", CACHE_VERSION)
    raw.setdefault("provider", "OpenStreetMap Nominatim")
    raw.setdefault("addresses", {})
    raw.setdefault("queries", {})
    raw.setdefault("searches", {})
    return raw


def save_cache(path: Path, cache: dict[str, Any]) -> None:
    cache["updatedAt"] = datetime.now(KST).replace(microsecond=0).isoformat()
    write_json_atomic(path, cache, indent=1)


# ── 실행 ────────────────────────────────────────────────────────────────────

def run(args: argparse.Namespace, search: Callable[[str, RateLimiter], list[dict[str, Any]]] = nominatim_search) -> int:
    data_path = Path(args.data)
    out_path = Path(args.out)
    cache_path = Path(args.cache)

    feed = load_json(data_path)
    if not isinstance(feed, dict) or not isinstance(feed.get("items"), list):
        print(f"오류: {data_path} 에서 broadcasts.json(items)을 읽지 못했습니다.", file=sys.stderr)
        return 2

    cache = load_cache(cache_path)
    addresses: dict[str, Any] = cache["addresses"]
    limiter = RateLimiter(args.rate_limit)
    started = time.monotonic()
    request_counter = [0]
    processed = 0
    network_failed = False

    def time_left() -> bool:
        return args.time_budget > 0 and (time.monotonic() - started) >= args.time_budget

    def stop_handler(signum: int, frame: Any) -> None:  # noqa: ANN401
        raise KeyboardInterrupt

    previous_handler = signal.getsignal(signal.SIGTERM)
    signal.signal(signal.SIGTERM, stop_handler)

    items: list[dict[str, Any]] = feed["items"]
    unique_addresses: list[str] = []
    seen: set[str] = set()
    for item in items:
        address = clean_text(str(item.get("address", "")))
        if address and address not in seen:
            seen.add(address)
            unique_addresses.append(address)

    if args.limit > 0:
        unique_addresses = unique_addresses[: args.limit]

    pending = [
        address for address in unique_addresses
        if args.force
        or address not in addresses
        or not addresses[address].get("status") == "ok"
        or not valid_kr_coord(addresses[address].get("lat"), addresses[address].get("lng"))
    ]
    if args.only_missing:
        # 이미 좌표가 채워진 항목의 주소는 건너뛴다.
        have_coords = {
            clean_text(str(item.get("address", "")))
            for item in items
            if valid_kr_coord(item.get("lat"), item.get("lng"))
        }
        pending = [address for address in pending if address not in have_coords]

    items_by_address: dict[str, dict[str, Any]] = {}
    for item in items:
        address = clean_text(str(item.get("address", "")))
        if address and address not in items_by_address:
            items_by_address[address] = item

    print(f"주소 {len(unique_addresses)}곳(중복 제거) · 이번에 조회할 곳 {len(pending)}곳 · 캐시 {len(addresses)}건")

    try:
        for address in pending:
            if time_left():
                print(f"시간 예산({args.time_budget}초)에 도달해 여기서 멈춥니다. 캐시에 저장하고 다음 실행에서 이어갑니다.")
                break
            item = items_by_address.get(address, {})
            region = str(item.get("region", ""))
            entry = geocode_address(address, region, cache, limiter, search, request_counter)
            addresses[address] = entry
            processed += 1
            if args.verbose:
                if entry.get("status") == "ok":
                    print(
                        f"[{processed}/{len(pending)}] {entry['precision']:<6} "
                        f"{entry['lat']:.5f},{entry['lng']:.5f}  {address}"
                    )
                else:
                    print(f"[{processed}/{len(pending)}] 실패   {address}")
            if processed % 10 == 0:
                save_cache(cache_path, cache)
    except KeyboardInterrupt:
        print("\n중단 신호를 받아 캐시를 저장합니다…")
    except Exception as error:  # noqa: BLE001 — 네트워크 실패 시에도 진행분은 저장한다
        network_failed = True
        print(f"오류로 중단: {error}", file=sys.stderr)
    finally:
        signal.signal(signal.SIGTERM, previous_handler)
        save_cache(cache_path, cache)

    # ── broadcasts.json 에 좌표 반영 ─────────────────────────────────────
    applied = 0
    changed = 0
    for item in items:
        address = clean_text(str(item.get("address", "")))
        entry = addresses.get(address)
        if not isinstance(entry, dict) or entry.get("status") != "ok":
            continue
        if not valid_kr_coord(entry.get("lat"), entry.get("lng")):
            continue
        lat, lng = float(entry["lat"]), float(entry["lng"])
        if item.get("lat") != lat or item.get("lng") != lng:
            changed += 1
        item["lat"], item["lng"] = lat, lng
        applied += 1

    total = len(items)
    with_coords = sum(1 for item in items if valid_kr_coord(item.get("lat"), item.get("lng")))
    precision_counts: dict[str, int] = {}
    for item in items:
        entry = addresses.get(clean_text(str(item.get("address", ""))), {})
        if isinstance(entry, dict) and entry.get("status") == "ok" and valid_kr_coord(item.get("lat"), item.get("lng")):
            key = str(entry.get("precision", "?"))
            precision_counts[key] = precision_counts.get(key, 0) + 1

    print(
        f"좌표 반영 {applied}/{total}곳 (이번 실행 변경 {changed}곳) · "
        f"정밀도 {precision_counts} · 네트워크 요청 {request_counter[0]}건"
    )

    if not args.dry_run and changed > 0:
        feed["notes"] = feed.get("notes", "")
        write_json_atomic(out_path, feed)
        print(f"저장 완료: {out_path}")
    elif args.dry_run:
        print("(dry-run) broadcasts.json 은 쓰지 않았습니다.")
    else:
        print("broadcasts.json 변경 없음")

    if network_failed:
        return 1
    return 0


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="TV맛집노트 주소 지오코딩(OpenStreetMap Nominatim)")
    parser.add_argument("--data", default="public/broadcasts.json", help="입력 broadcasts.json")
    parser.add_argument("--out", default="public/broadcasts.json", help="출력 broadcasts.json")
    parser.add_argument("--cache", default="collector/geocode_cache.json", help="지오코딩 캐시 파일")
    parser.add_argument("--rate-limit", type=float, default=DEFAULT_RATE_SECONDS, help="요청 최소 간격(초)")
    parser.add_argument("--time-budget", type=float, default=0.0, help="이번 실행의 최대 작업 시간(초). 0=제한 없음")
    parser.add_argument("--limit", type=int, default=0, help="이번 실행에서 조회할 최대 주소 수. 0=제한 없음")
    parser.add_argument("--only-missing", action="store_true", help="이미 좌표가 있는 항목은 건너뛴다")
    parser.add_argument("--force", action="store_true", help="캐시가 있어도 다시 조회한다")
    parser.add_argument("--dry-run", action="store_true", help="broadcasts.json 은 쓰지 않는다")
    parser.add_argument("--verbose", action="store_true", help="주소별 결과 출력")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)
    return run(args)


if __name__ == "__main__":
    raise SystemExit(main())
