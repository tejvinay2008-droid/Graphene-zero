"""
Generates 17 1080x1520 App Store-style promotional showcase cards for Graphene Zero
from genuine screenshots in ./images/ into ./docs/screenshots/cards/.
"""

from __future__ import annotations

import os
from pathlib import Path
from typing import Tuple

from PIL import Image, ImageDraw, ImageFilter, ImageFont


ROOT_DIR = Path(__file__).resolve().parent.parent
IMAGES_DIR = ROOT_DIR / "images"
OUTPUT_DIR = ROOT_DIR / "docs" / "screenshots" / "cards"

CARD_W = 1080
CARD_H = 1520

TOP_BG = (203, 224, 239)     # #CBE0EF
BOTTOM_BG = (238, 245, 250)  # #EEF5FA
HEADLINE_COLOR = (20, 23, 26, 255)   # #14171A
SUBTITLE_COLOR = (71, 84, 103, 255)  # #475467

PHONE_BODY_COLOR = (22, 24, 29, 255)      # #16181D
PHONE_RIM_COLOR = (62, 68, 80, 220)
PHONE_INNER_RIM = (10, 11, 14, 255)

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


def build_gradient_backdrop(width: int, height: int) -> Image.Image:
    strip = Image.new("RGBA", (1, height))
    px = strip.load()
    for y in range(height):
        t = y / max(1, height - 1)
        r = int(round(TOP_BG[0] + (BOTTOM_BG[0] - TOP_BG[0]) * t))
        g = int(round(TOP_BG[1] + (BOTTOM_BG[1] - TOP_BG[1]) * t))
        b = int(round(TOP_BG[2] + (BOTTOM_BG[2] - TOP_BG[2]) * t))
        px[0, y] = (r, g, b, 255)
    return strip.resize((width, height), Image.Resampling.BILINEAR)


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
        (frame_x - 4, frame_y + 18, frame_x + frame_w + 4, frame_y + frame_h + 26),
        radius=outer_radius + 4,
        fill=(18, 28, 42, 72),
    )
    shadow_layer = shadow_layer.filter(ImageFilter.GaussianBlur(radius=24))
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
