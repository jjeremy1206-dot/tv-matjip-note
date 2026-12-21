#!/usr/bin/env python3
"""TV맛집노트 Play 스토어 폰 스크린샷 후처리·검증 스크립트.

`StoreScreenshotsTest`(Robolectric + Roborazzi)가 만든 RGBA PNG 를 Play 스토어 규격에 맞게
**24비트 RGB PNG(알파 채널 없음)** 로 다시 저장하고, 모든 파일이 규격을 만족하는지 확인한다.

규격(Play 미리보기 애셋 안내 기준, 이 앱 목표):
  - 1080 × 1920 px (세로 9:16, 긴 변 = 짧은 변 × 16/9 ≤ 2배)
  - 각 변 320 ~ 3,840 px
  - 24비트 PNG(알파 없음), 장당 8MB 이하

실행: python3 store/process_screenshots.py
종료 코드: 0 = 전부 통과, 1 = 규격 위반 있음
"""
from __future__ import annotations

import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent
SCREENSHOT_DIR = ROOT / "screenshots" / "phone"
FEATURE_GRAPHIC = ROOT / "feature-graphic-1024x500.png"

TARGET_W, TARGET_H = 1080, 1920
MAX_BYTES = 8 * 1024 * 1024
SIDES = (320, 3840)


def check_png(
    path: Path,
    expected_size: tuple[int, int],
    max_bytes: int,
    check_phone_aspect: bool = True,
) -> list[str]:
    """PNG 를 RGB 로 정규화하고 규격 위반 사항 목록을 돌려준다(빈 목록 = 통과).

    check_phone_aspect: 폰 스크린샷의 '긴 변 ≤ 짧은 변 × 2'와 변 길이 320~3,840 조건을 검사할지.
    (피처 그래픽 1024×500 은 2:1 을 조금 넘지만 Play 가이드라인 규격 비율이라 검사하지 않는다.)
    """
    errors: list[str] = []
    im = Image.open(path)
    if im.mode != "RGB":
        # RGBA(또는 그 밖의 모드) → 알파 채널을 버리고 RGB(24비트)로 저장
        im.convert("RGB").save(path, format="PNG", optimize=True)
        im = Image.open(path)
    w, h = im.size
    size_bytes = path.stat().st_size
    if (w, h) != expected_size:
        errors.append(f"size {w}x{h} != {expected_size[0]}x{expected_size[1]}")
    if im.mode != "RGB":
        errors.append(f"mode {im.mode} != RGB")
    if im.format != "PNG":
        errors.append(f"format {im.format} != PNG")
    if check_phone_aspect:
        if not (SIDES[0] <= w <= SIDES[1] and SIDES[0] <= h <= SIDES[1]):
            errors.append(f"side out of {SIDES}: {w}x{h}")
        if max(w, h) > 2 * min(w, h):
            errors.append(f"aspect ratio > 2:1 ({w}x{h})")
    if size_bytes > max_bytes:
        errors.append(f"{size_bytes} bytes > {max_bytes}")
    # PNG IHDR color type: 2 = truecolor(RGB, 알파 없음)
    with path.open("rb") as fh:
        header = fh.read(33)
    if header[:8] != b"\x89PNG\r\n\x1a\n" or header[12:16] != b"IHDR":
        errors.append("not a valid PNG header")
    elif header[25] != 2:
        errors.append(f"PNG color type {header[25]} != 2 (RGB, no alpha)")
    return errors


def main() -> int:
    if not SCREENSHOT_DIR.is_dir():
        print(f"스크린샷 폴더가 없습니다: {SCREENSHOT_DIR}", file=sys.stderr)
        return 1
    files = sorted(SCREENSHOT_DIR.glob("*.png"))
    if not files:
        print(f"스크린샷이 없습니다: {SCREENSHOT_DIR}", file=sys.stderr)
        return 1

    failed = False
    print(f"[폰 스크린샷] {SCREENSHOT_DIR}")
    for path in files:
        errors = check_png(path, (TARGET_W, TARGET_H), MAX_BYTES)
        im = Image.open(path)
        status = "OK " if not errors else "FAIL"
        print(f"  {status} {path.name}: {im.size[0]}x{im.size[1]} {im.mode} {path.stat().st_size / 1024:.1f}KB"
              + (f"  <- {'; '.join(errors)}" if errors else ""))
        failed = failed or bool(errors)

    # 피처 그래픽(1024×500, RGB)도 같은 규칙으로 확인한다.
    if FEATURE_GRAPHIC.exists():
        errors = check_png(FEATURE_GRAPHIC, (1024, 500), MAX_BYTES, check_phone_aspect=False)
        im = Image.open(FEATURE_GRAPHIC)
        status = "OK " if not errors else "FAIL"
        print(f"[피처 그래픽] {FEATURE_GRAPHIC.name}: {status} {im.size[0]}x{im.size[1]} {im.mode} "
              f"{FEATURE_GRAPHIC.stat().st_size / 1024:.1f}KB" + (f"  <- {'; '.join(errors)}" if errors else ""))
        failed = failed or bool(errors)
    else:
        print(f"피처 그래픽이 없습니다: {FEATURE_GRAPHIC}", file=sys.stderr)
        failed = True

    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
