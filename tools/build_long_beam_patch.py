#!/usr/bin/env python3
"""Rebuild the bundled Long Beam IPS and editor sprite from the NTSC base."""

from __future__ import annotations

import argparse
import hashlib
from pathlib import Path
import shutil
import struct
import subprocess
import tempfile

from build_beam_ammo_patches import EXPECTED_SHA256, PATCH_DIR, SOURCE_DIR, decode_lz5, decode_tile, pc
from build_hyper_beam_item_icon import SHEETS
from build_hyper_beam_item_patch import (
    BASE_ROM,
    ROOT,
    MORPH_CHOZO_LIST_END,
    MORPH_CHOZO_LIST_START,
    MORPH_HIDDEN_LIST_END,
    MORPH_HIDDEN_LIST_START,
    MORPH_PLM_SETUP_HIDDEN,
    MORPH_PLM_SETUP_VISIBLE_CHOZO,
    MORPH_VISIBLE_LIST_END,
    MORPH_VISIBLE_LIST_START,
    apply_ips,
    build_message_box_table,
    encode_small_message_tilemap,
    make_ips,
    message_box_entry,
    read_bank,
    relocate_morph_plm_list,
    split_frame_into_tiles,
    u16,
)
from build_spider_ball_patch import build_spider_item_gfx
from PIL import Image


PICKUP = 0xFAC0
GRAPHICS = 0xF600
MESSAGE_TILEMAP = 0x9EC0
# Each recolor uses the same geometry and white letter. Tiles stay in CRE
# palette 0, so placing an orb doesn't replace the room's palette.
PALETTES = (
    ((112, 80), {1: 4, 9: 6, 12: 5}),     # Violet
    ((112, 96), {1: 9, 9: 7, 12: 9}),     # Rose
    ((112, 112), {1: 8, 9: 7, 12: 8}),    # Green
    ((0, 128), {1: 13, 9: 7, 12: 13}),    # Blue
)
UPGRADES = (
    (0xFA00, "long beam", 0),
    (0xFC80, "longer beam", 2),
    (0xFD40, "longest beam", 3),
    (0xFE00, "ultra long beam", 1),
)

# Keep the full hook and config records for precondition and overlap checks.
HOOKS = {
    0x81B34E: bytes.fromhex("9C DA 09 9C DC 09"),
    0x90AF2B: bytes.fromhex("9D F0 0B BB"),
    0x90B11C: bytes.fromhex("9D F0 0B BB"),
    0x90B968: bytes.fromhex("22 97 B1 90"),
    0x90BA32: bytes.fromhex("22 97 B1 90"),
}
MESSAGE_HOOKS = {
    0x858251: (0x869D, 0x9C02),
    0x858255: (0x869B, 0x9C00),
    0x8582F2: (0x869F, 0x9C04),
    0x8582F7: (0x86A5, 0x9C0A),
}


def build_morph_item_plms(base: bytes, anchor: int, pickup: int, graphics: int, pickup_args: bytes) -> bytes:
    headers = bytearray()
    scripts = bytearray()
    for start, end, setup in (
        (MORPH_VISIBLE_LIST_START, MORPH_VISIBLE_LIST_END, MORPH_PLM_SETUP_VISIBLE_CHOZO),
        (MORPH_CHOZO_LIST_START, MORPH_CHOZO_LIST_END, MORPH_PLM_SETUP_VISIBLE_CHOZO),
        (MORPH_HIDDEN_LIST_START, MORPH_HIDDEN_LIST_END, MORPH_PLM_SETUP_HIDDEN),
    ):
        address = anchor + 12 + len(scripts)
        headers += u16(setup) + u16(address)
        scripts += relocate_morph_plm_list(
            read_bank(base, 0x84, start, end - start), start, address, pickup, graphics, pickup_args,
        )
    if len(headers) + len(scripts) > 0xC0:
        raise ValueError("Morph Ball-style PLMs exceed their reserved space.")
    return bytes(headers + scripts)


def build_frames(base: bytes, orb_colors: dict[int, int]) -> list[list[list[int]]]:
    gfx = build_spider_item_gfx(base)
    frames = []
    letter = {(x, y) for x in (8, 9) for y in range(4, 10)}
    letter.update((x, y) for x in (10, 11, 12) for y in (8, 9))
    for offset in (0, 128):
        tiles = [decode_tile(gfx[i : i + 32]) for i in range(offset, offset + 128, 32)]
        frame = [
            [orb_colors.get(color, color) for color in tiles[y // 8 * 2][y % 8] + tiles[y // 8 * 2 + 1][y % 8]]
            for y in range(16)
        ]
        for x, y in letter:
            for nx, ny in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)):
                if frame[ny][nx]:
                    frame[ny][nx] = 15
        for x, y in letter:
            frame[y][x] = 10  # bright white in the shared item palette
        frames.append(frame)
    return frames


