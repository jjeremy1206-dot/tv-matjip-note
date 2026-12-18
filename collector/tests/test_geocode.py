#!/usr/bin/env python3
"""지오코더(collector/geocode_broadcasts.py) 순수 함수 검증 — 네트워크 없이 실행.

    python3 collector/tests/test_geocode.py
"""

from __future__ import annotations

import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "collector"))

import geocode_broadcasts as geo  # noqa: E402


class GeocodeHelpersTest(unittest.TestCase):
    def test_parse_road(self) -> None:
        self.assertEqual(geo.parse_road("서울특별시 종로구 계동길 5"), ("계동길", "5", "계동길 5"))
        self.assertEqual(
            geo.parse_road("경기도 안양시 동안구 평촌대로217번길 27 백두프라자6층")[:2],
            ("평촌대로217번길", "27"),
        )
        # 지번 주소(도로명 없음)
        self.assertEqual(geo.parse_road("서울 강남구 대치동 316 은마종합상가"), ("", "", ""))

    def test_road_core_address_strips_trailing_building_info(self) -> None:
        self.assertEqual(
            geo.road_core_address("경기도 안양시 동안구 평촌대로217번길 27 백두프라자6층"),
            "경기도 안양시 동안구 평촌대로217번길 27",
        )
        self.assertEqual(
            geo.road_core_address("서울특별시 종로구 계동길 5"),
            "서울특별시 종로구 계동길 5",
        )

    def test_admin_prefix_stops_at_dong_eup_myeon(self) -> None:
        self.assertEqual(
            geo.admin_prefix("서울 강남구 대치동 316 은마종합상가 지하 A블록"),
            "서울 강남구 대치동",
        )
        self.assertEqual(
            geo.admin_prefix("충북 충주시 수안보면 온천리 793-4"),
            "충북 충주시 수안보면",
        )
        self.assertEqual(
            geo.admin_prefix("부산광역시 기장군 기장읍 대변리 대변항"),
            "부산광역시 기장군 기장읍",
        )
        # 행정구역 토큰이 없으면 빈 문자열
        self.assertEqual(geo.admin_prefix("서울특별시 종로구 계동길 5"), "")

    def test_region_normalization(self) -> None:
        self.assertEqual(geo.normalize_region("서울 마포구"), "서울특별시 마포구")
        self.assertEqual(geo.normalize_region("전남광주 여수시"), "전남광주통합특별시 여수시")
        self.assertEqual(geo.normalize_region("경기 남양주시"), "경기도 남양주시")
        self.assertEqual(geo.sido_of_region("경기 남양주시"), "경기도")
        self.assertEqual(geo.sido_of_region("제주 제주시"), "제주특별자치도")

    def test_valid_kr_coord(self) -> None:
        self.assertTrue(geo.valid_kr_coord(37.5665, 126.9780))
        self.assertTrue(geo.valid_kr_coord(33.4996, 126.5312))
        self.assertFalse(geo.valid_kr_coord(35.6762, 139.6503))  # 도쿄
        self.assertFalse(geo.valid_kr_coord(126.9780, 37.5665))  # 위경도 뒤바뀜
        self.assertFalse(geo.valid_kr_coord("abc", 126.9))
        self.assertFalse(geo.valid_kr_coord(None, None))

    def test_pick_best_candidate_prefers_exact_house(self) -> None:
        candidates = [
            {
                "lat": "37.5851", "lon": "126.9971", "category": "highway", "type": "tertiary",
                "display_name": "성균관로, 명륜1가, 혜화동, 종로구, 서울특별시, 대한민국",
            },
            {
                "lat": "37.5840", "lon": "126.9982", "category": "building", "type": "commercial",
                "display_name": "40, 성균관로, 명륜2가, 혜화동, 종로구, 서울특별시, 대한민국",
            },
        ]
        best = geo.pick_best_candidate(candidates, "성균관로", "40")
        self.assertIsNotNone(best)
        assert best is not None
        self.assertEqual(best["precision"], "exact")
        self.assertAlmostEqual(best["lat"], 37.5840)

    def test_pick_best_candidate_street_only_when_no_house(self) -> None:
        candidates = [
            {
                "lat": "37.5851", "lon": "126.9971", "category": "highway", "type": "tertiary",
                "display_name": "성균관로, 명륜1가, 혜화동, 종로구, 서울특별시, 대한민국",
            },
        ]
        best = geo.pick_best_candidate(candidates, "성균관로", "40")
        assert best is not None
        self.assertEqual(best["precision"], "street")


