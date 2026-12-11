"""生成资料库启动图标（纯标准库）。"""
import math
import os
import struct
import zlib

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "app", "src", "main", "res")
DENSITIES = [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]
BLUE = (62, 123, 250)
DARK = (47, 98, 214)
WHITE = (255, 255, 255)


def in_round_rect(x, y, x0, y0, x1, y1, r):
    if x < x0 or x > x1 or y < y0 or y > y1:
        return False
    cx = min(max(x, x0 + r), x1 - r)
    cy = min(max(y, y0 + r), y1 - r)
    return (x - cx) ** 2 + (y - cy) ** 2 <= r * r


def make_icon(size, round_icon):
    px = bytearray()
    for py in range(size):
        for pxi in range(size):
            x, y = pxi / size, py / size
            if round_icon and (x - 0.5) ** 2 + (y - 0.5) ** 2 > 0.25:
                px.extend((0, 0, 0, 0))
                continue
            color = None
            if in_round_rect(x, y, 0.10, 0.20, 0.47, 0.34, 0.035):
                color = DARK
            if in_round_rect(x, y, 0.10, 0.29, 0.90, 0.82, 0.06):
                color = BLUE
            if 0.17 < x < 0.83 and 0.38 < y < 0.43:
                color = WHITE
            if color is None:
                px.extend((0, 0, 0, 0))
            else:
                px.extend((*color, 255))
    return bytes(px)


def write_png(path, size, pixels):
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    raw = b"".join(b"\x00" + pixels[y * size * 4:(y + 1) * size * 4] for y in range(size))
    png = b"\x89PNG\r\n\x1a\n"
    png += chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(raw, 9))
    png += chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(png)


for density, size in DENSITIES:
    folder = os.path.join(ROOT, "mipmap-" + density)
    os.makedirs(folder, exist_ok=True)
    write_png(os.path.join(folder, "ic_launcher.png"), size, make_icon(size, False))
    write_png(os.path.join(folder, "ic_launcher_round.png"), size, make_icon(size, True))

print("icons generated")
