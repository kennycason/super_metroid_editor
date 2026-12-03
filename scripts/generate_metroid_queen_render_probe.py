#!/usr/bin/env python3
"""Generate the temporary 96x48 Queen render-probe art in SNES 4bpp format.

This is deliberately original placeholder art, not an extraction from Metroid II.
It proves the Super Metroid enemy-header, tile-loading, palette, and OAM path while
the legally extracted M2RoS assets are unavailable. The output uses a 16-tile
VRAM row stride because the module draws a 6x4 grid of 16x16 sprites.
"""

from __future__ import annotations

import argparse
from pathlib import Path


WIDTH = 96
SOURCE_HEIGHT = 64
HEIGHT = 48
TILE_COLUMNS = 16


def ellipse(pixels: list[list[int]], cx: int, cy: int, rx: int, ry: int, color: int) -> None:
    for y in range(max(0, cy - ry), min(SOURCE_HEIGHT, cy + ry + 1)):
        for x in range(max(0, cx - rx), min(WIDTH, cx + rx + 1)):
            if (x - cx) * (x - cx) * ry * ry + (y - cy) * (y - cy) * rx * rx <= rx * rx * ry * ry:
                pixels[y][x] = color


def polygon(pixels: list[list[int]], points: list[tuple[int, int]], color: int) -> None:
    min_y = max(0, min(y for _, y in points))
    max_y = min(SOURCE_HEIGHT - 1, max(y for _, y in points))
    for y in range(min_y, max_y + 1):
        intersections: list[float] = []
        for index, (x1, y1) in enumerate(points):
            x2, y2 = points[(index + 1) % len(points)]
            if (y1 <= y < y2) or (y2 <= y < y1):
                intersections.append(x1 + (y - y1) * (x2 - x1) / (y2 - y1))
        intersections.sort()
        for index in range(0, len(intersections) - 1, 2):
            start = max(0, int(intersections[index] + 0.9999))
            end = min(WIDTH - 1, int(intersections[index + 1]))
            for x in range(start, end + 1):
                pixels[y][x] = color


def thick_line(
    pixels: list[list[int]],
    start: tuple[int, int],
    end: tuple[int, int],
    radius: int,
    color: int,
) -> None:
    x1, y1 = start
    x2, y2 = end
    steps = max(abs(x2 - x1), abs(y2 - y1), 1)
    for step in range(steps + 1):
        cx = round(x1 + (x2 - x1) * step / steps)
        cy = round(y1 + (y2 - y1) * step / steps)
        ellipse(pixels, cx, cy, radius, radius, color)


