#!/usr/bin/env python3
"""Assemble the shared Weapons menu and generate its native-font labels."""

import argparse
import hashlib
from itertools import groupby
from pathlib import Path
import shutil

from build_auto_charge_patch import assemble, checked_record
from build_beam_ammo_patches import EXPECTED_SHA256, PATCH_DIR, decode_tile, pc
from build_hyper_beam_item_patch import BASE_ROM, encode_4bpp_tile, make_ips, read_bank, u16
from build_spider_ball_patch import PAUSE_SPIDER_LABEL_TILE_IDS, validate_pause_label_tile_allocation


HOOKS = {
    0x82A1DB: bytes.fromhex("A0 00 00"),
    0x82AC15: bytes.fromhex("AD D6 09"),
    0x82AC6A: bytes.fromhex("BE AF"),
    0x82B0B3: bytes.fromhex("A9 00 0C"),
    0x82B267: bytes.fromhex("08 C2 30"),
    0x82B459: bytes.fromhex("AD 76 0A D0 0F"),
    0x82B48C: bytes.fromhex("AD 76 0A D0 0C"),
    0x82B56B: bytes.fromhex("A5 8F 89 80 00"),
    0x82B595: bytes.fromhex("A8 B9 00 00 85 00"),
}
FREE_RANGES = ((0x82FE80, 0x180), (0x83D600, 2), (0x83D602, 0x4FE), (0x83DB00, 0x50))
AUTO_LABEL_TILES = (0x281, 0x282, 0x283)
LABEL_TILES = (0x20C, 0x20F, 0x21C, 0x21D, 0x21F, 0x22F, 0x234, 0x250, 0x25F, 0x260,
               0x261, 0x262, 0x270, 0x273, 0x275, 0x27F, 0x284, 0x285, 0x298, 0x299)
BACKGROUND = 0x0B
FOREGROUND = 0x0A


def equipment_art(base, tile_ids):
    tiles = [decode_tile(read_bank(base, 0xB6, 0x8000 + tile * 32, 32)) for tile in tile_ids]
    return [[pixel for tile in tiles for pixel in tile[y]] for y in range(8)]


def auto_charge_tiles(base):
    # Preserve the established A CHRG art, with CH taken directly from tile $D8.
    charge = equipment_art(base, (0xD8, 0xD9, 0xDA, 0xE7))
    a = [[BACKGROUND] + row[11:15] + [BACKGROUND] * 3 for row in charge]
    rg = [row[8:11] + row[16:25] + [BACKGROUND] * 4 for row in charge]
    return [encode_4bpp_tile(pixels) for pixels in (a, [row[:8] for row in rg], [row[8:] for row in rg])]


def equipment_font(base):
    glyphs = {}
    for text, tile_ids in (
        ("CHARGE", (0xD8, 0xD9, 0xDA, 0xE7)),
        ("MORPHINGBALL", (0x120, 0x121, 0x122, 0x123, 0x117, 0x118, 0x10F, 0x11F)),
        ("SCREWATTACK", range(0xE0, 0xE7)),
        ("VARIASUIT", range(0x100, 0x106)),
    ):
        rows = equipment_art(base, tile_ids)
        ink = [x for x in range(len(rows[0])) if any(row[x] == FOREGROUND for row in rows)]
        spans = [[x for _, x in group] for _, group in groupby(enumerate(ink), lambda pair: pair[1] - pair[0])]
        for letter, columns in zip(text, spans, strict=True):
            glyphs.setdefault(letter, [[row[x] for x in columns] for row in rows])

    # Q and tier digits are absent from the stock weapon labels.
    q = [row.copy() for row in glyphs["O"]]
    q[5][2] = q[6][3] = FOREGROUND
    glyphs["Q"] = q
    for digit, lines in {
        "2": (".##.", "#..#", "..#.", ".#..", "####"),
        "3": ("###.", "...#", ".##.", "...#", "###."),
        "4": ("#..#", "#..#", "####", "...#", "...#"),
    }.items():
        glyphs[digit] = [[BACKGROUND] * 4] * 2 + [
            [FOREGROUND if pixel == "#" else BACKGROUND for pixel in row] for row in lines
        ] + [[BACKGROUND] * 4]
    return glyphs


