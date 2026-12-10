#!/usr/bin/env python3
"""Rebuild the beam ammo IPS files and matching editor icon from the NTSC base."""

from __future__ import annotations

import argparse
import hashlib
from pathlib import Path
import shutil
import struct
import subprocess
import sys
import tempfile

from PIL import Image

from build_hyper_beam_item_patch import (
    BASE_ROM,
    ROOT,
    CUSTOM_ITEM_MESSAGE_TILEMAP_END,
    MESSAGE_BOX_TABLE_RELOCATED,
    MORPH_VISIBLE_LIST_START,
    MORPH_VISIBLE_LIST_END,
    MORPH_CHOZO_LIST_START,
    MORPH_CHOZO_LIST_END,
    MORPH_HIDDEN_LIST_START,
    MORPH_HIDDEN_LIST_END,
    apply_ips,
    build_message_box_table,
    encode_small_message_tilemap,
    encode_4bpp_tile,
    lorom_pc,
    make_ips,
    read_bank,
    relocate_morph_plm_list,
    split_frame_into_tiles,
)

sys.path.insert(0, str(ROOT / "parity"))
from lz5_oracle import decode_lz5


EXPECTED_SHA256 = "12b77c4bc9c1832cee8881244659065ee1d84c70c3d29e6eaf92e6798cc2ca72"
PATCH_DIR = ROOT / "shared/src/commonMain/resources/patches"
SOURCE_DIR = ROOT / "tools/asm"

# Retain full hooks and operands in the IPS even when part of a replacement
# matches vanilla. The editor uses these ranges to detect patch conflicts.
HOOKS = {
    "beam_ammo": {
        0x81B309: 3, 0x8180E8: 3,
        0xA2AAC3: 4, 0xA2AAE7: 8, 0xA2AB1F: 7,
        0x90B88F: 3, 0x90B8BD: 3, 0x90B986: 3, 0x90B9B4: 3, 0x90BCD1: 3, 0x90BCEB: 3,
        0x9491D5: 4,
        0x82E41D: 7, 0x82E7A8: 4, 0x82E845: 7, 0x82EAF5: 7,
        0x86EEB1: 3, 0x86EEB6: 3, 0x86EEC0: 3,
        0x86EF42: 3, 0x86EF47: 3, 0x86EF51: 3,
        0x86F027: 3, 0x86F08E: 3,
        0x8DB281: 0x65, 0x9AD900: 0xA0, 0x9AD9E0: 0x20, 0x9ADAE0: 0x20,
        0x858251: 2, 0x858255: 2, 0x8582F2: 2, 0x8582F7: 2,
        0x85848C: 4,
        0x859C00: 192,
    },
    "beam_ammo_hud": {
        0x84EF27: 2, 0x84EF7B: 2, 0x84EFCF: 2, 0x8180EB: 3,
        0x8099D5: 4, 0x8099E4: 4, 0x8099EB: 4, 0x8099F2: 4,
        0x8099F9: 4, 0x809A00: 4, 0x809A07: 4,
        0x809A19: 3, 0x809A29: 3, 0x809A39: 3, 0x809A49: 3,
        0x809B09: 3, 0x809B14: 3, 0x809B23: 3,
        0x809C10: 3, 0x809C26: 3, 0x809C4F: 3, 0x809D6E: 10, 0x809B4E: 6,
        0x809955: 4, 0x809BF3: 3,
        0x828F70: 0x64,
    },
}

# The blue and white indices are stable across the vanilla room palettes.
ORB = (
    "000DD000",
    "00DAAD00",
    "0DAAAAD0",
    "DAAADDDD",
    "DDAADDDD",
    "0DDDDDD0",
    "00DDDD00",
    "000DD000",
)

HUD_ORB = (
    "22233222",
    "22311322",
    "23111132",
    "31112223",
    "31222223",
    "23222232",
    "22322322",
    "22233222",
)


def pc(address: int) -> int:
    return lorom_pc(address >> 16, address & 0xFFFF)


def pixels(rows: tuple[str, ...]) -> list[list[int]]:
    return [[int(color, 16) for color in row] for row in rows]


