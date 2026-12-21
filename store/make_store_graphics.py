#!/usr/bin/env python3
"""TV맛집노트 Play Store 그래픽 생성 스크립트.

준비물: Pillow(PIL), Noto Sans CJK KR 폰트
입력 : /workspace/downloads/tv-matjip-logo-bold-1.png (1024×1024 3D 로고)
출력 :
  - store/icon-512.png               (512×512, Play Store 등록용 아이콘)
  - store/feature-graphic-1024x500.png (1024×500, Play Store 그래픽 이미지)

실행: python3 store/make_store_graphics.py
"""
from __future__ import annotations

import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent
LOGO = Path("/workspace/downloads/tv-matjip-logo-bold-1.png")
FONT_REGULAR = "/usr/share/fonts/pickle-hwp/NotoSansCJKkr-Regular.ttf"
ICON_OUT = ROOT / "icon-512.png"
FEATURE_OUT = ROOT / "feature-graphic-1024x500.png"

FEATURE_W, FEATURE_H = 1024, 500
TITLE = "TV맛집노트"
# 부제(2026-12-21): 유튜브 셀럽·미쉐린 가이드 수록 맛집까지 담는다는 점을 알린다.
# '미쉐린 공식'·'미쉐린 선정 앱' 같은 제휴 오인 문구는 쓰지 않는다('수록'은 사실 표기).
SUBTITLE = "TV·유튜브에 나온 맛집, 미쉐린 가이드 수록 맛집까지 한 번에"
# 한 줄로는 텍스트 영역(약 470px)에 들어가지 않아 쉼표 뒤에서 두 줄로 나눈다.
SUBTITLE_LINES = ["TV·유튜브에 나온 맛집,", "미쉐린 가이드 수록 맛집까지 한 번에"]
# 글자가 가장자리 잘림 영역에 걸리지 않도록 남기는 오른쪽 여백(px)
SAFE_RIGHT_MARGIN = 44


def make_icon(logo: Image.Image) -> None:
    """512×512 아이콘: 원본 로고를 Lanczos 로 줄여 저장한다(Play 아이콘은 512×512 32-bit PNG)."""
    icon = logo.convert("RGB").resize((512, 512), Image.LANCZOS)
    icon.save(ICON_OUT, format="PNG", optimize=True)
    print(f"wrote {ICON_OUT} {icon.size} {ICON_OUT.stat().st_size/1024:.1f}KB")


def fit_background_model(logo: Image.Image, band: int = 16) -> np.ndarray:
    """로고 테두리(배경) 픽셀에서 bilinear 색 모델 [a,b,c,d](RGB 3열) 을 최소제곱으로 맞춘다.

    배경은 c(u,v) = a + b*u + c*v + d*u*v (u,v 는 0..1 정규화 좌표).
    """
    arr = np.asarray(logo.convert("RGB"), dtype=np.float64) / 255.0
    h, w, _ = arr.shape
    ys, xs = np.mgrid[0:h, 0:w]
    mask = (xs < band) | (xs >= w - band) | (ys < band) | (ys >= h - band)
    # 테두리에서도 안쪽 TV 그림자와 겹치지 않도록 4px 안쪽 띠만 쓴다
    mask &= ~((xs < 4) & (ys < 4))
    u = xs[mask] / (w - 1)
    v = ys[mask] / (h - 1)
    A = np.stack([np.ones_like(u), u, v, u * v], axis=1)
    Y = arr[mask]  # (N,3)
    coef, *_ = np.linalg.lstsq(A, Y, rcond=None)  # (4,3)
    return coef


def render_background(coef: np.ndarray, width: int, height: int, scale: float, ox: float) -> np.ndarray:
    """캔버스 픽셀 (x,y) → 로고 좌표 u=((x-ox)/scale)/(1024-1), v=(y/scale)/(1024-1) 로 bilinear 모델을 평가."""
    xs = (np.arange(width) - ox) / scale
    ys = np.arange(height) / scale
    u = xs / 1023.0
    v = ys / 1023.0
    U, V = np.meshgrid(u, v)
    out = (
        coef[0][None, None, :]
        + coef[1][None, None, :] * U[..., None]
        + coef[2][None, None, :] * V[..., None]
        + coef[3][None, None, :] * U[..., None] * V[..., None]
    )
    return np.clip(out, 0, 1)