def write_item_icons(base: bytes, icons: list[tuple[tuple[int, int], list[list[int]]]]) -> None:
    palette_pointer = int.from_bytes(read_bank(base, 0x8F, 0xE6A8, 3), "little")
    palette = struct.unpack_from("<16H", decode_lz5(base, pc(palette_pointer)).data)
    colors = [tuple(((word >> shift) & 31) * 255 // 31 for shift in (0, 5, 10)) + (255,) for word in palette]
    colors[0] = (0, 0, 0, 0)
    if SHEETS[0].read_bytes() != SHEETS[1].read_bytes():
        raise ValueError("The editor item sheets differ.")
    with Image.open(SHEETS[0]) as original:
        if original.width != 128 or original.height not in (128, 144):
            raise ValueError("Unexpected item sprite sheet size.")
        sheet = Image.new("RGBA", (128, 144))
        sheet.paste(original.convert("RGBA"))
    for (x, y), frame in icons:
        icon = Image.new("RGBA", (16, 16))
        icon.putdata([colors[color] for row in frame for color in row])
        cell = sheet.crop((x, y, x + 16, y + 16))
        if cell.getbbox() and cell.tobytes() != icon.tobytes():
            raise ValueError(f"Item sprite cell ({x}, {y}) is occupied.")
        sheet.paste(icon, (x, y))
    for path in SHEETS:
        sheet.save(path, optimize=True)


def build_patch(base: bytes, asar: str, frames: list[list[list[list[int]]]]) -> bytes:
    records: list[tuple[int, bytes]] = []

    def record(address: int, data: bytes, expected: bytes | None = None) -> None:
        offset = pc(address)
        if expected is None:
            expected = b"\xFF" * len(data)
        if base[offset : offset + len(data)] != expected:
            raise ValueError(f"Unexpected base ROM bytes at ${address:06X}.")
        records.append((offset, data))

    with tempfile.TemporaryDirectory(prefix="smedit-long-beam-") as directory:
        target = Path(directory) / "long-beam.sfc"
        target.write_bytes(base)
        subprocess.run([asar, "--no-title-check", "--fix-checksum=off", SOURCE_DIR / "long_beam.asm", target], check=True)
        patched = target.read_bytes()
    for address, expected in HOOKS.items():
        record(address, patched[pc(address) : pc(address) + len(expected)], expected)
    record(0x84FAC0, patched[pc(0x84FAC0) : pc(0x84FC00)])
    record(0x84FC00, patched[pc(0x84FC00) : pc(0x84FC80)])
    record(0x84FEC0, patched[pc(0x84FEC0) : pc(0x84FECB)])
    record(0x83DC00, patched[pc(0x83DC00) : pc(0x83DC20)])
    verified = bytearray(base)
    apply_ips(verified, make_ips(records))
    if verified != patched:
        raise ValueError("Long Beam assembly wrote outside its declared ranges.")

    for index, palette_frames in enumerate(frames):
        record(0x890000 | (GRAPHICS + 0x100 * index), b"".join(map(split_frame_into_tiles, palette_frames)))
    for address, (before, after) in MESSAGE_HOOKS.items():
        record(address, u16(after), u16(before))
    record(0x859C00, build_message_box_table(base))
    tilemap = MESSAGE_TILEMAP
    for index, (anchor, name, palette) in enumerate(UPGRADES):
        args = bytes((1 << index, 0x23 + index, 0))
        record(0x840000 | anchor, build_morph_item_plms(base, anchor, PICKUP, GRAPHICS + palette * 0x100, args))
        message = encode_small_message_tilemap(name)
        record(0x859CCC + 6 * index, message_box_entry(tilemap))
        record(0x850000 | tilemap, message)
        tilemap += len(message)
    record(0x859CE8, u16(tilemap))
    return make_ips(sorted(records))


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--rom", type=Path, default=BASE_ROM)
    parser.add_argument("--asar", default=shutil.which("asar"))
    args = parser.parse_args()
    if not args.asar:
        parser.error("Install Asar or provide its executable with --asar.")
    base = args.rom.read_bytes()
    if hashlib.sha256(base).hexdigest() != EXPECTED_SHA256:
        parser.error("Use the vanilla Super Metroid (Japan, USA) base ROM.")
    frames = [build_frames(base, colors) for _, colors in PALETTES]
    patch = build_patch(base, args.asar, frames)
    write_item_icons(base, [(coords, pair[0]) for (coords, _), pair in zip(PALETTES, frames, strict=True)])
    output = PATCH_DIR / "long_beam.ips"
    output.write_bytes(patch)
    print(f"Wrote {output.relative_to(ROOT)} ({len(patch)} bytes) and the Long Beam editor icon")


if __name__ == "__main__":
    main()
