#!/usr/bin/env python3
"""Build the placeable Steady Shot IPS and editor icon."""

import argparse
import hashlib
from pathlib import Path
import shutil

from build_auto_charge_patch import assemble, checked_record
from build_beam_ammo_patches import EXPECTED_SHA256, PATCH_DIR
from build_charge_upgrades_patches import item_frames
from build_hyper_beam_item_patch import (
    BASE_ROM, MORPH_CHOZO_LIST_END, MORPH_CHOZO_LIST_START, MORPH_HIDDEN_LIST_END,
    MORPH_HIDDEN_LIST_START, MORPH_PLM_SETUP_HIDDEN, MORPH_PLM_SETUP_VISIBLE_CHOZO,
    MORPH_VISIBLE_LIST_END, MORPH_VISIBLE_LIST_START, build_message_box_table,
    encode_small_message_tilemap, make_ips, message_box_entry, read_bank,
    relocate_morph_plm_list, split_frame_into_tiles, u16,
)
from build_long_beam_patch import MESSAGE_HOOKS, write_item_icons


HOOKS = {
    0x81B3B3: bytes.fromhex("A2 00 00 A9 00 00"),
    0x8582F9: bytes.fromhex("38 E5 00 85 09"),
    0x90B8E8: bytes.fromhex("22 00 80 93"),
    0x90B9E6: bytes.fromhex("BD 18 0C 48"),
}
FREE_RANGES = ((0x93F800, 0x100), (0x93F900, 2), (0x84F474, 0x0C))
PLMS = 0xF48A
PICKUP = 0xF474
GRAPHICS = 0xF500
MESSAGE_ID = 0x2A
TILEMAP = 0xA080


def item_plm_records(base):
    # Energy Tank Refill owns $F480–$F489. Put the hidden script before it.
    headers = bytearray()
    scripts = bytearray()
    for start, end in (
        (MORPH_VISIBLE_LIST_START, MORPH_VISIBLE_LIST_END),
        (MORPH_CHOZO_LIST_START, MORPH_CHOZO_LIST_END),
    ):
        address = PLMS + 12 + len(scripts)
        headers += u16(MORPH_PLM_SETUP_VISIBLE_CHOZO) + u16(address)
        scripts += relocate_morph_plm_list(read_bank(base, 0x84, start, end - start), start, address, PICKUP, GRAPHICS)
    hidden_start = 0xF430
    headers += u16(MORPH_PLM_SETUP_HIDDEN) + u16(hidden_start)
    hidden = relocate_morph_plm_list(
        read_bank(base, 0x84, MORPH_HIDDEN_LIST_START, MORPH_HIDDEN_LIST_END - MORPH_HIDDEN_LIST_START),
        MORPH_HIDDEN_LIST_START, hidden_start, PICKUP, GRAPHICS,
    )
    if PLMS + len(headers) + len(scripts) > 0xF500 or hidden_start + len(hidden) > PICKUP:
        raise ValueError("Steady Shot scripts exceed their reserved space.")
    return (
        checked_record(base, 0x840000 | PLMS, (headers + scripts).ljust(0xF500 - PLMS, b"\xFF")),
        checked_record(base, 0x840000 | hidden_start, hidden.ljust(PICKUP - hidden_start, b"\xFF")),
    )


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--rom", type=Path, default=BASE_ROM)
    parser.add_argument("--asar", default=shutil.which("asar"))
    args = parser.parse_args()
    if not args.asar:
        parser.error("Install Asar or specify --asar.")
    base = args.rom.read_bytes()
    if hashlib.sha256(base).hexdigest() != EXPECTED_SHA256:
        parser.error("Use the vanilla Super Metroid (Japan, USA) ROM.")

    records = assemble(base, args.asar, "steady_shot", HOOKS, FREE_RANGES)
    frames = item_frames(base, {1: 3, 9: 7, 12: 2}, (".####", "#....", "#....", ".###.", "....#", "....#", "####."))
    records.extend(item_plm_records(base))
    records.append(checked_record(base, 0x890000 | GRAPHICS, b"".join(map(split_frame_into_tiles, frames))))
    for address, (before, after) in MESSAGE_HOOKS.items():
        records.append(checked_record(base, address, u16(after), u16(before)))
    entry_address = 0x859C00 + (MESSAGE_ID - 1) * 6
    entry = message_box_entry(TILEMAP)
    records.extend((
        checked_record(base, 0x859C00, build_message_box_table(base)),
        checked_record(base, entry_address, entry[:4]),
        checked_record(base, entry_address + 4, entry[4:]),  # Also the Overcharge end pointer.
        checked_record(base, 0x850000 | TILEMAP, encode_small_message_tilemap("steady shot")),
    ))
    write_item_icons(base, [((64, 128), frames[0])])
    output = PATCH_DIR / "steady_shot.ips"
    output.write_bytes(make_ips(sorted(records)))
    print(f"Wrote {output.name}")


if __name__ == "__main__":
    main()
