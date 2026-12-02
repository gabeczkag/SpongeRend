#!/usr/bin/env python3
"""Generates SpongeRend Modrinth assets: banner + custom PNG emoji icons.

Run: python3 web/modrinth/generate.py
Output: web/modrinth/*.png (committed, referenced from docs/MODRINTH_DESCRIPTION.md)
"""
from PIL import Image, ImageDraw, ImageFilter, ImageFont
import math

OUT = "web/modrinth"
BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
MONO = "/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf"

INK = (6, 10, 18)
PANEL = (13, 20, 33)
CYAN = (94, 234, 212)
ORANGE = (255, 179, 92)
MAGENTA = (244, 114, 182)
GREEN = (134, 239, 172)
YELLOW = (253, 224, 71)
WHITE = (235, 245, 255)
MUTED = (120, 144, 170)


def font(path, size):
    return ImageFont.truetype(path, size)


def rounded(draw, box, radius, fill, outline=None, width=2):
    draw.rounded_rectangle(box, radius=radius, fill=fill, outline=outline, width=width)


def glow_layer(size, painter, blur=8):
    layer = Image.new("RGBA", size, (0, 0, 0, 0))
    painter(ImageDraw.Draw(layer))
    return layer.filter(ImageFilter.GaussianBlur(blur))


def gradient_text(size, text, fnt, left, right, top=(0, 0)):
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


