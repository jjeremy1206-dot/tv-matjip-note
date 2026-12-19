#!/usr/bin/env python3
"""TV맛집노트 방송 맛집 수집기.

매일 저녁 GitHub Actions 에서 실행되어 다음 순서로 broadcasts.json 을 갱신한다.

1. `collector/sources.json` 에 등록된 소스(방송사 공개 페이지 등)를 읽어 항목 후보를 뽑는다.
2. `collector/inbox/*.json` 에 쌓인 항목(사람 또는 자동화가 채워 넣은 것)을 읽는다.
3. 필수 사실 정보(방영일·방송사·프로그램·상호·지역·출처)를 검증한다. 확인되지 않은 값은 버린다.
4. 기존 데이터와 병합하고, 오래된 항목은 보관 기간이 지나면 정리한다.
5. `public/broadcasts.json` 에 원자적으로 쓴다(실패하면 기존 파일을 건드리지 않는다).

저작권 원칙: 가게명·주소·메뉴·방영일 같은 '사실 정보'만 옮긴다. 기사 본문이나 방송 영상·화면을
복제하지 않고, 요약은 한 줄 이내로 직접 쓰며, 각 항목에 원문 출처 링크를 남긴다.

사용 예:
    python3 collector/fetch_broadcasts.py \
        --config collector/sources.json \
        --inbox-dir collector/inbox \
        --data public/broadcasts.json \
        --out public/broadcasts.json

오프라인 테스트(네트워크 없이 소스 파싱 확인):
    python3 collector/fetch_broadcasts.py --fixture-map '{"https://example.test/board":"a.html"}'
"""

from __future__ import annotations

import argparse
import hashlib
import html as html_module
import json
import os
import re
import sys
import tempfile
from datetime import date, datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Iterable
from urllib.error import URLError
from urllib.request import Request, urlopen

KST = timezone(timedelta(hours=9))
SCHEMA_VERSION = 1
USER_AGENT = "TVMatjipNote-Collector/0.1 (+https://github.com/)"

REQUIRED_FIELDS = ("airDate", "broadcaster", "program", "restaurant", "region", "sourceUrl")
TEXT_FIELDS = (
    "id", "airDate", "broadcaster", "channel", "program", "episode", "corner",
    "restaurant", "region", "address", "phone", "mainMenu", "priceNote",
    "summary", "sourceUrl", "sourceName", "verifiedAt", "blogUrl",
)
# 지도 표시용 위경도. 숫자(float)로 보존하며, 값이 없거나 범위를 벗어나면 필드를 뺀다.
COORD_FIELDS = ("lat", "lng")
SUMMARY_LIMIT = 160

DATE_PATTERNS = (
    (re.compile(r"(\d{4})[.\-/년]\s*(\d{1,2})[.\-/월]\s*(\d{1,2})"), True),
    (re.compile(r"^(\d{1,2})[.](\d{1,2})$"), False),
)


class CollectorError(Exception):
    """설정/입력이 잘못되어 더 진행할 수 없을 때."""


# ── 값 정리 ──────────────────────────────────────────────────────────────

def strip_html(value: str | None) -> str:
    if not value:
        return ""
    text = re.sub(r"<[^>]+>", " ", value)
    text = html_module.unescape(text)
    text = re.sub(r"\s+", " ", text)
    return text.strip()


def normalize_date(value: str | None, today: date) -> str:
    """여러 표기를 ISO(YYYY-MM-DD) 로. 알 수 없으면 빈 문자열."""
    if not value:
        return ""
    raw = strip_html(value)
    for pattern, has_year in DATE_PATTERNS:
        match = pattern.search(raw)
        if not match:
            continue
        if has_year:
            year, month, day = (int(part) for part in match.groups())
        else:
            year = today.year
            month, day = (int(part) for part in match.groups())
            # 연말에 '12.31' → 다음 해 1.1 같은 경계는 여기서 다루지 않는다(수집 기간이 짧다).
        try:
            return date(year, month, day).isoformat()
        except ValueError:
            return ""
    return ""


def slug(value: str) -> str:
    cleaned = re.sub(r"[^0-9A-Za-z가-힣]+", "-", value).strip("-").lower()
    return cleaned or "item"


def make_id(item: dict[str, str]) -> str:
    if item.get("id"):
        return strip_html(item["id"])
    basis = "|".join(
        item.get(key, "")
        for key in ("airDate", "broadcaster", "program", "restaurant", "region")
    )
    digest = hashlib.sha1(basis.encode("utf-8")).hexdigest()[:8]
    return f"{slug(item['broadcaster'])}-{slug(item['program'])}-{item['airDate'].replace('-', '')}-{digest}"


