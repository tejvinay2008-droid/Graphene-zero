"""
Generates 17 1080x1520 App Store-style promotional showcase cards for Graphene Zero
from genuine screenshots in ./images/ into ./docs/screenshots/cards/.
"""

from __future__ import annotations

import math
import os
import random
from pathlib import Path
from typing import Tuple

from PIL import Image, ImageDraw, ImageFilter, ImageFont


ROOT_DIR = Path(__file__).resolve().parent.parent
IMAGES_DIR = ROOT_DIR / "images"
OUTPUT_DIR = ROOT_DIR / "docs" / "screenshots" / "cards"

CARD_W = 1080
CARD_H = 1520

TOP_BG = (46, 56, 65)        # #2E3841 dark slate top
UPPER_MID_BG = (40, 49, 58)  # #28313A slate mid
LOWER_MID_BG = (26, 30, 35)  # #1A1E23 deep slate-charcoal
BOTTOM_BG = (17, 20, 25)     # #111419 deep charcoal bottom
WARM_GLOW_COLOR = (74, 67, 59)  # #4A433B subtle warm center glow

HEADLINE_COLOR = (243, 246, 250, 255)  # #F3F6FA crisp off-white
SUBTITLE_COLOR = (184, 194, 204, 255)  # #B8C2CC soft muted slate

PHONE_BODY_COLOR = (17, 20, 24, 255)       # #111418 dark chassis
PHONE_RIM_COLOR = (156, 170, 186, 115)     # subtle metallic rim
PHONE_INNER_RIM = (34, 39, 46, 255)

CARDS_SPEC = [
    (
        "card_01.png",
        "WhatsApp Image 2026-12-16 at 6.32.38 PM.jpeg",
        "Pick Your Languages",
        "Select music languages on first launch\nto tailor your personal Home mixes",
    ),
    (
        "card_02.png",
        "WhatsApp Image 2026-12-16 at 6.32.40 PM.jpeg",
        "Follow Top Artists",
        "Choose 3 or more artists in a clean grid\nto jump-start tailored discovery",
    ),
    (
        "card_03.png",
        "WhatsApp Image 2026-12-16 at 6.32.40 PM (1).jpeg",
        "Dynamic Home Picks",
        "Live featured card, Most Listened hub,\nEQ curve & fresh 5-song recommendations",
    ),
    (
        "card_04.png",
        "WhatsApp Image 2026-12-16 at 6.32.44 PM.jpeg",
        "Fast Scoped Search",
        "Filter Songs, Videos, Playlists & Artists\nwith saved recent search history",
    ),
    (
        "card_05.png",
        "WhatsApp Image 2026-12-16 at 6.32.44 PM (2).jpeg",
        "Classic Grid Player",
        "Signature charcoal grid canvas with\n1:1 square art & audio/video toggle",
    ),
    (
        "card_06.png",
        "WhatsApp Image 2026-12-16 at 6.32.44 PM (1).jpeg",
        "Ambient Light Glow",
        "Diffused color glow sampled live\nfrom the active track's artwork",
    ),
    (
        "card_07.png",
        "Untitled.jpg",
        "Time-Synced Lyrics",
        "Smooth scrolling LRCLIB lyrics with\nbuilt-in manual .lrc editing support",
    ),
    (
        "card_08.png",
        "WhatsApp Image 2026-12-16 at 6.32.45 PM.jpeg",
        "Pro Equalizer & DSP",
        "Interactive 5-band EQ curve with\nSpatial Audio & Dolby Atmos processing",
    ),
    (
        "card_09.png",
        "WhatsApp Image 2026-12-16 at 6.32.41 PM.jpeg",
        "Offline-First Library",
        "Unified songs list with downloaded\nbadges, quick delete & instant playback",
    ),
    (
        "card_10.png",
        "WhatsApp Image 2026-12-16 at 6.32.41 PM (1).jpeg",
        "Custom Cover Playlists",
        "Pinned Favorite banner, Downloads & custom\nimage, GIF or video playlist covers",
    ),
    (
        "card_11.png",
        "WhatsApp Image 2026-12-16 at 6.32.42 PM (1).jpeg",
        "Seamless Hero Fade",
        "Flush-top playlist artwork fading cleanly\ninto background grid lines & tracklist",
    ),
    (
        "card_12.png",
        "WhatsApp Image 2026-12-16 at 6.32.42 PM (2).jpeg",
        "Sort & Custom Order",
        "Shuffle, Play all & custom-ordered tracks\ninside any user or imported playlist",
    ),
    (
        "card_13.png",
        "WhatsApp Image 2026-12-16 at 6.32.43 PM.jpeg",
        "Live GIF & Video Art",
        "Assign muted looping videos or GIFs as\nyour live playlist hero cover header",
    ),
    (
        "card_14.png",
        "WhatsApp Image 2026-12-16 at 6.32.41 PM (2).jpeg",
        "Followed Artists Hub",
        "Two-column artist showcase with quick\nFollow state & persistent mini-player",
    ),
    (
        "card_15.png",
        "WhatsApp Image 2026-12-16 at 6.32.43 PM (1).jpeg",
        "Artist Discography",
        "Inspect artist top tracks, browse online\nreleases, stream or save for offline use",
    ),
    (
        "card_16.png",
        "WhatsApp Image 2026-12-16 at 6.32.42 PM.jpeg",
        "3 App & Player Themes",
        "Switch Default, Frost Blur & Ambient Light\nwith live preview cards & grid toggle",
    ),
    (
        "card_17.png",
        "WhatsApp Image 2026-12-16 at 6.32.43 PM (2).jpeg",
        "Import & Auto-Backup",
        "Import YouTube Music or Spotify playlists\nand auto-save data to your SAF folder",
    ),
]