def banner():
    W, H = 1200, 360
    img = Image.new("RGB", (W, H), INK)
    d = ImageDraw.Draw(img)
    # vertical gradient
    for y in range(H):
        t = y / H
        c = (int(5 + 8 * t), int(9 + 20 * t), int(16 + 32 * t))
        d.line([(0, y), (W, y)], fill=c)
    # grid
    grid = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    gd = ImageDraw.Draw(grid)
    for x in range(0, W, 48):
        gd.line([(x, 0), (x, H)], fill=(94, 234, 212, 10))
    for y in range(0, H, 48):
        gd.line([(0, y), (W, y)], fill=(94, 234, 212, 10))
    img = Image.alpha_composite(img.convert("RGBA"), grid)
    d = ImageDraw.Draw(img)

    # ambient glows
    img = Image.alpha_composite(img, glow_layer((W, H), lambda gl: gl.ellipse(
        (620, -180, 1080, 280), fill=(255, 179, 92, 70)), 70))
    img = Image.alpha_composite(img, glow_layer((W, H), lambda gl: gl.ellipse(
        (-160, 120, 420, 560), fill=(94, 234, 212, 55)), 80))
    d = ImageDraw.Draw(img)

    # sponge cube (isometric), right side
    cx, cy, s = 930, 190, 92
    top = [(cx, cy - s), (cx + s, cy - s // 2), (cx, cy), (cx - s, cy - s // 2)]
    left = [(cx - s, cy - s // 2), (cx, cy), (cx, cy + s), (cx - s, cy + s // 2)]
    right = [(cx + s, cy - s // 2), (cx, cy), (cx, cy + s), (cx + s, cy + s // 2)]
    d.polygon(left, fill=(196, 138, 44))
    d.polygon(right, fill=(226, 168, 58))
    d.polygon(top, fill=(247, 200, 92))
    d.line(top + [top[0]], fill=(255, 240, 190), width=2)
    # holes
    holes = [(-40, -36, 14), (18, -48, 10), (34, 8, 13), (-22, 18, 9), (-2, 52, 11), (-56, 14, 8)]
    for hx, hy, r in holes:
        d.ellipse((cx + hx - r, cy + hy - r, cx + hx + r, cy + hy + r), fill=(150, 100, 30))
        d.ellipse((cx + hx - r + 2, cy + hy - r + 2, cx + hx + r - 2, cy + hy + r - 2),
                  fill=(120, 78, 22))
    # glow under cube
    img = Image.alpha_composite(img, glow_layer((W, H), lambda gl: gl.ellipse(
        (cx - 120, cy + 80, cx + 120, cy + 150), fill=(255, 179, 92, 90)), 30))
    d = ImageDraw.Draw(img)

    # left copy
    d.text((64, 18), "MINECRAFT 26.2  //  FABRIC  //  RUST CORE", font=font(MONO, 15), fill=CYAN)
    title = gradient_text((W, 150), "SPONGEREND", font(BOLD, 96), CYAN, ORANGE, (60, 38))
    img.paste(title, (0, 0), title)
    d = ImageDraw.Draw(img)
    d.text((66, 190), "adaptive fps  ·  zero-cap mode  ·  premade shades",
           font=font(BOLD, 25), fill=(214, 228, 242))
    # version pill
    rounded(d, (66, 240, 396, 288), 24, (255, 179, 92, 255))
    d.text((86, 251), "1.2.0  RENDERING IMPROVEMENTS", font=font(MONO, 15), fill=(20, 14, 6))
    d.text((66, 312), "no fake fps. measured, documented, honest.", font=font(MONO, 16), fill=MUTED)

    img.convert("RGB").save(f"{OUT}/banner.png", optimize=True)
    print("banner.png")


def icon(name, color, painter, bg=PANEL):
    S = 64
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    glow = glow_layer((S, S), lambda gl: gl.rounded_rectangle(
        (5, 5, S - 5, S - 5), radius=14, outline=color + (255,), width=5), 6)
    img = Image.alpha_composite(img, glow)
    d = ImageDraw.Draw(img)
    rounded(d, (4, 4, S - 4, S - 4), 14, bg + (255,), color + (255,), 2)
    painter(d, S, color)
    img.save(f"{OUT}/{name}.png", optimize=True)
    print(name + ".png")


def i_rust(d, S, c):
    cx = cy = S // 2
    for k in range(8):
        a = math.radians(k * 45)
        x1 = cx + math.cos(a) * 15
        y1 = cy + math.sin(a) * 15
        x2 = cx + math.cos(a) * 21
        y2 = cy + math.sin(a) * 21
        d.line([(x1, y1), (x2, y2)], fill=c, width=5)
    d.ellipse((cx - 14, cy - 14, cx + 14, cy + 14), outline=c, width=4)
    d.ellipse((cx - 5, cy - 5, cx + 5, cy + 5), fill=c)


def i_fps(d, S, c):
    d.arc((14, 16, 50, 52), 180, 360, fill=c, width=5)
    d.line([(32, 33), (44, 22)], fill=c, width=5)
    d.ellipse((29, 30, 35, 36), fill=c)
    d.line([(18, 46), (46, 46)], fill=c, width=3)


def i_full(d, S, c):
    # upward double chevron + flame dot
    d.line([(18, 36), (32, 20), (46, 36)], fill=c, width=5, joint="curve")
    d.line([(18, 48), (32, 32), (46, 48)], fill=c, width=5, joint="curve")
    d.ellipse((29, 8, 35, 14), fill=c)


def i_ram(d, S, c):
    d.rounded_rectangle((12, 22, 52, 42), radius=3, outline=c, width=3)
    for x in range(17, 50, 7):
        d.line([(x, 27), (x, 37)], fill=c, width=2)
    for x in range(15, 52, 6):
        d.line([(x, 42), (x, 48)], fill=c, width=2)


def i_cpu(d, S, c):
    d.rounded_rectangle((18, 18, 46, 46), radius=3, outline=c, width=3)
    d.rectangle((27, 27, 37, 37), outline=c, width=2)
    for p in (24, 32, 40):
        d.line([(p, 12), (p, 18)], fill=c, width=3)
        d.line([(p, 46), (p, 52)], fill=c, width=3)
        d.line([(12, p), (18, p)], fill=c, width=3)
        d.line([(46, p), (52, p)], fill=c, width=3)


def i_shades(d, S, c):
    d.rounded_rectangle((10, 24, 29, 38), radius=4, outline=c, width=3)
    d.rounded_rectangle((35, 24, 54, 38), radius=4, outline=c, width=3)
    d.line([(29, 28), (35, 28)], fill=c, width=3)
    d.line([(10, 26), (6, 22)], fill=c, width=3)
    d.line([(54, 26), (58, 22)], fill=c, width=3)
    d.line([(15, 29), (20, 34)], fill=c, width=2)


def i_keys(d, S, c):
    d.rounded_rectangle((10, 20, 54, 44), radius=4, outline=c, width=3)
    for row, y in enumerate((26, 34)):
        for col, x in enumerate((16, 25, 34, 43)):
            if row == 1 and col == 3:
                d.line([(x, y + 3), (x + 7, y + 3)], fill=c, width=3)
            else:
                d.rectangle((x, y, x + 5, y + 5), outline=c, width=2)


def i_check(d, S, c):
    d.line([(14, 33), (26, 45), (50, 19)], fill=c, width=6, joint="curve")


def i_install(d, S, c):
    d.line([(32, 12), (32, 38)], fill=c, width=4)
    d.line([(22, 28), (32, 40), (42, 28)], fill=c, width=4, joint="curve")
    d.line([(14, 46), (50, 46)], fill=c, width=4)
    d.line([(14, 46), (14, 52)], fill=c, width=4)
    d.line([(50, 46), (50, 52)], fill=c, width=4)


def i_link(d, S, c):
    d.arc((10, 22, 34, 42), 40, 220, fill=c, width=4)
    d.arc((30, 22, 54, 42), 220, 40, fill=c, width=4)
    d.line([(23, 32), (41, 32)], fill=c, width=3)


def i_bench(d, S, c):
    d.line([(12, 50), (52, 50)], fill=c, width=3)
    for x, h in ((18, 14), (28, 24), (38, 34), (48, 20)):
        d.rectangle((x - 4, 50 - h, x + 2, 48), fill=c)


def i_sponge(d, S, c):
    d.rounded_rectangle((14, 16, 50, 48), radius=5, outline=c, width=3)
    for hx, hy, r in ((24, 26, 4), (38, 22, 3), (40, 36, 5), (26, 40, 3)):
        d.ellipse((hx - r, hy - r, hx + r, hy + r), outline=c, width=2)


def project_icon():
    S = 256
    img = Image.new("RGBA", (S, S), (7, 11, 19, 255))
    d = ImageDraw.Draw(img)
    for y in range(S):
        t = y / S
        d.line([(0, y), (S, y)], fill=(int(7 + 6 * t), int(11 + 16 * t), int(19 + 28 * t), 255))
    glow = glow_layer((S, S), lambda gl: gl.ellipse((40, 40, 216, 216), fill=(255, 179, 92, 110)), 40)
    img = Image.alpha_composite(img, glow)
    d = ImageDraw.Draw(img)
    cx, cy, s0 = 128, 120, 74
    top = [(cx, cy - s0), (cx + s0, cy - s0 // 2), (cx, cy), (cx - s0, cy - s0 // 2)]
    left = [(cx - s0, cy - s0 // 2), (cx, cy), (cx, cy + s0), (cx - s0, cy + s0 // 2)]
    right = [(cx + s0, cy - s0 // 2), (cx, cy), (cx, cy + s0), (cx + s0, cy + s0 // 2)]
    d.polygon(left, fill=(196, 138, 44))
    d.polygon(right, fill=(226, 168, 58))
    d.polygon(top, fill=(247, 200, 92))
    d.line(top + [top[0]], fill=(255, 240, 190), width=3)
    for hx, hy, r in ((-32, -28, 11), (14, -36, 8), (28, 8, 10), (-16, 18, 7), (-2, 44, 9)):
        d.ellipse((cx + hx - r, cy + hy - r, cx + hx + r, cy + hy + r), fill=(120, 78, 22))
    d.text((128, 226), "SPONGEREND", font=font(BOLD, 20), fill=(235, 245, 255), anchor="mm")
    img.convert("RGB").save(f"{OUT}/icon.png", optimize=True)
    print("icon.png")


if __name__ == "__main__":
    import os
    os.makedirs(OUT, exist_ok=True)
    # banner.png / icon.png are generated from the user's screenshot by
    # build_coolmode.py; this script only makes the small inline PNG icons.
    icon("e_rust", ORANGE, i_rust)
    icon("e_fps", CYAN, i_fps)
    icon("e_full", ORANGE, i_full)
    icon("e_ram", GREEN, i_ram)
    icon("e_cpu", MAGENTA, i_cpu)
    icon("e_shades", YELLOW, i_shades)
    icon("e_sponge", YELLOW, i_sponge)
    icon("e_keys", CYAN, i_keys)
    icon("e_check", GREEN, i_check)
    icon("e_install", ORANGE, i_install)
    icon("e_link", MAGENTA, i_link)
    icon("e_bench", CYAN, i_bench)
    # 32 px inline variants (markdown images render at natural size)
    for n in ("e_rust", "e_fps", "e_full", "e_ram", "e_cpu", "e_shades", "e_sponge",
              "e_keys", "e_check", "e_install", "e_link", "e_bench"):
        im = Image.open(f"{OUT}/{n}.png").resize((32, 32), Image.LANCZOS)
        im.save(f"{OUT}/{n}_small.png", optimize=True)