def clean_summary(value: str, limit: int = SUMMARY_LIMIT) -> str:
    text = strip_html(value)
    if len(text) <= limit:
        return text
    return text[: limit - 1].rstrip() + "…"


def clean_url(value: str) -> str:
    text = strip_html(value)
    return text if re.match(r"^https?://", text) else ""


def normalize_coord(value: Any) -> float | None:
    """위경도 숫자를 정리한다. 숫자가 아니거나 범위를 벗어나면 None."""
    if value is None or isinstance(value, bool):
        return None
    if isinstance(value, str):
        raw = value.strip().replace(",", ".")
        if not raw:
            return None
        try:
            number = float(raw)
        except ValueError:
            return None
    elif isinstance(value, (int, float)):
        number = float(value)
    else:
        return None
    if number != number or number in (float("inf"), float("-inf")):
        return None
    return round(number, 7)


def valid_coord_pair(lat: Any, lng: Any) -> tuple[float, float] | None:
    """대한민국 범위(위도 33~39, 경도 124~132) 안의 위경도 쌍만 돌려준다."""
    nlat, nlng = normalize_coord(lat), normalize_coord(lng)
    if nlat is None or nlng is None:
        return None
    if not (33.0 <= nlat <= 39.0 and 124.0 <= nlng <= 132.0):
        return None
    return nlat, nlng


# ── 소스 읽기 ────────────────────────────────────────────────────────────

def load_json(path: Path) -> Any:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except FileNotFoundError:
        return None
    except json.JSONDecodeError as error:
        raise CollectorError(f"{path} JSON 형식 오류: {error}") from error


def http_get(url: str, timeout: float = 20.0) -> str:
    request = Request(url, headers={"User-Agent": USER_AGENT, "Accept-Language": "ko-KR,ko;q=0.9"})
    with urlopen(request, timeout=timeout) as response:  # noqa: S310 (허용 목록의 소스만 호출)
        charset = response.headers.get_content_charset() or "utf-8"
        return response.read().decode(charset, errors="replace")


def extract_from_html(source: dict[str, Any], body: str, page_url: str) -> list[dict[str, str]]:
    pattern = source.get("entry_pattern")
    if not pattern:
        raise CollectorError(f"소스 '{source.get('id')}' 에 entry_pattern 이 없습니다.")
    try:
        compiled = re.compile(pattern, re.S)
    except re.error as error:
        raise CollectorError(f"소스 '{source.get('id')}' entry_pattern 오류: {error}") from error

    rows: list[dict[str, str]] = []
    for match in compiled.finditer(body):
        groups = match.groupdict()
        row = {key: strip_html(value) for key, value in groups.items() if value}
        if row.get("sourceUrl"):
            row["sourceUrl"] = re.sub(r"^/", page_url.rstrip("/") + "/", row["sourceUrl"])
        rows.append(row)
    return rows


def extract_from_json_source(source: dict[str, Any], body: str) -> list[dict[str, str]]:
    payload = json.loads(body)
    rows = payload.get("items", payload if isinstance(payload, list) else [])
    if not isinstance(rows, list):
        raise CollectorError(f"소스 '{source.get('id')}' 의 items 가 리스트가 아닙니다.")
    return [{key: strip_html(str(value)) for key, value in row.items() if value is not None}
            for row in rows if isinstance(row, dict)]


def collect_from_sources(
    config: dict[str, Any],
    today: date,
    retention_days: int,
    fixture_map: dict[str, str] | None = None,
    verbose: bool = False,
) -> tuple[list[dict[str, str]], list[str]]:
    items: list[dict[str, str]] = []
    problems: list[str] = []

    for source in config.get("sources", []):
        if not source.get("enabled", False):
            continue
        source_id = source.get("id", "?")
        url = strip_html(source.get("url"))
        if not url:
            problems.append(f"[{source_id}] url 이 비어 있어 건너뜁니다.")
            continue

        try:
            if fixture_map and url in fixture_map:
                body = Path(fixture_map[url]).read_text(encoding="utf-8")
            else:
                body = http_get(url)
        except (URLError, OSError, TimeoutError, ValueError) as error:
            problems.append(f"[{source_id}] 내려받기 실패: {error}")
            continue

        try:
            kind = source.get("kind", "html")
            if kind == "json":
                rows = extract_from_json_source(source, body)
            else:
                rows = extract_from_html(source, body, url)
        except (CollectorError, json.JSONDecodeError) as error:
            problems.append(f"[{source_id}] 파싱 실패: {error}")
            continue

        kept = 0
        for row in rows:
            row.setdefault("broadcaster", source.get("broadcaster", ""))
            row.setdefault("channel", source.get("channel", ""))
            row.setdefault("program", source.get("program", ""))
            row.setdefault("corner", source.get("corner", ""))
            row.setdefault("sourceUrl", url)
            row.setdefault("sourceName", source.get("sourceName", source_id))
            normalized = normalize_item(row, today, retention_days)
            if normalized:
                items.append(normalized)
                kept += 1
        if verbose:
            print(f"[{source_id}] 후보 {len(rows)}건 → 검증 통과 {kept}건")

    return items, problems