def load_font(bold: bool, size: int) -> ImageFont.FreeTypeFont:
    candidates = (
        [
            r"C:\Windows\Fonts\segoeuib.ttf",
            r"C:\Windows\Fonts\arialbd.ttf",
            str(ROOT_DIR / "android/app/src/wasmJsMain/resources/fonts/NotoSans.ttf"),
        ]
        if bold
        else [
            r"C:\Windows\Fonts\segoeui.ttf",
            r"C:\Windows\Fonts\arial.ttf",
            str(ROOT_DIR / "android/app/src/wasmJsMain/resources/fonts/NotoSans.ttf"),
        ]
    )
    for path in candidates:
        if os.path.exists(path):
            return ImageFont.truetype(path, size=size)
    return ImageFont.load_default()


def _lerp_rgb(a: Tuple[int, int, int], b: Tuple[int, int, int], t: float) -> Tuple[float, float, float]:
    return (
        a[0] + (b[0] - a[0]) * t,
        a[1] + (b[1] - a[1]) * t,
        a[2] + (b[2] - a[2]) * t,
    )


def build_gradient_backdrop(width: int, height: int) -> Image.Image:
    # Render smooth slate-to-charcoal base + warm central glow on compact grid, then bicubic-upscale & micro-dither
    grid_w, grid_h = 270, 380
    img = Image.new("RGBA", (grid_w, grid_h))
    px = img.load()
    cx = grid_w * 0.50
    cy = grid_h * 0.46
    rx = grid_w * 0.48
    ry = grid_h * 0.34
    rng = random.Random(42)

    for y in range(grid_h):
        ty = y / max(1, grid_h - 1)
        if ty < 0.32:
            base = _lerp_rgb(TOP_BG, UPPER_MID_BG, ty / 0.32)
        elif ty < 0.72:
            base = _lerp_rgb(UPPER_MID_BG, LOWER_MID_BG, (ty - 0.32) / 0.40)
        else:
            base = _lerp_rgb(LOWER_MID_BG, BOTTOM_BG, (ty - 0.72) / 0.28)

        for x in range(grid_w):
            dx = (x - cx) / rx
            dy = (y - cy) / ry
            d2 = dx * dx + dy * dy
            glow = math.exp(-d2 * 1.45) * 0.68
            r = base[0] * (1.0 - glow) + WARM_GLOW_COLOR[0] * glow
            g = base[1] * (1.0 - glow) + WARM_GLOW_COLOR[1] * glow
            b = base[2] * (1.0 - glow) + WARM_GLOW_COLOR[2] * glow
            dither = rng.uniform(-0.6, 0.6)
            px[x, y] = (
                max(0, min(255, int(round(r + dither)))),
                max(0, min(255, int(round(g + dither)))),
                max(0, min(255, int(round(b + dither)))),
                255,
            )

    smooth = img.resize((width, height), Image.Resampling.BICUBIC)
    return smooth.filter(ImageFilter.GaussianBlur(radius=4))


def rounded_mask(size: Tuple[int, int], radius: int, scale: int = 4) -> Image.Image:
    w, h = size
    hi = Image.new("L", (w * scale, h * scale), 0)
    draw = ImageDraw.Draw(hi)
    draw.rounded_rectangle(
        (0, 0, w * scale - 1, h * scale - 1),
        radius=radius * scale,
        fill=255,
    )
    return hi.resize((w, h), Image.Resampling.LANCZOS)


