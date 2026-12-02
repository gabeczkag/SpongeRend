#!/usr/bin/env python3
"""Modrinth art from the user's own screenshot.

Source: ~/Obrazy/Zrzuty ekranu/Zrzut ekranu z 2026-12-02 15-58-54.png
The screenshot is darkened with a gamma curve (background -> near-black) and
composited as-is: no cutout, no replacement skin, no fake textures.
"""
from PIL import Image, ImageDraw, ImageFilter, ImageFont
import os

SRC = os.path.expanduser("~/Obrazy/Zrzuty ekranu/Zrzut ekranu z 2026-12-02 15-58-54.png")
OUT = "web/modrinth"
BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
MONO = "/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf"

INK = (5, 8, 14)
CYAN = (94, 234, 212)
ORANGE = (255, 179, 92)
WHITE = (235, 245, 255)
MUTED = (125, 147, 170)


def font(path, size):
    return ImageFont.truetype(path, size)


def darken(im: Image.Image, gamma=2.0) -> Image.Image:
    lut = [int(255 * ((i / 255) ** gamma)) for i in range(256)]
    return im.convert("RGB").point(lut * 3)


def gradient_text(size, text, fnt, left, right, top):
    mask = Image.new("L", size, 0)
    ImageDraw.Draw(mask).text(top, text, font=fnt, fill=255)
    grad = Image.new("RGBA", size, (0, 0, 0, 0))
    px = grad.load()
    w, h = size
    for x in range(w):
        t = x / max(1, w - 1)
        r = int(left[0] + (right[0] - left[0]) * t)
        g = int(left[1] + (right[1] - left[1]) * t)
        b = int(left[2] + (right[2] - left[2]) * t)
        for y in range(h):
            px[x, y] = (r, g, b, mask.getpixel((x, y)))
    return grad


def base(w, h, grid=True):
    img = Image.new("RGB", (w, h), INK)
    d = ImageDraw.Draw(img)
    for y in range(h):
        t = y / max(1, h - 1)
        d.line([(0, y), (w, y)], fill=(int(5 + 7 * t), int(8 + 16 * t), int(14 + 28 * t)))
    if grid:
        g = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        gd = ImageDraw.Draw(g)
        for x in range(0, w, 48):
            gd.line([(x, 0), (x, h)], fill=(94, 234, 212, 11))
        for y in range(0, h, 48):
            gd.line([(0, y), (w, y)], fill=(94, 234, 212, 11))
        img = Image.alpha_composite(img.convert("RGBA"), g).convert("RGB")
    return img


def glow(img, box, color, blur=45):
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(layer).ellipse(box, fill=color)
    layer = layer.filter(ImageFilter.GaussianBlur(blur))
    return Image.alpha_composite(img.convert("RGBA"), layer).convert("RGB")


def shadow(img, box, blur=24, alpha=110):
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(layer).ellipse(box, fill=(0, 0, 0, alpha))
    layer = layer.filter(ImageFilter.GaussianBlur(blur))
    return Image.alpha_composite(img.convert("RGBA"), layer).convert("RGB")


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
    img = base(W, H)
    shot = screenshot_scaled(H)
    shot = right_fade(shot, 500, 690)
    img = img.convert("RGBA")
    img.alpha_composite(shot, (0, 0))
    img = img.convert("RGB")

    # ambient light: warm around the sponge, cyan behind the character
    img = glow(img, (205, 60, 455, 300), (255, 179, 92, 55), 55)
    img = glow(img, (30, 70, 300, 340), (94, 234, 212, 40), 60)
    img = shadow(img, (35, 330, 265, 372), 18, 120)

    d = ImageDraw.Draw(img)
    # subtle vertical rule between art and copy
    d.line([(556, 54), (556, 306)], fill=(94, 234, 212, 45), width=1)

    x = 580
    d.text((x, 62), "MINECRAFT 26.2  ·  FABRIC  ·  RUST CORE",
           font=font(MONO, 14), fill=CYAN)
    title = gradient_text((W, H), "SPONGEREND", font(BOLD, 70), CYAN, ORANGE, (x, 84))
    img = Image.alpha_composite(img.convert("RGBA"), title).convert("RGB")
    d = ImageDraw.Draw(img)
    d.text((x + 2, 188), "adaptive fps  ·  zero-cap mode  ·  premade shades",
           font=font(BOLD, 20), fill=(214, 228, 242))
    d.rounded_rectangle((x, 232, x + 300, 274), radius=21, fill=ORANGE)
    d.text((x + 18, 243), "1.2.0  RENDERING IMPROVEMENTS", font=font(MONO, 13), fill=(20, 14, 6))
    d.text((x + 2, 300), "no fake fps. measured, documented, honest.",
           font=font(MONO, 14), fill=MUTED)

    img.save(f"{OUT}/banner.png", optimize=True)
    print("banner.png (screenshot)")


def icon():
    S = 512
    img = base(S, S)
    shot = screenshot_scaled(376)  # 330x376 after scaling? keeps source ratio
    # crop the character + sponge, keep a little right-side air
    src_dark = darken(Image.open(SRC).convert("RGB"), 2.0)
    crop = src_dark.crop((0, 20, 330, 272))
    scale = 492 / crop.width
    crop = crop.resize((492, round(crop.height * scale)), Image.NEAREST)
    if crop.height > 398:
        crop = crop.crop((0, 0, 492, 398))
    crop = crop.convert("RGBA")
    img = glow(img, (230, 80, 500, 330), (255, 179, 92, 65), 55)
    img = glow(img, (0, 100, 250, 400), (94, 234, 212, 40), 60)
    img = img.convert("RGBA")
    img.alpha_composite(crop, (10, 54))
    img = img.convert("RGB")
    img = shadow(img, (30, 440, 490, 492), 18, 130)

    d = ImageDraw.Draw(img)
    # thin frame + bottom label
    d.rounded_rectangle((8, 8, S - 8, S - 8), radius=26, outline=(94, 234, 212, 60), width=2)
    d.text((S // 2, 478), "SPONGEREND", font=font(BOLD, 30), fill=WHITE, anchor="mm")
    d.text((S // 2, 502), "1.2.0", font=font(MONO, 14), fill=ORANGE, anchor="mm")

    img.save(f"{OUT}/icon.png", optimize=True)
    print("icon.png (screenshot)")


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    banner()
    icon()
