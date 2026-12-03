#!/usr/bin/env python3
"""Converts an XWD screenshot (Xvfb) to PNG and prints basic pixel stats."""
import struct
import sys

from PIL import Image


def convert(src: str, dst: str) -> None:
    data = open(src, "rb").read()
    h = struct.unpack(">25I", data[:100])
    (header_size, _ver, _fmt, _depth, width, height, _xo, byte_order, _bu,
     _bbo, _pad, bpp, bytes_per_line, _vclass, _rmask, _gmask, _bmask,
     _brgb, _cmap, ncolors, _ww, _wh, _wx, _wy, _bw) = h
    offset = header_size + ncolors * 12
    raw = data[offset:offset + bytes_per_line * height]
    if bpp == 32:
        mode, rawmode = "RGB", ("BGRX" if byte_order == 0 else "XRGB")
    elif bpp == 24:
        mode, rawmode = "RGB", ("BGR" if byte_order == 0 else "RGB")
    else:
        raise ValueError(f"unsupported bits_per_pixel={bpp}")
    image = Image.frombytes(mode, (width, height), raw, "raw", rawmode, bytes_per_line)
    image.save(dst)
    small = image.resize((64, 36)).convert("L")
    values = list(small.getdata())
    print(f"{dst}: {width}x{height} mean={sum(values) / len(values):.1f} "
          f"min={min(values)} max={max(values)}")


if __name__ == "__main__":
    convert(sys.argv[1], sys.argv[2])
