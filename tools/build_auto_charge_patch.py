#!/usr/bin/env python3
"""Build Auto Charge, its editor icon, and the optional pause controls."""

from __future__ import annotations

import argparse
import hashlib
from pathlib import Path
import shutil
import subprocess
import tempfile

from build_beam_ammo_patches import EXPECTED_SHA256, PATCH_DIR, SOURCE_DIR, decode_tile, pc
from build_hyper_beam_item_patch import (
    BASE_ROM, apply_ips, build_message_box_table, encode_4bpp_tile, encode_small_message_tilemap,
    make_ips, message_box_entry, read_bank, split_frame_into_tiles, u16,
)
from build_long_beam_patch import MESSAGE_HOOKS, build_morph_item_plms, write_item_icons
from build_spider_ball_patch import (
    PAUSE_SPIDER_LABEL_TILE_IDS, build_spider_item_gfx, validate_pause_label_tile_allocation,
)


TILE_IDS = tuple(range(0x281, 0x284))
GAME_HOOKS = {
    0x81B2F1: bytes.fromhex("9C D2 09 9C A8 09"),
    0x90B816: bytes.fromhex("AD 76 0A D0 08"),
    0x90BBE1: bytes.fromhex("08 E2 20 A9 93"),
    0x90DCF0: bytes.fromhex("AD 1F 0A 29 FF 00"),
    0x90EB3B: bytes.fromhex("20 4B EB"),
    0x91D750: bytes.fromhex("AD D0 0C F0 5B C9 3C 00 30 56"),
    0x91D76C: bytes.fromhex("AE 74 0A BD D5 D7"),
}
PAUSE_HOOKS = {
    0x82A1DB: bytes.fromhex("A0 00 00"),
    0x82AC15: bytes.fromhex("AD D6 09"),
    0x82AC6A: bytes.fromhex("BE AF"),
    0x82B034: bytes.fromhex("A2 00 00 20 3F B4"),
    0x82B267: bytes.fromhex("08 C2 30"),
    0x82B459: bytes.fromhex("AD 76 0A D0 0F"),
    0x82B49D: bytes.fromhex("A9 FF FF"),
    0x82B56B: bytes.fromhex("A5 8F 89 80 00"),
}
WEAPONS_HEADER = bytes.fromhex("41 39 43 39 F9 38 FA 38 FB 38 43 79 41 79")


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


def pause_label(base: bytes) -> bytes:
    # Repack the original CHARGE glyphs as A CHRG, with the same left padding,
    # baseline, and one-pixel letter spacing. The tilemap reuses $0D8 for CH.
    charge_tiles = [
        decode_tile(read_bank(base, 0xB6, 0x8000 + tile_id * 32, 32))
        for tile_id in (0x0D8, 0x0D9, 0x0DA, 0x0E7)
    ]
    charge = [[pixel for tile in charge_tiles for pixel in tile[y]] for y in range(8)]
    background = 0x0B
    first_tile = [[background] + row[11:15] + [background] * 3 for row in charge]
    last_two_tiles = [row[8:11] + row[16:25] + [background] * 4 for row in charge]
    return encode_4bpp_tile(first_tile) + b"".join(
        encode_4bpp_tile([row[x : x + 8] for row in last_two_tiles]) for x in (0, 8)
    )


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

    validate_pause_label_tile_allocation(base, TILE_IDS)
    if set(TILE_IDS) & set(PAUSE_SPIDER_LABEL_TILE_IDS):
        raise ValueError("Auto Charge and Spider Ball pause labels overlap.")
    if read_bank(base, 0xB6, 0xEB86, 14) != bytes(14) or read_bank(base, 0xB6, 0xEBC6, 14) != WEAPONS_HEADER:
        raise ValueError("The Auto Charge pause row no longer fits above Charge Beam.")
    pause = assemble(base, args.asar, "auto_charge_pause", PAUSE_HOOKS, ((0x82F900, 0x180),))
    gfx_addr = 0xB68000 + TILE_IDS[0] * 32
    original_tiles = read_bank(base, 0xB6, gfx_addr & 0xFFFF, len(TILE_IDS) * 32)
    pause.append(checked_record(base, gfx_addr, pause_label(base), original_tiles))

    write_item_icons(base, [((16, 128), frames[0])])
    for name, records in (("auto_charge", game), ("auto_charge_pause", pause)):
        output = PATCH_DIR / f"{name}.ips"
        output.write_bytes(make_ips(sorted(records)))
        print(f"Wrote {output.name}")


if __name__ == "__main__":
    main()