def queen_pixels() -> list[list[int]]:
    pixels = [[0 for _ in range(WIDTH)] for _ in range(SOURCE_HEIGHT)]

    # Feet and tail sit behind the torso.
    polygon(pixels, [(62, 43), (57, 62), (75, 62), (77, 48)], 1)
    polygon(pixels, [(63, 45), (61, 59), (72, 59), (73, 48)], 3)
    polygon(pixels, [(78, 43), (77, 62), (94, 62), (91, 46)], 1)
    polygon(pixels, [(80, 46), (81, 59), (91, 59), (88, 47)], 3)
    polygon(pixels, [(87, 34), (95, 29), (95, 45), (85, 45)], 1)
    polygon(pixels, [(87, 36), (94, 33), (94, 42), (85, 42)], 3)

    # Back spines.
    for points in (
        [(54, 15), (60, 2), (65, 17)],
        [(65, 12), (73, 0), (76, 15)],
        [(77, 13), (86, 4), (87, 19)],
    ):
        polygon(pixels, points, 1)
        inset = [(x, y + 3) for x, y in points]
        polygon(pixels, inset, 4)

    # Torso with belly and shell highlights.
    ellipse(pixels, 70, 33, 27, 24, 1)
    ellipse(pixels, 70, 33, 24, 21, 3)
    ellipse(pixels, 73, 31, 18, 16, 4)
    ellipse(pixels, 78, 27, 9, 8, 5)
    ellipse(pixels, 64, 43, 12, 8, 2)
    thick_line(pixels, (69, 14), (88, 34), 1, 2)
    thick_line(pixels, (58, 22), (86, 47), 1, 2)

    # Neck, head, snout, and lower jaw. The Queen faces left as in M2RoS.
    thick_line(pixels, (55, 31), (39, 22), 8, 1)
    thick_line(pixels, (54, 30), (38, 22), 5, 3)
    ellipse(pixels, 26, 20, 19, 13, 1)
    polygon(pixels, [(5, 17), (17, 9), (36, 10), (45, 20), (33, 30), (11, 29), (1, 24)], 1)
    polygon(pixels, [(7, 18), (19, 11), (34, 12), (41, 20), (31, 27), (12, 27), (4, 23)], 4)
    polygon(pixels, [(3, 23), (14, 22), (26, 25), (37, 23), (31, 32), (12, 32)], 1)
    polygon(pixels, [(7, 24), (17, 24), (26, 27), (33, 25), (29, 29), (13, 29)], 6)
    polygon(pixels, [(7, 23), (18, 22), (27, 24), (32, 23), (26, 26), (13, 26)], 0)

    # Brow, eye, nostril, teeth, and face shadow.
    polygon(pixels, [(18, 12), (34, 13), (30, 18), (18, 17)], 2)
    ellipse(pixels, 25, 16, 4, 3, 1)
    ellipse(pixels, 24, 15, 2, 1, 8)
    pixels[15][23] = 9
    ellipse(pixels, 8, 20, 1, 1, 1)
    polygon(pixels, [(13, 26), (16, 26), (14, 30)], 9)
    polygon(pixels, [(21, 27), (24, 27), (22, 31)], 9)
    thick_line(pixels, (36, 18), (45, 25), 2, 5)

    # A few blocky specular marks keep the low-resolution probe readable.
    for x, y in ((50, 24), (57, 17), (69, 13), (82, 19), (89, 29)):
        pixels[y][x] = 5
        if x + 1 < WIDTH:
            pixels[y][x + 1] = 5
    # The probe must coexist with Landing Site's $1200-byte ship transfer in
    # the native $2000-byte enemy staging buffer. Vertically resample the
    # original sketch to three 16px sprite rows ($0C00 bytes at stride 16).
    return [pixels[y * SOURCE_HEIGHT // HEIGHT] for y in range(HEIGHT)]


def encode_snes_4bpp(pixels: list[list[int]]) -> bytes:
    output = bytearray()
    tile_rows = len(pixels) // 8
    for tile_y in range(tile_rows):
        for tile_x in range(TILE_COLUMNS):
            low_planes = bytearray()
            high_planes = bytearray()
            for row in range(8):
                plane = [0, 0, 0, 0]
                for column in range(8):
                    x = tile_x * 8 + column
                    y = tile_y * 8 + row
                    color = pixels[y][x] if x < WIDTH else 0
                    bit = 7 - column
                    for index in range(4):
                        plane[index] |= ((color >> index) & 1) << bit
                low_planes.extend((plane[0], plane[1]))
                high_planes.extend((plane[2], plane[3]))
            output.extend(low_planes)
            output.extend(high_planes)
    return bytes(output)


def write_ppm(path: Path, pixels: list[list[int]]) -> None:
    palette = [
        (0, 0, 0), (31, 16, 24), (70, 30, 60), (118, 48, 104),
        (165, 76, 144), (223, 141, 204), (122, 20, 42), (230, 70, 92),
        (255, 211, 70), (255, 255, 255),
    ] + [(0, 0, 0)] * 6
    with path.open("wb") as stream:
        stream.write(f"P6\n{WIDTH} {len(pixels)}\n255\n".encode("ascii"))
        for row in pixels:
            for color in row:
                stream.write(bytes(palette[color]))


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", type=Path)
    parser.add_argument("--asm", action="store_true", help="print Asar db rows to stdout")
    parser.add_argument("--rewrite-asm", type=Path, action="append", default=[],
                        help="replace the marked inline tile block in an ASM module")
    parser.add_argument("--preview", type=Path)
    args = parser.parse_args()
    pixels = queen_pixels()
    encoded = encode_snes_4bpp(pixels)
    if len(encoded) != 0x0C00:
        raise RuntimeError(f"expected 0x0C00 bytes, generated {len(encoded):#x}")
    if args.out is None and not args.asm and not args.rewrite_asm:
        parser.error("at least one of --out or --asm is required")
    if args.out:
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_bytes(encoded)
    rows = "\n".join(
        "    db " + ",".join(f"${byte:02X}" for byte in encoded[start:start + 16])
        for start in range(0, len(encoded), 16)
    )
    if args.asm:
        print(rows)
    for path in args.rewrite_asm:
        text = path.read_text()
        marker = "; SMEDIT_QUEEN_PROBE_TILES\n"
        start = text.index(marker) + len(marker)
        end = text.index("MetroidQueen_Tiles_End:", start)
        path.write_text(text[:start] + rows + "\n" + text[end:])
    if args.preview:
        args.preview.parent.mkdir(parents=True, exist_ok=True)
        write_ppm(args.preview, pixels)


if __name__ == "__main__":
    main()