def collect_from_inbox(inbox_dir: Path, today: date, retention_days: int) -> list[dict[str, str]]:
    items: list[dict[str, str]] = []
    if not inbox_dir.exists():
        return items
    for path in sorted(inbox_dir.glob("*.json")):
        if path.name.endswith(".example.json"):
            continue
        payload = load_json(path)
        if payload is None:
            continue
        rows = payload.get("items", []) if isinstance(payload, dict) else payload
        if not isinstance(rows, list):
            raise CollectorError(f"{path} 의 items 가 리스트가 아닙니다.")
        for row in rows:
            if not isinstance(row, dict):
                continue
            normalized = normalize_item(
                {key: strip_html(str(value)) for key, value in row.items() if value is not None},
                today,
                retention_days,
            )
            if normalized:
                items.append(normalized)
    return items


# ── 검증 ────────────────────────────────────────────────────────────────

MICHELIN_BROADCASTER = "미쉐린"


def is_michelin(item: dict[str, Any]) -> bool:
    """미쉐린 가이드 항목인지. 미쉐린은 방송 회차가 아니라 연간 가이드 선정이라
    방송 수집 보관 기간(retention)과 무관하게 항상 남긴다."""
    return str(item.get("broadcaster", "")).strip() == MICHELIN_BROADCASTER


def normalize_item(row: dict[str, str], today: date, retention_days: int) -> dict[str, str] | None:
    """필수 항목이 확인된 경우에만 정리된 항목을 돌려준다."""
    item = {field: "" for field in TEXT_FIELDS}
    for field in TEXT_FIELDS:
        if field in row:
            item[field] = strip_html(row[field])

    item["airDate"] = normalize_date(item["airDate"], today)
    item["verifiedAt"] = normalize_date(item["verifiedAt"], today) or today.isoformat()
    item["sourceUrl"] = clean_url(item["sourceUrl"])
    item["blogUrl"] = clean_url(item["blogUrl"])
    item["summary"] = clean_summary(item["summary"])
    item["mainMenu"] = clean_summary(item["mainMenu"], 80)
    item["priceNote"] = clean_summary(item["priceNote"], 80)
    item["broadcaster"] = item["broadcaster"].upper() if item["broadcaster"].isascii() else item["broadcaster"]

    for required in REQUIRED_FIELDS:
        if not item.get(required):
            return None

    air_date = date.fromisoformat(item["airDate"])
    # 미쉐린 항목은 발표일이 오래돼도 보관 기간으로 자르지 않는다.
    if not is_michelin(item):
        if air_date < today - timedelta(days=retention_days) or air_date > today + timedelta(days=1):
            return None

    coords = valid_coord_pair(row.get("lat"), row.get("lng"))
    if coords is not None:
        item["lat"], item["lng"] = coords

    item["id"] = make_id(item)
    return item


def merge_items(
    existing: Iterable[dict[str, str]],
    incoming: Iterable[dict[str, str]],
    today: date,
    retention_days: int,
) -> list[dict[str, str]]:
    merged: dict[str, dict[str, str]] = {}
    for item in existing:
        if not isinstance(item, dict):
            continue
        item_id = strip_html(item.get("id", ""))
        air = normalize_date(item.get("airDate", ""), today)
        if not item_id or not air:
            continue
        merged[item_id] = item
    for item in incoming:
        merged[item["id"]] = item

    cutoff = today - timedelta(days=retention_days)
    kept = [
        item for item in merged.values()
        if normalize_date(item.get("airDate", ""), today)
        and (
            is_michelin(item)
            or date.fromisoformat(normalize_date(item.get("airDate", ""), today)) >= cutoff
        )
    ]
    kept.sort(
        key=lambda entry: (
            entry.get("airDate", ""),
            entry.get("broadcaster", ""),
            entry.get("program", ""),
            entry.get("restaurant", ""),
        ),
        reverse=True,
    )
    return kept


