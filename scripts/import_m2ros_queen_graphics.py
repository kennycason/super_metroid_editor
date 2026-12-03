#!/usr/bin/env python3
"""Convert extracted M2RoS Queen graphics from Game Boy 2bpp to SNES 4bpp.

M2RoS intentionally does not commit Nintendo's graphics. This tool accepts
either a checkout after its ``extract.py`` has been run, or a user-supplied
Metroid II ROM and extracts only the two Queen graphics ranges documented by
M2RoS. It writes lossless tile sheets and previews for the later composition
step; it never copies a ROM into this repository.

The original encounter combines a background-tile body/head with sprite-tile
neck/projectiles. Consequently these full sheets are analysis inputs, not a
drop-in replacement for the current compact $0C00-byte Super Metroid asset.
"""

from __future__ import annotations

import argparse
import hashlib
import json
from dataclasses import dataclass
from pathlib import Path


TILE_BYTES_GB = 16
TILE_BYTES_SNES = 32
TILE_COLUMNS = 16


@dataclass(frozen=True)
class QueenAsset:
    name: str
    relative_path: Path
    rom_offset: int
    size: int


ASSETS = (
    QueenAsset("queen_bg", Path("SRC/tilesets/queenBG.chr"), 0x1D000, 0x800),
    QueenAsset("queen_spr", Path("SRC/gfx/enemies/queenSPR.chr"), 0x239BC, 0x500),
)


def load_asset(asset: QueenAsset, m2ros_root: Path, rom: Path | None) -> tuple[bytes, str]:
    extracted = m2ros_root / asset.relative_path
    if extracted.is_file():
        data = extracted.read_bytes()
        source = str(extracted)
    elif rom is not None:
        with rom.open("rb") as stream:
            stream.seek(asset.rom_offset)
            data = stream.read(asset.size)
        source = f"{rom} @ {asset.rom_offset:#x}"
    else:
        raise FileNotFoundError(
            f"missing {extracted}; run M2RoS/extract.py with Metroid2.gb or pass --rom"
        )
    if len(data) != asset.size:
        raise ValueError(f"{source}: expected {asset.size:#x} bytes, found {len(data):#x}")
    return data, source


def decode_gb_2bpp(data: bytes) -> list[list[list[int]]]:
    if len(data) % TILE_BYTES_GB:
        raise ValueError("Game Boy 2bpp data must contain whole 16-byte tiles")
    tiles: list[list[list[int]]] = []
    for start in range(0, len(data), TILE_BYTES_GB):
        tile = [[0] * 8 for _ in range(8)]
        for y in range(8):
            low = data[start + y * 2]
            high = data[start + y * 2 + 1]
            for x in range(8):
                bit = 7 - x
                tile[y][x] = ((low >> bit) & 1) | (((high >> bit) & 1) << 1)
        tiles.append(tile)
    return tiles


def encode_snes_4bpp(tiles: list[list[list[int]]]) -> bytes:
    output = bytearray()
    for tile in tiles:
        low_planes = bytearray()
        high_planes = bytearray()
        for row in tile:
            planes = [0, 0, 0, 0]
            for x, color in enumerate(row):
                bit = 7 - x
                for plane in range(4):
                    planes[plane] |= ((color >> plane) & 1) << bit
            low_planes.extend((planes[0], planes[1]))
            high_planes.extend((planes[2], planes[3]))
        output.extend(low_planes)
        output.extend(high_planes)
    return bytes(output)


def tile_sheet(tiles: list[list[list[int]]]) -> list[list[int]]:
    rows = (len(tiles) + TILE_COLUMNS - 1) // TILE_COLUMNS
    pixels = [[0] * (TILE_COLUMNS * 8) for _ in range(rows * 8)]
    for index, tile in enumerate(tiles):
        origin_x = (index % TILE_COLUMNS) * 8
        origin_y = (index // TILE_COLUMNS) * 8
        for y, row in enumerate(tile):
            pixels[origin_y + y][origin_x:origin_x + 8] = row
    return pixels


def write_ppm(path: Path, pixels: list[list[int]]) -> None:
    palette = ((0, 0, 0), (73, 45, 86), (166, 94, 173), (245, 222, 250))
    width = len(pixels[0])
    with path.open("wb") as stream:
        stream.write(f"P6\n{width} {len(pixels)}\n255\n".encode("ascii"))
        for row in pixels:
            for color in row:
                stream.write(bytes(palette[color]))


def self_test() -> None:
    source = bytes((0xAA, 0xCC) * 8)
    tiles = decode_gb_2bpp(source)
    assert len(tiles) == 1
    assert tiles[0][0] == [3, 2, 1, 0, 3, 2, 1, 0]
    encoded = encode_snes_4bpp(tiles)
    assert len(encoded) == TILE_BYTES_SNES
    assert encoded[:16] == source
    assert encoded[16:] == bytes(16)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--m2ros-root", type=Path, default=Path("../sm/M2RoS"))
    parser.add_argument("--rom", type=Path, help="legally acquired Metroid II ROM")
    parser.add_argument("--out-dir", type=Path)
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        self_test()
        print("M2RoS Queen graphics converter self-test passed")
        return
    if args.out_dir is None:
        parser.error("--out-dir is required unless --self-test is used")
    if args.rom is not None and not args.rom.is_file():
        parser.error(f"ROM not found: {args.rom}")

    args.out_dir.mkdir(parents=True, exist_ok=True)
    manifest: dict[str, object] = {
        "format": "smedit-m2ros-queen-source-sheets-v1",
        "note": "Full source sheets; compose selected Queen frames before runtime use.",
        "assets": [],
    }
    records: list[dict[str, object]] = []
    for asset in ASSETS:
        raw, source = load_asset(asset, args.m2ros_root, args.rom)
        tiles = decode_gb_2bpp(raw)
        encoded = encode_snes_4bpp(tiles)
        output = args.out_dir / f"{asset.name}.4bpp"
        preview = args.out_dir / f"{asset.name}.ppm"
        output.write_bytes(encoded)
        write_ppm(preview, tile_sheet(tiles))
        records.append(
            {
                "name": asset.name,
                "source": source,
                "sourceSha256": hashlib.sha256(raw).hexdigest(),
                "sourceBytes": len(raw),
                "tileCount": len(tiles),
                "snes4bpp": output.name,
                "snesBytes": len(encoded),
                "preview": preview.name,
            }
        )
    manifest["assets"] = records
    (args.out_dir / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
    print(f"Converted {len(records)} M2RoS Queen sheets into {args.out_dir}")


if __name__ == "__main__":
    main()
