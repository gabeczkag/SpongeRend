#!/usr/bin/env python3
"""Modrinth art from the user's own screenshot.

Source: ~/Obrazy/Zrzuty ekranu/Zrzut ekranu z 2026-12-02 15-58-54.png
No cutout, no replacement skin, no gradient text, no neon effects.
Banner copy: "Build for being fast" in Manrope, plain cream on flat dark.
"""
from PIL import Image, ImageDraw, ImageFont
import os

SRC_REL = "web/modrinth/source-coolmode.png"
SRC = SRC_REL if os.path.exists(SRC_REL) else os.path.expanduser(
    "~/Obrazy/Zrzuty ekranu/Zrzut ekranu z 2026-12-02 15-58-54.png")
OUT = "web/modrinth"
FONT = "web/modrinth/fonts/Manrope.ttf"

INK = (9, 13, 20)
CREAM = (242, 237, 227)
MUTED = (154, 167, 181)
RULE = (38, 48, 62)


def mfont(size, weight="Bold"):
    f = ImageFont.truetype(FONT, size)
    try:
        f.set_variation_by_name(weight)
    except Exception:
        pass
    return f


def darken(im: Image.Image, gamma=2.0) -> Image.Image:
    lut = [int(255 * ((i / 255) ** gamma)) for i in range(256)]
    return im.convert("RGB").point(lut * 3)


def screenshot_scaled(target_h):
    src = darken(Image.open(SRC).convert("RGB"), 2.0)
    scale = target_h / src.height
    return src.resize((round(src.width * scale), target_h), Image.NEAREST)


def right_fade(im: Image.Image, fade_start: int, fade_end: int) -> Image.Image:
    mask = Image.new("L", im.size, 255)
    md = ImageDraw.Draw(mask)
    for x in range(fade_start, fade_end):
        a = int(255 * (1 - (x - fade_start) / max(1, fade_end - fade_start)))
        md.line([(x, 0), (x, im.height)], fill=a)
    md.rectangle((fade_end, 0, im.width, im.height), fill=0)
    out = im.convert("RGBA")
    out.putalpha(mask)
    return out


def banner():
    W, H = 1200, 360
    img = Image.new("RGB", (W, H), INK)
    shot = screenshot_scaled(H)
    shot = right_fade(shot, 470, 650)
    img = img.convert("RGBA")
    img.alpha_composite(shot, (0, 0))
    img = img.convert("RGB")
    d = ImageDraw.Draw(img)

    # thin neutral rule between screenshot and copy
    d.line([(590, 70), (590, 290)], fill=RULE, width=1)

    x = 622
    head = mfont(80, "Bold")
    d.text((x - 2, 96), "Build for", font=head, fill=CREAM)
    d.text((x - 2, 176), "being fast", font=head, fill=CREAM)

    img.save(f"{OUT}/banner.png", optimize=True)
    print("banner.png (screenshot, plain copy)")


def icon():
    S = 512
    img = Image.new("RGB", (S, S), INK)
    sponge = Image.open("web/modrinth/sponge_je1.png").convert("RGBA")
    sponge = sponge.crop(sponge.getbbox())
    scale = 430 / max(sponge.size)
    sponge = sponge.resize((round(sponge.width * scale), round(sponge.height * scale)),
                           Image.LANCZOS)
    img = img.convert("RGBA")
    img.alpha_composite(sponge, ((S - sponge.width) // 2, (S - sponge.height) // 2))
    img.convert("RGB").save(f"{OUT}/icon.png", optimize=True)
    print("icon.png (sponge top render)")


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    banner()
    icon()