def draw_centered_text(
    canvas: Image.Image,
    headline: str,
    subtitle: str,
    title_font: ImageFont.FreeTypeFont,
    sub_font: ImageFont.FreeTypeFont,
) -> int:
    draw = ImageDraw.Draw(canvas)

    t_bbox = draw.textbbox((0, 0), headline, font=title_font)
    t_w = t_bbox[2] - t_bbox[0]
    t_h = t_bbox[3] - t_bbox[1]
    title_y = 64 - t_bbox[1]
    draw.text(((CARD_W - t_w) / 2, title_y), headline, font=title_font, fill=HEADLINE_COLOR)

    lines = subtitle.split("\n")
    cur_y = 64 + t_h + 22
    line_gap = 10
    for line in lines:
        l_bbox = draw.textbbox((0, 0), line, font=sub_font)
        l_w = l_bbox[2] - l_bbox[0]
        l_h = l_bbox[3] - l_bbox[1]
        draw.text(((CARD_W - l_w) / 2, cur_y - l_bbox[1]), line, font=sub_font, fill=SUBTITLE_COLOR)
        cur_y += l_h + line_gap

    return cur_y + 24


def render_card(
    screenshot_path: Path,
    out_path: Path,
    headline: str,
    subtitle: str,
    backdrop_template: Image.Image,
    title_font: ImageFont.FreeTypeFont,
    sub_font: ImageFont.FreeTypeFont,
) -> None:
    card = backdrop_template.copy()
    phone_top_y = draw_centered_text(card, headline, subtitle, title_font, sub_font)

    with Image.open(screenshot_path) as raw:
        shot = raw.convert("RGBA")

    bottom_margin = 34
    bezel = 15
    available_frame_h = CARD_H - phone_top_y - bottom_margin
    max_screen_h = available_frame_h - bezel * 2

    aspect = shot.width / max(1, shot.height)
    screen_h = max_screen_h
    screen_w = int(round(screen_h * aspect))
    max_screen_w = int(CARD_W * 0.62)
    if screen_w > max_screen_w:
        screen_w = max_screen_w
        screen_h = int(round(screen_w / aspect))

    frame_w = screen_w + bezel * 2
    frame_h = screen_h + bezel * 2
    frame_x = (CARD_W - frame_w) // 2
    frame_y = phone_top_y + max(0, (available_frame_h - frame_h) // 2)

    outer_radius = 52
    screen_radius = 40

    # Soft realistic drop shadow beneath the phone body
    shadow_layer = Image.new("RGBA", (CARD_W, CARD_H), (0, 0, 0, 0))
    s_draw = ImageDraw.Draw(shadow_layer)
    s_draw.rounded_rectangle(
        (frame_x - 6, frame_y + 20, frame_x + frame_w + 6, frame_y + frame_h + 28),
        radius=outer_radius + 6,
        fill=(0, 0, 0, 140),
    )
    shadow_layer = shadow_layer.filter(ImageFilter.GaussianBlur(radius=28))
    card = Image.alpha_composite(card, shadow_layer)

    # Outer smartphone chassis + rim highlight
    phone_layer = Image.new("RGBA", (frame_w, frame_h), (0, 0, 0, 0))
    p_draw = ImageDraw.Draw(phone_layer)
    p_draw.rounded_rectangle(
        (0, 0, frame_w - 1, frame_h - 1),
        radius=outer_radius,
        fill=PHONE_BODY_COLOR,
        outline=PHONE_RIM_COLOR,
        width=2,
    )
    p_draw.rounded_rectangle(
        (bezel - 2, bezel - 2, frame_w - bezel + 1, frame_h - bezel + 1),
        radius=screen_radius + 2,
        outline=PHONE_INNER_RIM,
        width=2,
    )

    # Mask genuine screenshot cleanly without cropping or distorting aspect ratio
    resized_shot = shot.resize((screen_w, screen_h), Image.Resampling.LANCZOS)
    mask = rounded_mask((screen_w, screen_h), radius=screen_radius)
    phone_layer.paste(resized_shot, (bezel, bezel), mask)

    card.alpha_composite(phone_layer, (frame_x, frame_y))
    card.convert("RGB").save(out_path, format="PNG", optimize=True)


def main() -> None:
    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    backdrop = build_gradient_backdrop(CARD_W, CARD_H)
    title_font = load_font(bold=True, size=54)
    sub_font = load_font(bold=False, size=29)

    for out_name, src_name, headline, subtitle in CARDS_SPEC:
        src_path = IMAGES_DIR / src_name
        if not src_path.exists():
            raise FileNotFoundError(f"Missing source screenshot: {src_path}")
        out_path = OUTPUT_DIR / out_name
        render_card(
            screenshot_path=src_path,
            out_path=out_path,
            headline=headline,
            subtitle=subtitle,
            backdrop_template=backdrop,
            title_font=title_font,
            sub_font=sub_font,
        )
        print(f"Generated {out_path.relative_to(ROOT_DIR)} from {src_name}")


if __name__ == "__main__":
    main()