def decode_tile(tile: bytes) -> list[list[int]]:
    return [
        [
            sum(((tile[16 * (plane // 2) + 2 * y + plane % 2] >> (7 - x)) & 1) << plane for plane in range(4))
            for x in range(8)
        ]
        for y in range(8)
    ]


def missile_canister(tiles: bytes, metatiles: bytes, index: int) -> list[list[int]]:
    frame = [[0] * 16 for _ in range(16)]
    for quadrant, word in enumerate(struct.unpack_from("<4H", metatiles, index * 8)):
        start = ((word & 0x03FF) - 0x280) * 32
        tile = decode_tile(tiles[start:start + 32])
        x, y = quadrant % 2 * 8, quadrant // 2 * 8
        for row, colors in enumerate(tile):
            frame[y + row][x:x + 8] = colors
    return frame


def expansion_frames(tiles: bytes, metatiles: bytes) -> tuple[list[list[int]], list[list[int]]]:
    frames = []
    for index in (0x4C, 0x4D):
        frame = missile_canister(tiles, metatiles, index)
        frame[3][6:10] = [0] * 4
        frame[13][5:11] = [0] * 6
        for y in range(4, 13):
            frame[y][4:12] = [0] * 8
        orb = pixels(ORB)
        if index == 0x4D:
            orb[4][4] = orb[5][3] = 10
        for y, row in enumerate(orb, start=5):
            frame[y][4:12] = row
        frames.append(frame)
    return frames[0], frames[1]


def write_station_art(tiles: bytes, metatiles: bytes, work: Path) -> None:
    replacements = [(0xC4, 0x2D2, 0x28D), (0xC5, 0x2D3, 0x29D), (0xC6, 0x2D4, 0x2E6), (0xA4, 0x2C2, 0x2E7)]
    entries = bytearray()
    for index, (metatile, original, target) in enumerate(replacements):
        start = (original - 0x280) * 32
        art = decode_tile(tiles[start:start + 32])
        colors = {0: 0, 1: 10, 2: 4, 3: 13}
        transformed = [[colors[color] for color in row] for row in art]
        # The station lens crosses the boundary between the two drawn blocks.
        # Both tiles use the same lens silhouette so no animation frame clips it.
        orb = pixels(ORB)
        if index == 3:
            for y, row in enumerate(orb[:4], start=4):
                transformed[y][4:8] = row[:4]
        else:
            for y in range(6):
                transformed[y][3:8] = [0] * 5
            for y, row in enumerate(orb[4:]):
                transformed[y][4:8] = row[:4]
            if index > 0:
                transformed[index][7] = 10
        (work / f"station_{index}.bin").write_bytes(encode_4bpp_tile(transformed))
        words = struct.unpack_from("<4H", metatiles, metatile * 8)
        entries.extend(struct.pack("<4H", *(target | (word & 0xFC00) if word & 0x03FF == original else word for word in words)))
    (work / "station_metatiles.bin").write_bytes(entries)


def write_drop_art(base: bytes, work: Path) -> None:
    # Recolor the native energy tiles using existing colors in shared OBJ palette 5.
    # $38-$3C, $3F, and $47 are unused in the standard gameplay sprite sheet.
    tile_ids = {0x3E: 0x38, 0x3D: 0x39, 0x41: 0x3A, 0x42: 0x3B, 0x44: 0x3C, 0x45: 0x3F, 0x46: 0x47}
    colors = {0: 0, 1: 1, 5: 1, 6: 0xF, 7: 0xE}
    tiles = {}
    for source, target in tile_ids.items():
        tile = decode_tile(read_bank(base, 0x9A, 0xD200 + source * 32, 32))
        tiles[target] = encode_4bpp_tile([[colors[color] for color in row] for row in tile])
    (work / "drop_tiles_38_3c.4bpp").write_bytes(b"".join(tiles[index] for index in range(0x38, 0x3D)))
    (work / "drop_tile_3f.4bpp").write_bytes(tiles[0x3F])
    (work / "drop_tile_47.4bpp").write_bytes(tiles[0x47])

    # Use the unused dust-cloud copies of the eight energy frames. Keep the
    # native quadrant offsets, flips, and palette, replacing only tile indices.
    maps = bytearray(read_bank(base, 0x8D, 0xC064, 0xC0C9 - 0xC064))
    offset = 0
    while offset < len(maps):
        count = struct.unpack_from("<H", maps, offset)[0]
        offset += 2
        for _ in range(count):
            attributes = struct.unpack_from("<H", maps, offset + 3)[0]
            struct.pack_into("<H", maps, offset + 3, (attributes & 0xFE00) | tile_ids[attributes & 0x01FF])
            offset += 5
    (work / "drop_spritemaps.bin").write_bytes(maps)


def write_graphics(base: bytes, work: Path) -> list[list[int]]:
    labels = []
    offset = 0xF518
    ranges = (
        ("Visible", MORPH_VISIBLE_LIST_START, MORPH_VISIBLE_LIST_END),
        ("Chozo", MORPH_CHOZO_LIST_START, MORPH_CHOZO_LIST_END),
        ("Hidden", MORPH_HIDDEN_LIST_START, MORPH_HIDDEN_LIST_END),
    )
    for name, start, end in ranges:
        original = read_bank(base, 0x84, start, end - start)
        relocated = relocate_morph_plm_list(original, start, offset, 0xF620, 0xF400)
        labels.append(f'Expansion{name}List:\n    incbin "expansion_{name.lower()}.bin"\n')
        (work / f"expansion_{name.lower()}.bin").write_bytes(relocated)
        offset += len(relocated)
    if offset > 0xF620:
        raise ValueError("Expansion instruction lists overlap the pickup routine.")
    (work / "expansion_lists.asm").write_text("".join(labels))
    cre = decode_lz5(base, pc(0xB98000)).data
    table = decode_lz5(base, pc(0xB9A09D)).data
    expansion, bright_frame = expansion_frames(cre, table)
    (work / "expansion.4bpp").write_bytes(split_frame_into_tiles(expansion) + split_frame_into_tiles(bright_frame))
    write_drop_art(base, work)
    hud_center = [[1] * 8, *([[2] * 8] * 3), *pixels(HUD_ORB), *([[2] * 8] * 3), [1] * 8]
    (work / "beam_hud.2bpp").write_bytes(
        encode_4bpp_tile(hud_center[:8])[:16] + encode_4bpp_tile(hud_center[8:])[:16]
    )
    write_station_art(cre, table, work)
    message_table = build_message_box_table(base)
    assert MESSAGE_BOX_TABLE_RELOCATED + len(message_table) == 0x9CC0
    assert CUSTOM_ITEM_MESSAGE_TILEMAP_END == 0x9D80
    (work / "message_table.bin").write_bytes(message_table)
    (work / "expansion_message.bin").write_bytes(encode_small_message_tilemap("beam ammo expansion"))
    # Keep the blank line and "COMPLETED." from the native energy recharge box.
    refill = encode_small_message_tilemap("beam ammo refill", palette_bits=0x3C00)
    refill += read_bank(base, 0x85, 0x927F, 0x80)
    (work / "refill_message.bin").write_bytes(refill)
    return expansion


def write_icon(base: bytes, expansion: list[list[int]]) -> None:
    palette_address = int.from_bytes(base[pc(0x8FE6A8):][:3], "little")
    palette = struct.unpack_from("<16H", decode_lz5(base, pc(palette_address)).data)
    colors = [tuple(((word >> shift) & 31) * 255 // 31 for shift in (0, 5, 10)) + (255,) for word in palette]
    colors[0] = (0, 0, 0, 0)
    icon = Image.new("RGBA", (16, 16))
    icon.putdata([colors[color] for row in expansion for color in row])
    sheets = [
        ROOT / f"{part}/src/jvmMain/resources/item_sprites.png"
        for part in ("shared", "desktopApp")
    ]
    if sheets[0].read_bytes() != sheets[1].read_bytes():
        raise ValueError("The editor item sheets differ.")
    sheet = Image.open(sheets[0]).convert("RGBA")
    # This sprite cell is reserved by the Beam Ammo Expansion catalog entry.
    sheet.paste(icon, (96, 80))
    for path in sheets:
        sheet.save(path, optimize=True)


def make_patch(asar: Path, base: bytes, work: Path, name: str) -> bytes:
    source = work / f"{name}.asm"
    shutil.copyfile(SOURCE_DIR / source.name, source)
    rom = work / f"{name}.sfc"
    rom.write_bytes(base)
    subprocess.run([asar, "--no-title-check", "--fix-checksum=off", source, rom], cwd=work, check=True)
    patched = rom.read_bytes()
    if len(patched) != len(base):
        raise ValueError(f"{name} changed the ROM size.")
    hook_offsets = {offset for address, size in HOOKS[name].items() for offset in range(pc(address), pc(address) + size)}
    # Preserve the shared table as a record distinct from Beam Ammo's private entries.
    shared_table_end = pc(0x859CC0) if name == "beam_ammo" else None
    records = []
    start = None
    for offset, (before, after) in enumerate(zip(base, patched)):
        changed = before != after or offset in hook_offsets
        if start is not None and (not changed or offset == shared_table_end):
            records.append((start, patched[start:offset]))
            start = None
        if changed and start is None:
            start = offset
    if start is not None:
        records.append((start, patched[start:]))
    result = make_ips(records)
    verified = bytearray(base)
    apply_ips(verified, result)
    if verified != patched:
        raise ValueError(f"{name} failed its IPS round trip.")
    return result


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--asar", type=Path, default=shutil.which("asar") or shutil.which("asar-standalone"), required=False)
    parser.add_argument("--rom", type=Path, default=BASE_ROM)
    args = parser.parse_args()
    if args.asar is None:
        parser.error("Set --asar to the Asar 1.81 executable.")
    asar = Path(args.asar).resolve()
    base = args.rom.read_bytes()
    if len(base) % 0x8000 == 0x200:
        base = base[0x200:]
    if hashlib.sha256(base).hexdigest() != EXPECTED_SHA256:
        parser.error("Use the vanilla Super Metroid (Japan, USA) base ROM.")
    with tempfile.TemporaryDirectory(prefix="smedit-beam-ammo-") as temp:
        work = Path(temp)
        expansion = write_graphics(base, work)
        patches = {name: make_patch(asar, base, work, name) for name in ("beam_ammo", "beam_ammo_hud")}
    write_icon(base, expansion)
    for name, payload in patches.items():
        target = PATCH_DIR / f"{name}.ips"
        target.write_bytes(payload)
        print(f"Wrote {target.relative_to(ROOT)} ({len(payload)} bytes)")


if __name__ == "__main__":
    main()