def build_feed(items: list[dict[str, Any]], generated_by: str, notes: str) -> dict[str, Any]:
    ordered: list[dict[str, Any]] = []
    for item in items:
        row: dict[str, Any] = {field: item.get(field, "") for field in TEXT_FIELDS}
        # 기존 데이터에 저장된 위경도(지도 좌표)는 병합 때마다 지워지지 않게 그대로 보존한다.
        coords = valid_coord_pair(item.get("lat"), item.get("lng"))
        if coords is not None:
            row["lat"], row["lng"] = coords
        ordered.append(row)
    return {
        "schemaVersion": SCHEMA_VERSION,
        "updatedAt": datetime.now(KST).replace(microsecond=0).isoformat(),
        "generatedBy": generated_by,
        "notes": notes,
        "items": ordered,
    }


def write_atomic(path: Path, payload: dict[str, Any]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(payload, ensure_ascii=False, indent=2) + "\n"
    handle, temp_name = tempfile.mkstemp(dir=str(path.parent), prefix=".broadcasts-", suffix=".json")
    try:
        with os.fdopen(handle, "w", encoding="utf-8") as stream:
            stream.write(text)
        os.chmod(temp_name, 0o644)
        os.replace(temp_name, path)
    finally:
        if os.path.exists(temp_name):
            os.unlink(temp_name)


# ── 실행 ────────────────────────────────────────────────────────────────

def run(args: argparse.Namespace) -> int:
    today = date.fromisoformat(args.today) if args.today else datetime.now(KST).date()
    config_path = Path(args.config)
    config = load_json(config_path) or {}
    if not isinstance(config, dict):
        raise CollectorError(f"{config_path} 형식이 올바르지 않습니다.")

    data_path = Path(args.data)
    existing_feed = load_json(data_path) or {}
    existing_items = existing_feed.get("items", []) if isinstance(existing_feed, dict) else []

    fixture_map = json.loads(args.fixture_map) if args.fixture_map else {}

    source_items, problems = collect_from_sources(
        config, today, args.retention_days, fixture_map=fixture_map, verbose=args.verbose
    )
    inbox_items = collect_from_inbox(Path(args.inbox_dir), today, args.retention_days)

    for problem in problems:
        print(f"경고: {problem}", file=sys.stderr)

    incoming = source_items + inbox_items
    print(f"수집 후보 {len(source_items)}건(소스) + {len(inbox_items)}건(인박스)")

    merged = merge_items(existing_items, incoming, today, args.retention_days)
    if not merged:
        print("경고: 병합 후 남은 항목이 없습니다. 기존 파일을 덮어쓰지 않습니다.", file=sys.stderr)
        return 3

    feed = build_feed(
        merged,
        generated_by=args.generated_by,
        notes=(
            "방송사 공개 자료와 방송 직후 보도로 확인한 사실 정보만 수록합니다. "
            "확인되지 않은 주소·전화·가격은 비워 두고, 각 항목에 원문 출처 링크를 붙입니다."
        ),
    )

    out_path = Path(args.out)
    if args.dry_run:
        print(json.dumps(feed, ensure_ascii=False, indent=2)[:2000])
        print(f"(dry-run) {out_path} 에 쓰지 않았습니다. 항목 {len(merged)}곳")
        return 0

    before = data_path.read_text(encoding="utf-8") if data_path.exists() else ""
    after = json.dumps(feed, ensure_ascii=False, indent=2) + "\n"
    if before.strip() == after.strip():
        print(f"변경 없음: {out_path} (항목 {len(merged)}곳)")
        return 0

    write_atomic(out_path, feed)
    print(f"저장 완료: {out_path} (항목 {len(merged)}곳, 새 항목 {len(incoming)}건 반영 시도)")
    return 0


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="TV맛집노트 방송 맛집 수집기")
    parser.add_argument("--config", default="collector/sources.json", help="소스 설정 파일")
    parser.add_argument("--inbox-dir", default="collector/inbox", help="수동/자동 인박스 폴더")
    parser.add_argument("--data", default="public/broadcasts.json", help="기존 데이터 파일(병합 기준)")
    parser.add_argument("--out", default="public/broadcasts.json", help="결과 파일")
    parser.add_argument("--retention-days", type=int, default=30, help="보관 기간(일)")
    parser.add_argument("--today", default="", help="기준 날짜(YYYY-MM-DD). 테스트용")
    parser.add_argument("--generated-by", default="github-actions-collector", help="generatedBy 값")
    parser.add_argument("--fixture-map", default="", help='URL→로컬 파일 매핑 JSON. 오프라인 테스트용')
    parser.add_argument("--dry-run", action="store_true", help="파일을 쓰지 않고 결과만 확인")
    parser.add_argument("--verbose", action="store_true", help="소스별 처리 결과 출력")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)
    try:
        return run(args)
    except CollectorError as error:
        print(f"오류: {error}", file=sys.stderr)
        return 2
    except Exception as error:  # noqa: BLE001 - 워크플로가 실패를 알아야 한다
        print(f"예상하지 못한 오류: {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