def make_feature_graphic(logo: Image.Image) -> None:
    logo = logo.convert("RGB")
    coef = fit_background_model(logo)

    logo_size = 468  # 부제 두 줄이 들어가도록 로고를 살짝 줄인다(세로 가운데 정렬)
    scale = logo_size / logo.size[1]
    ox = 22  # 로고 왼쪽 여백
    oy = (FEATURE_H - logo_size) // 2
    bg = render_background(coef, FEATURE_W, FEATURE_H, scale, ox)
    canvas = Image.fromarray((bg * 255).round().astype(np.uint8), mode="RGB")

    # 로고를 468×468 로 줄여 가운데에 붙이고, 경계 14px 는 페더링해 배경과 자연스럽게 잇는다.
    small = logo.resize((logo_size, logo_size), Image.LANCZOS)
    feather = 14
    mask = Image.new("L", (logo_size, logo_size), 255)
    md = ImageDraw.Draw(mask)
    for i in range(feather):
        alpha = int(255 * (i + 1) / (feather + 1))
        md.rectangle([i, i, logo_size - 1 - i, logo_size - 1 - i], outline=alpha)
    canvas.paste(small, (ox, oy), mask)

    draw = ImageDraw.Draw(canvas)

    # ── 텍스트: 시스템 한글 폰트(Noto Sans CJK KR)로 렌더링. 굵기는 stroke 로 보강 ──
    text_left = ox + logo_size + 24
    text_right = FEATURE_W - SAFE_RIGHT_MARGIN
    max_text_w = text_right - text_left

    def fit_font(text: str, start: int, min_size: int, stroke: int) -> ImageFont.FreeTypeFont:
        size = start
        while size > min_size:
            f = ImageFont.truetype(FONT_REGULAR, size)
            bbox = draw.textbbox((0, 0), text, font=f, stroke_width=stroke)
            if bbox[2] - bbox[0] <= max_text_w:
                return f
            size -= 1
        return ImageFont.truetype(FONT_REGULAR, min_size)

    title_font = fit_font(TITLE, 88, 48, stroke=3)
    # 부제는 모든 줄이 같은 크기로 텍스트 영역 안에 들어가는 가장 큰 크기를 쓴다.
    sub_lines = SUBTITLE_LINES if " ".join(SUBTITLE_LINES) == SUBTITLE else [SUBTITLE]
    sub_size = 32
    while sub_size > 18:
        f = ImageFont.truetype(FONT_REGULAR, sub_size)
        if all(
            draw.textbbox((0, 0), line, font=f, stroke_width=1)[2]
            - draw.textbbox((0, 0), line, font=f, stroke_width=1)[0]
            <= max_text_w
            for line in sub_lines
        ):
            break
        sub_size -= 1
    sub_font = ImageFont.truetype(FONT_REGULAR, sub_size)

    def draw_text_with_shadow(
        pos: tuple[int, int],
        text: str,
        font: ImageFont.FreeTypeFont,
        fill: tuple[int, int, int, int],
        stroke: int,
    ) -> tuple[int, int, int, int]:
        x, y = pos
        # 그림자 레이어
        shadow = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
        sd = ImageDraw.Draw(shadow)
        sd.text((x, y + 5), text, font=font, fill=(110, 30, 12, 120), stroke_width=stroke,
                stroke_fill=(110, 30, 12, 120))
        shadow = shadow.filter(ImageFilter.GaussianBlur(6))
        canvas.paste(Image.alpha_composite(canvas.convert("RGBA"), shadow).convert("RGB"), (0, 0))
        # 본문
        layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
        ld = ImageDraw.Draw(layer)
        ld.text((x, y), text, font=font, fill=fill, stroke_width=stroke, stroke_fill=fill)
        canvas.paste(Image.alpha_composite(canvas.convert("RGBA"), layer).convert("RGB"), (0, 0))
        return draw.textbbox((x, y), text, font=font, stroke_width=stroke)

    # 세로 가운데 정렬: 제목 + 부제(1~2줄) 블록 높이 계산
    tb = draw.textbbox((0, 0), TITLE, font=title_font, stroke_width=3)
    sbs = [draw.textbbox((0, 0), line, font=sub_font, stroke_width=1) for line in sub_lines]
    gap = 16
    sub_line_gap = 8
    title_h = tb[3] - tb[1]
    line_h = max(sb[3] - sb[1] for sb in sbs)
    sub_h = line_h * len(sub_lines) + sub_line_gap * (len(sub_lines) - 1)
    total_h = title_h + gap + sub_h
    top = (FEATURE_H - total_h) // 2
    title_y = top - tb[1]

    # 제목·부제 모두 텍스트 영역 기준 가운데 정렬
    tbbox = draw.textbbox((0, 0), TITLE, font=title_font, stroke_width=3)
    tx = text_left + (max_text_w - (tbbox[2] - tbbox[0])) // 2 - tbbox[0]
    draw_text_with_shadow((tx, title_y), TITLE, title_font, (255, 255, 255, 255), stroke=3)

    line_top = top + title_h + gap
    for i, (line, sb) in enumerate(zip(sub_lines, sbs)):
        lx = text_left + (max_text_w - (sb[2] - sb[0])) // 2 - sb[0]
        ly = line_top + i * (line_h + sub_line_gap) - sb[1]
        draw_text_with_shadow((lx, ly), line, sub_font, (255, 255, 255, 235), stroke=1)
        print(f"subtitle line {i + 1}: '{line}' bbox x=[{lx + sb[0]}, {lx + sb[2]}] (text area {text_left}..{text_right})")

    canvas = canvas.convert("RGB")
    canvas.save(FEATURE_OUT, format="PNG", optimize=True)
    print(f"wrote {FEATURE_OUT} {canvas.size} mode={canvas.mode} {FEATURE_OUT.stat().st_size/1024:.1f}KB")


def main() -> int:
    if not LOGO.exists():
        print(f"로고 파일이 없습니다: {LOGO}", file=sys.stderr)
        return 1
    if not Path(FONT_REGULAR).exists():
        print(f"한글 폰트가 없습니다: {FONT_REGULAR}", file=sys.stderr)
        return 1
    logo = Image.open(LOGO)
    make_icon(logo)
    make_feature_graphic(logo)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
