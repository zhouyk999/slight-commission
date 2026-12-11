"""生成轻待办启动图标（纯标准库，无第三方依赖）。"""
import os
import struct
import zlib

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "app", "src", "main", "res")
DENSITIES = [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]
BLUE = (91, 110, 245)


def dist_to_segment(px, py, ax, ay, bx, by):
    dx, dy = bx - ax, by - ay
    if dx == 0 and dy == 0:
        return ((px - ax) ** 2 + (py - ay) ** 2) ** 0.5
    t = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)))
    return ((px - (ax + t * dx)) ** 2 + (py - (ay + t * dy)) ** 2) ** 0.5


def make_icon(size, round_icon):
    px = bytearray()
    thick = size * 0.085
    a = (0.24 * size, 0.52 * size)
    b = (0.43 * size, 0.71 * size)
    c = (0.78 * size, 0.30 * size)
    for y in range(size):
        for x in range(size):
            if round_icon and ((x - size / 2) ** 2 + (y - size / 2) ** 2) > (size / 2) ** 2:
                px.extend((0, 0, 0, 0))
                continue
            d = min(dist_to_segment(x, y, *a, *b), dist_to_segment(x, y, *b, *c))
            if d <= thick:
                px.extend((255, 255, 255, 255))
            else:
                px.extend((*BLUE, 255))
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
