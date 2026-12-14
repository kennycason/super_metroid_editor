#!/usr/bin/env python3
"""Build the placeable Quick Charge and Overcharge IPS files and editor icons."""

from __future__ import annotations

import argparse
from dataclasses import dataclass
import hashlib
from pathlib import Path
import shutil

from build_auto_charge_patch import assemble, checked_record
from build_beam_ammo_patches import EXPECTED_SHA256, PATCH_DIR, decode_tile, pc
from build_hyper_beam_item_patch import (
    BASE_ROM, build_message_box_table, encode_small_message_tilemap, make_ips,
    message_box_entry, split_frame_into_tiles, u16,
)
from build_long_beam_patch import MESSAGE_HOOKS, build_morph_item_plms, write_item_icons
from build_spider_ball_patch import build_spider_item_gfx


@dataclass(frozen=True)
class Upgrade:
    name: str
    plm: int
    graphics: int
    message_id: int
    tilemap: int
    icon_x: int
    colors: dict[int, int]
    letter: tuple[str, ...]


UPGRADES = (
    Upgrade("quick charge", 0xF7D0, 0xF200, 0x28, 0xA000, 32, {1: 8, 9: 7, 12: 8},
            (".###.", "#...#", "#...#", "#...#", "#.#.#", ".###.", "....#")),
    Upgrade("overcharge", 0xFF00, 0xF300, 0x29, 0xA040, 48, {1: 4, 9: 6, 12: 5},
            (".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###.")),
)
SHARED_HOOKS = {
    0x81B354: bytes.fromhex("9C DE 09 9C E0 09"),
    0x90B843: bytes.fromhex("AD D0 0C C9 78 00 10 2B 1A 8D D0 0C"),
}
OVERCHARGE_HOOKS = {
    0x90B9E2: bytes.fromhex("22 00 80 93"),
    0x90BC9F: bytes.fromhex("22 37 8A 81"),
}
QUICK_CHARGE_HOOKS = {
    0x90B86D: bytes.fromhex("9C D0 0C 20 BE BC"),
}

QUICK_CHARGE_TABLE = 0x83D500
OVERCHARGE_CONFIG = 0x83D480


def default_quick_charge_steps() -> bytes:
    # Keep this default in sync with ChargeUpgradesPatch.quickChargeSteps.
    steps = bytearray(range(1, 121))
    for start, end, frames in ((1, 16, 10), (16, 60, 29), (60, 100, 27)):
        for frame in range(frames):
            lower = start + (end - start) * frame // frames
            upper = start + (end - start) * (frame + 1) // frames
            steps[lower:upper] = bytes((upper,)) * (upper - lower)
    return bytes(value for step in steps for value in (step, 1))


def item_frames(base: bytes, colors: dict[int, int], letter: tuple[str, ...]) -> list[list[list[int]]]:
    original = build_spider_item_gfx(base)
    frames = []
    for offset in (0, 128):
        tiles = [decode_tile(original[i : i + 32]) for i in range(offset, offset + 128, 32)]
        frame = [
            [colors.get(color, color) for color in tiles[y // 8 * 2][y % 8] + tiles[y // 8 * 2 + 1][y % 8]]
            for y in range(16)
        ]
        for y, row in enumerate(letter, start=4):
            for x, pixel in enumerate(row, start=7):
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

    shared_ranges = ((0x83D200, 0x100), (0x84FED0, 0x30))
    overcharge_ranges = ((0x83D300, 0x100), (OVERCHARGE_CONFIG, 4))
    quick_charge_ranges = ((0x83D4A0, 0x30),)
    records = dict(assemble(base, args.asar, "charge_upgrades", SHARED_HOOKS | OVERCHARGE_HOOKS | QUICK_CHARGE_HOOKS,
                            shared_ranges + overcharge_ranges + quick_charge_ranges))

    def variant_records(hooks, ranges):
        return [(pc(address), records.pop(pc(address))) for address in (*hooks, *(start for start, _ in ranges))]

    overcharge = variant_records(OVERCHARGE_HOOKS, overcharge_ranges)
    quick_charge = variant_records(QUICK_CHARGE_HOOKS, quick_charge_ranges)
    quick_charge.append(checked_record(base, QUICK_CHARGE_TABLE, default_quick_charge_steps()))
    shared = list(records.items())

    for address, (before, after) in MESSAGE_HOOKS.items():
        shared.append(checked_record(base, address, u16(after), u16(before)))
    shared.append(checked_record(base, 0x859C00, build_message_box_table(base)))
    # Each message uses the following entry's pointer to determine its length.
    for upgrade in UPGRADES:
        address = 0x859C00 + (upgrade.message_id - 1) * 6
        entry = message_box_entry(upgrade.tilemap)
        # The first tilemap pointer is also the end of the Auto Charge message.
        shared.append(checked_record(base, address, entry[:4]))
        shared.append(checked_record(base, address + 4, entry[4:]))
    last = UPGRADES[-1]
    shared.append(checked_record(base, 0x859C00 + last.message_id * 6 + 4, u16(last.tilemap + 64)))

    icons = []
    for index, upgrade in enumerate(UPGRADES):
        frames = item_frames(base, upgrade.colors, upgrade.letter)
        icons.append(((upgrade.icon_x, 128), frames[0]))
        plms = build_morph_item_plms(base, upgrade.plm, 0xFED0, upgrade.graphics,
                                   bytes((1 << index, upgrade.message_id, 0)))
        item = (
            checked_record(base, 0x840000 | upgrade.plm, plms),
            checked_record(base, 0x890000 | upgrade.graphics, b"".join(map(split_frame_into_tiles, frames))),
            checked_record(base, 0x850000 | upgrade.tilemap, encode_small_message_tilemap(upgrade.name)),
        )
        gameplay = overcharge if index == 1 else quick_charge
        output = PATCH_DIR / f"{upgrade.name.replace(' ', '_')}.ips"
        output.write_bytes(make_ips(sorted([*shared, *gameplay, *item])))
        print(f"Wrote {output.name}")
    write_item_icons(base, icons)


if __name__ == "__main__":
    main()