def build_labels(base):
    glyphs = equipment_font(base)
    graphics = dict(zip(AUTO_LABEL_TILES, auto_charge_tiles(base), strict=True))
    allocated = {}
    tile_ids = iter(LABEL_TILES)

    def tile_word(pixels):
        if all(color == BACKGROUND for row in pixels for color in row):
            return 0x08D4
        art = encode_4bpp_tile(pixels)
        if art not in allocated:
            tile = next(tile_ids)
            graphics[tile] = art
            allocated[art] = tile
        return 0x0800 | allocated[art]

    charge = (0x08D8, 0x0A82, 0x0A83)
    labels = [b"".join(map(u16, (0x08FF, 0x0A81, *charge)))]
    for prefix in ("Q", "O"):
        leading_tile = tile_word([([BACKGROUND] + row + [BACKGROUND] * 8)[:8] for row in glyphs[prefix]])
        labels.append(b"".join(map(u16, (0x08FF, leading_tile, *charge))))
    for name in ("L BEAM", "L2 BEAM", "L3 BEAM", "L4 BEAM", "S SHOT"):
        rows = [[BACKGROUND] * 32 for _ in range(8)]
        x = 1
        for letter in name:
            if letter == " ":
                x += 2
                continue
            glyph = glyphs[letter]
            right = x + len(glyph[0])
            if right > len(rows[0]):
                raise ValueError(f"{name} does not fit the Weapons label.")
            for y, row in enumerate(glyph):
                rows[y][x:right] = row
            x = right + 1
        words = [0x08FF] + [tile_word([row[x:x + 8] for row in rows]) for x in range(0, 32, 8)]
        labels.append(b"".join(map(u16, words)))

    validate_pause_label_tile_allocation(base, tuple(graphics))
    if set(graphics) & set(PAUSE_SPIDER_LABEL_TILE_IDS):
        raise ValueError("The Weapons and Spider Ball pause labels overlap.")
    return b"".join(labels), graphics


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

    records = dict(assemble(base, args.asar, "beam_inventory", HOOKS, FREE_RANGES))
    labels, graphics = build_labels(base)
    if len(labels) != len(records[pc(0x83DB00)]):
        raise ValueError("Unexpected Weapons label table size.")
    records[pc(0x83DB00)] = labels
    expected = {pc(address): data for address, data in HOOKS.items()}
    for tile, art in graphics.items():
        address = 0xB68000 + tile * 32
        original = read_bank(base, 0xB6, address & 0xFFFF, 32)
        offset, data = checked_record(base, address, art, original)
        records[offset] = data
        expected[offset] = original
    # Four independently editable graphic tiles for each of eight labels. The
    # expected-only records are checked and claimed only when used by an edit.
    optional = (0x298, 0x299, 0x2A4, 0x2A8, 0x2A9, 0x2AA, 0x2AD, 0x2AE, 0x2B0, 0x2B1, 0x2B2)
    hyper = (0x2B7, 0x2BA, 0x2C0, 0x2C1)
    validate_pause_label_tile_allocation(base, tuple(graphics) + optional + hyper)
    assert not set(optional + hyper) & set(PAUSE_SPIDER_LABEL_TILE_IDS)
    assert len(graphics) + len(optional) >= 8 * 4
    expected[pc(0x82C008)] = read_bank(base, 0x82, 0xC008, 10)
    for tile in optional + hyper:
        address = 0xB68000 + tile * 32
        expected[pc(address)] = read_bank(base, 0xB6, address & 0xFFFF, 32)
    for name, writes in (("beam_inventory", records), ("beam_inventory_expected", expected)):
        output = PATCH_DIR / f"{name}.ips"
        output.write_bytes(make_ips(sorted(writes.items())))
        print(f"Wrote {output.name}")


if __name__ == "__main__":
    main()
