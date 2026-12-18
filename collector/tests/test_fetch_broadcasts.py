#!/usr/bin/env python3
"""수집기 동작 검증(네트워크 없이 실행).

    python3 collector/tests/test_fetch_broadcasts.py
"""

from __future__ import annotations

import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "collector" / "fetch_broadcasts.py"
FIXTURE = ROOT / "collector" / "tests" / "fixture_board.html"

ENTRY_PATTERN = (
    r"<tr[^>]*>.*?(?P<airDate>\d{4}[.-]\d{1,2}[.-]\d{1,2}).*?"
    r"<td[^>]*>(?P<corner>[^<]*)</td>.*?"
    r"<td[^>]*>(?P<restaurant>[^<]*)</td>.*?"
    r"<td[^>]*>(?P<region>[^<]*)</td>.*?"
    r"<td[^>]*>(?P<address>[^<]*)</td>.*?"
    r"<td[^>]*>(?P<phone>[^<]*)</td>.*?</tr>"
)


class CollectorTest(unittest.TestCase):
    def setUp(self) -> None:
        self.temp = tempfile.TemporaryDirectory()
        self.dir = Path(self.temp.name)
        (self.dir / "inbox").mkdir()
        (self.dir / "public").mkdir()

        self.config = {
            "sources": [
                {
                    "id": "fixture",
                    "enabled": True,
                    "kind": "html",
                    "broadcaster": "SBS",
                    "channel": "SBS",
                    "program": "생방송 투데이",
                    "sourceName": "테스트 게시판",
                    "url": "https://example.test/board",
                    "entry_pattern": ENTRY_PATTERN,
                },
                {
                    "id": "disabled",
                    "enabled": False,
                    "url": "https://example.test/never",
                },
            ]
        }
        (self.dir / "config.json").write_text(
            json.dumps(self.config, ensure_ascii=False), encoding="utf-8"
        )

        self.existing = {
            "schemaVersion": 1,
            "updatedAt": "2026-12-14T21:00:00+09:00",
            "generatedBy": "manual-seed",
            "items": [
                {
                    "id": "keep-me",
                    "airDate": "2026-12-12",
                    "broadcaster": "KBS",
                    "program": "동네 한 바퀴",
                    "restaurant": "기존식당",
                    "region": "서울 성동구",
                    "sourceUrl": "https://example.com/keep",
                },
                {
                    "id": "too-old",
                    "airDate": "2026-09-01",
                    "broadcaster": "KBS",
                    "program": "동네 한 바퀴",
                    "restaurant": "오래된식당",
                    "region": "서울 성동구",
                    "sourceUrl": "https://example.com/old",
                },
            ],
        }
        (self.dir / "public" / "broadcasts.json").write_text(
            json.dumps(self.existing, ensure_ascii=False), encoding="utf-8"
        )

        inbox = {
            "items": [
                {
                    "airDate": "12.13",
                    "broadcaster": "MBN",
                    "program": "전현무계획4",
                    "restaurant": "인박스식당",
                    "region": "강원 원주시",
                    "address": "강원 원주시 어딘가 1",
                    "mainMenu": "알탕",
                    "summary": "방송에서 소개된 내용을 한 줄로 정리했다.",
                    "sourceUrl": "https://example.com/inbox",
                    "blogUrl": "https://blog.naver.com/example/123",
                },
                {
                    "airDate": "2026-12-13",
                    "broadcaster": "MBN",
                    "program": "전현무계획4",
                    "restaurant": "",
                    "region": "강원 원주시",
                    "sourceUrl": "https://example.com/invalid",
                },
            ]
        }
        (self.dir / "inbox" / "2026-12-13.json").write_text(
            json.dumps(inbox, ensure_ascii=False), encoding="utf-8"
        )
        (self.dir / "inbox" / "sample.example.json").write_text(
            json.dumps({"items": [{"restaurant": "무시되는예시"}]}, ensure_ascii=False),
            encoding="utf-8",
        )

    def tearDown(self) -> None:
        self.temp.cleanup()

    def run_collector(self, *extra: str) -> subprocess.CompletedProcess:
        command = [
            sys.executable,
            str(SCRIPT),
            "--config", str(self.dir / "config.json"),
            "--inbox-dir", str(self.dir / "inbox"),
            "--data", str(self.dir / "public" / "broadcasts.json"),
            "--out", str(self.dir / "public" / "broadcasts.json"),
            "--today", "2026-12-14",
            "--fixture-map", json.dumps({"https://example.test/board": str(FIXTURE)}),
            *extra,
        ]
        return subprocess.run(command, capture_output=True, text=True, cwd=ROOT)

    def read_feed(self) -> dict:
        return json.loads((self.dir / "public" / "broadcasts.json").read_text(encoding="utf-8"))

    def test_merges_sources_and_inbox_and_drops_expired(self) -> None:
        result = self.run_collector()
        self.assertEqual(result.returncode, 0, result.stderr)

        feed = self.read_feed()
        names = {item["restaurant"] for item in feed["items"]}
        self.assertIn("기존식당", names)
        self.assertIn("테스트식당", names)
        self.assertIn("두번째식당", names)
        self.assertIn("인박스식당", names)
        self.assertNotIn("오래된식당", names)
        self.assertNotIn("형식이깨진행", names)
        self.assertNotIn("", names)

        self.assertEqual(feed["generatedBy"], "github-actions-collector")
        # updatedAt 은 실행 시각(ISO 8601)이라 날짜가 아니라 형식만 확인한다.
        self.assertIn("T", feed["updatedAt"])
        self.assertRegex(feed["updatedAt"], r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}[+-]\d{2}:\d{2}$")
        self.assertEqual(feed["schemaVersion"], 1)

    def test_source_fields_fill_from_config_and_page_url(self) -> None:
        self.run_collector()
        item = next(i for i in self.read_feed()["items"] if i["restaurant"] == "테스트식당")
        self.assertEqual(item["broadcaster"], "SBS")
        self.assertEqual(item["program"], "생방송 투데이")
        self.assertEqual(item["airDate"], "2026-12-14")
        self.assertEqual(item["corner"], "대식가")
        self.assertEqual(item["sourceUrl"], "https://example.test/board")
        self.assertEqual(item["verifiedAt"], "2026-12-14")
        self.assertTrue(item["id"])

    def test_blog_url_is_kept_when_valid_and_dropped_when_not(self) -> None:
        result = self.run_collector()
        self.assertEqual(result.returncode, 0, result.stderr)
        items = {item["restaurant"]: item for item in self.read_feed()["items"]}

        # 인박스에 넘긴 블로그 글이 그대로 남는다.
        self.assertEqual(items["인박스식당"]["blogUrl"], "https://blog.naver.com/example/123")
        # 블로그 글이 없는 항목은 빈 문자열(앱은 네이버 블로그 검색으로 대체한다).
        self.assertEqual(items["테스트식당"]["blogUrl"], "")

        # http 주소가 아닀 값은 버린다.
        inbox = {
            "items": [
                {
                    "airDate": "2026-12-13",
                    "broadcaster": "MBN",
                    "program": "전현무계획4",
                    "restaurant": "엉터리블로그식당",
                    "region": "강원 원주시",
                    "sourceUrl": "https://example.com/inbox2",
                    "blogUrl": "blog.naver.com/no-scheme",
                }
            ]
        }
        (self.dir / "inbox" / "2026-12-13.json").write_text(
            json.dumps(inbox, ensure_ascii=False), encoding="utf-8"
        )
        self.run_collector()
        items = {item["restaurant"]: item for item in self.read_feed()["items"]}
        self.assertEqual(items["엉터리블로그식당"]["blogUrl"], "")

    def test_items_are_sorted_by_air_date_desc(self) -> None:
        self.run_collector()
        dates = [item["airDate"] for item in self.read_feed()["items"]]
        self.assertEqual(dates, sorted(dates, reverse=True))

    def test_dry_run_does_not_touch_file(self) -> None:
        before = (self.dir / "public" / "broadcasts.json").read_text(encoding="utf-8")
        result = self.run_collector("--dry-run")
        self.assertEqual(result.returncode, 0, result.stderr)
        after = (self.dir / "public" / "broadcasts.json").read_text(encoding="utf-8")
        self.assertEqual(before, after)

    def test_coordinates_are_preserved_and_validated(self) -> None:
        # 기존 항목의 위경도는 병합 뒤에도 숫자(float) 그대로 남아야 한다.
        existing = self.existing["items"][0]
        existing["lat"] = 37.5635123
        existing["lng"] = 126.9825432
        (self.dir / "public" / "broadcasts.json").write_text(
            json.dumps(self.existing, ensure_ascii=False), encoding="utf-8"
        )
        # 인박스에 좌표가 있으면 살리고, 범위를 벗어난 좌표는 버린다.
        inbox_path = self.dir / "inbox" / "2026-12-13.json"
        inbox = json.loads(inbox_path.read_text(encoding="utf-8"))
        inbox["items"][0]["lat"] = "37.8813"
        inbox["items"][0]["lng"] = "127.7298"
        inbox_path.write_text(json.dumps(inbox, ensure_ascii=False), encoding="utf-8")

        result = self.run_collector()
        self.assertEqual(result.returncode, 0, result.stderr)
        items = {item["restaurant"]: item for item in self.read_feed()["items"]}

        self.assertEqual(items["기존식당"]["lat"], 37.5635123)
        self.assertEqual(items["기존식당"]["lng"], 126.9825432)
        self.assertIsInstance(items["기존식당"]["lat"], float)
        self.assertEqual(items["인박스식당"]["lat"], 37.8813)
        self.assertEqual(items["인박스식당"]["lng"], 127.7298)
        # 좌표가 없는 항목에는 lat/lng 키가 생기지 않는다.
        self.assertNotIn("lat", items["테스트식당"])
        self.assertNotIn("lng", items["테스트식당"])

        # 범위 밖·숫자 아닌 좌표는 버린다.
        existing["lat"] = 999.0
        existing["lng"] = 126.98
        (self.dir / "public" / "broadcasts.json").write_text(
            json.dumps(self.existing, ensure_ascii=False), encoding="utf-8"
        )
        inbox["items"][0]["lat"] = "abc"
        inbox["items"][0]["lng"] = "127.7"
        inbox_path.write_text(json.dumps(inbox, ensure_ascii=False), encoding="utf-8")
        self.run_collector()
        items = {item["restaurant"]: item for item in self.read_feed()["items"]}
        self.assertNotIn("lat", items["기존식당"])
        self.assertNotIn("lat", items["인박스식당"])

    def test_failed_sources_do_not_wipe_existing_data(self) -> None:
        config = {"sources": [{"id": "broken", "enabled": True, "url": "http://127.0.0.1:1/none"}]}
        (self.dir / "config.json").write_text(json.dumps(config), encoding="utf-8")
        (self.dir / "inbox" / "2026-12-13.json").unlink()

        result = self.run_collector()
        self.assertEqual(result.returncode, 0, result.stderr)
        feed = self.read_feed()
        self.assertEqual({item["restaurant"] for item in feed["items"]}, {"기존식당"})
        self.assertIn("내려받기 실패", result.stderr)


if __name__ == "__main__":
    unittest.main(verbosity=2)