class FakeLimiter:
    """실제 대기 없이 네트워크 호출만 흉내 낸다."""

    min_interval = 0.0

    def wait(self) -> None:  # pragma: no cover - 대기 없음
        pass


class GeocodeFlowTest(unittest.TestCase):
    def test_exact_address_resolves_in_one_search(self) -> None:
        calls: list[str] = []

        def fake_search(query: str, limiter: object) -> list[dict]:
            calls.append(query)
            if query == "서울특별시 종로구 계동길 5":
                return [{
                    "lat": "37.5776302", "lon": "126.9865835", "category": "place",
                    "type": "house", "display_name": "5, 계동길, 재동, 종로구, 서울특별시, 대한민국",
                }]
            return []

        cache = {"addresses": {}, "queries": {}, "searches": {}}
        entry = geo.geocode_address(
            "서울특별시 종로구 계동길 5", "서울 종로구", cache, FakeLimiter(), fake_search, [0]
        )
        self.assertEqual(entry["status"], "ok")
        self.assertEqual(entry["precision"], "exact")
        self.assertAlmostEqual(entry["lat"], 37.5776302)
        self.assertEqual(calls, ["서울특별시 종로구 계동길 5"])

    def test_trailing_building_name_falls_back_to_road_core(self) -> None:
        def fake_search(query: str, limiter: object) -> list[dict]:
            if query == "경기도 안양시 동안구 평촌대로217번길 27":
                return [{
                    "lat": "37.3902950", "lon": "126.9540960", "category": "building",
                    "type": "commercial",
                    "display_name": "27, 평촌대로217번길, 범계동, 동안구, 안양시, 경기도, 대한민국",
                }]
            return []

        cache = {"addresses": {}, "queries": {}, "searches": {}}
        entry = geo.geocode_address(
            "경기도 안양시 동안구 평촌대로217번길 27 백두프라자6층",
            "경기 안양시 동안구",
            cache, FakeLimiter(), fake_search, [0],
        )
        self.assertEqual(entry["status"], "ok")
        self.assertEqual(entry["precision"], "exact")
        self.assertEqual(entry["query"], "경기도 안양시 동안구 평촌대로217번길 27")

    def test_jibun_address_falls_back_to_dong(self) -> None:
        def fake_search(query: str, limiter: object) -> list[dict]:
            if query == "서울 강남구 대치동":
                return [{
                    "lat": "37.49892", "lon": "127.06579", "category": "place",
                    "type": "quarter", "display_name": "대치동, 대치2동, 강남구, 서울특별시, 대한민국",
                }]
            return []

        cache = {"addresses": {}, "queries": {}, "searches": {}}
        entry = geo.geocode_address(
            "서울 강남구 대치동 316 은마종합상가 지하 A블록",
            "서울 강남구", cache, FakeLimiter(), fake_search, [0],
        )
        self.assertEqual(entry["status"], "ok")
        self.assertEqual(entry["precision"], "dong")
        self.assertAlmostEqual(entry["lat"], 37.49892)

    def test_unknown_address_falls_back_to_region_and_sido(self) -> None:
        def fake_search(query: str, limiter: object) -> list[dict]:
            if query == "서울특별시 마포구":
                return [{
                    "lat": "37.5665710", "lon": "126.9015317", "category": "boundary",
                    "type": "administrative", "display_name": "마포구, 서울특별시, 대한민국",
                }]
            return []

        cache = {"addresses": {}, "queries": {}, "searches": {}}
        entry = geo.geocode_address(
            "서울 마포구 없는길 999", "서울 마포구", cache, FakeLimiter(), fake_search, [0]
        )
        self.assertEqual(entry["status"], "ok")
        self.assertEqual(entry["precision"], "region")
        self.assertAlmostEqual(entry["lat"], 37.5665710)

    def test_no_result_stores_not_found_without_inventing_coordinates(self) -> None:
        def fake_search(query: str, limiter: object) -> list[dict]:
            return []

        cache = {"addresses": {}, "queries": {}, "searches": {}}
        entry = geo.geocode_address(
            "알 수 없는 곳 1", "제주 서귀포시", cache, FakeLimiter(), fake_search, [0]
        )
        self.assertEqual(entry["status"], "not_found")
        self.assertNotIn("lat", entry)
        self.assertNotIn("lng", entry)


if __name__ == "__main__":
    unittest.main(verbosity=2)
