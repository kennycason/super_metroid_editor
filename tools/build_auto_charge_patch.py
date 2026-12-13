#!/usr/bin/env python3
"""Build Auto Charge and its editor icon."""

from __future__ import annotations

import argparse
import hashlib
from pathlib import Path
import shutil
import subprocess
import tempfile

from build_beam_ammo_patches import EXPECTED_SHA256, PATCH_DIR, SOURCE_DIR, decode_tile, pc
from build_hyper_beam_item_patch import (
    BASE_ROM, apply_ips, build_message_box_table, encode_small_message_tilemap,
    make_ips, message_box_entry, read_bank, split_frame_into_tiles, u16,
)
from build_long_beam_patch import MESSAGE_HOOKS, build_morph_item_plms, write_item_icons
from build_spider_ball_patch import build_spider_item_gfx


GAME_HOOKS = {
    0x81B2F1: bytes.fromhex("9C D2 09 9C A8 09"),
    0x90B816: bytes.fromhex("AD 76 0A D0 08"),
    0x90BBE1: bytes.fromhex("08 E2 20 A9 93"),
    0x90DCF0: bytes.fromhex("AD 1F 0A 29 FF 00"),
    0x90EB3B: bytes.fromhex("20 4B EB"),
    0x91D750: bytes.fromhex("AD D0 0C F0 5B C9 3C 00 30 56"),
    0x91D76C: bytes.fromhex("AE 74 0A BD D5 D7"),
}

def checked_record(base: bytes, address: int, data: bytes, expected: bytes | None = None) -> tuple[int, bytes]:
    original = read_bank(base, address >> 16, address & 0xFFFF, len(data))
    if original != (expected if expected is not None else b"\xFF" * len(data)):
        raise ValueError(f"Unexpected base bytes at ${address:06X}.")
    return pc(address), data


def assemble(base: bytes, asar: str, name: str, hooks: dict[int, bytes], free_ranges: tuple[tuple[int, int], ...]):
    with tempfile.TemporaryDirectory(prefix="smedit-auto-charge-") as directory:
        output = Path(directory) / "auto-charge.sfc"
        output.write_bytes(base)
        subprocess.run([asar, "--no-title-check", "--fix-checksum=off", SOURCE_DIR / f"{name}.asm", output], check=True)
        patched = output.read_bytes()
    records = [
        checked_record(base, addr, patched[pc(addr) : pc(addr) + len(expected)], expected)
        for addr, expected in hooks.items()
    ]
    for addr, size in free_ranges:
        records.append(checked_record(base, addr, patched[pc(addr) : pc(addr) + size]))
    verified = bytearray(base)
    apply_ips(verified, make_ips(records))
    if verified != patched:
        raise ValueError(f"{name} assembled outside its declared ranges.")
    return records


def item_frames(base: bytes) -> list[list[list[int]]]:
    colors = {0: 0, 1: 3, 9: 2, 12: 1, 13: 15, 15: 3}
    original = build_spider_item_gfx(base)
    bolt = ("...##.", "..##..", ".##...", "#####.", "..##..", ".##...", ".#....")
    frames = []
    for offset in (0, 128):
        tiles = [decode_tile(original[i : i + 32]) for i in range(offset, offset + 128, 32)]
        frame = [
            [colors[color] for color in tiles[y // 8 * 2][y % 8] + tiles[y // 8 * 2 + 1][y % 8]]
            for y in range(16)
        ]
        for y, row in enumerate(bolt, start=4):
            for x, pixel in enumerate(row, start=5):
                if pixel == "#":
                    frame[y][x] = 10
        frames.append(frame)
    return frames


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--rom", type=Path, default=BASE_ROM)
    parser.add_argument("--asar", default=shutil.which("asar"))
    args = parser.parse_args()
    if not args.asar:
        parser.error("Install Asar or specify --asar.")
    base = args.rom.read_bytes()
    if hashlib.sha256(base).hexdigest() != EXPECTED_SHA256:
        parser.error("Use the vanilla Super Metroid (Japan, USA) ROM.")

    game = assemble(base, args.asar, "auto_charge", GAME_HOOKS, (
        (0x84F0C0, 0x40), (0x84F100, 0xD0), (0x84F1D0, 0x30), (0x84F8E0, 0x120), (0x90FFE4, 0x18),
    ))
    frames = item_frames(base)
    plms = build_morph_item_plms(base, 0xF000, 0xF0C0, 0xFE00, b"\0\0\0")
    game.append(checked_record(base, 0x84F000, plms))
    game.append(checked_record(base, 0x89FE00, b"".join(map(split_frame_into_tiles, frames))))
    for address, (before, after) in MESSAGE_HOOKS.items():
        game.append(checked_record(base, address, u16(after), u16(before)))
    game.extend((
        checked_record(base, 0x859C00, build_message_box_table(base)),
        checked_record(base, 0x859CE4, message_box_entry(0x9FC0)[:4]),
        checked_record(base, 0x859CE8, u16(0x9FC0)),  # Long Beam's fourth message end
        checked_record(base, 0x859CEE, u16(0xA000)),
        checked_record(base, 0x859FC0, encode_small_message_tilemap("auto charge")),
    ))

    write_item_icons(base, [((16, 128), frames[0])])
    output = PATCH_DIR / "auto_charge.ips"
    output.write_bytes(make_ips(sorted(game)))
    print(f"Wrote {output.name}")


if __name__ == "__main__":
    main()
