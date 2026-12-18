#!/usr/bin/env python3
"""Compare Kotlin and Python LZ5 decompression byte-by-byte."""

from diagnostic_paths import decompress_lz5, diagnostic_paths


def snes_to_pc(snes_addr):
    bank = (snes_addr >> 16) & 0xFF
    addr = snes_addr & 0xFFFF
    return ((bank & 0x7F) * 0x8000) + (addr & 0x7FFF)


def main():
    rom_path, output_dir = diagnostic_paths()
    rom = rom_path.read_bytes()
    rom_start = 0x200 if len(rom) % 0x8000 == 0x200 else 0

    failed = False
    for ts_id in [15, 17, 18]:
        table_pc = snes_to_pc(0x8FE6A2) + rom_start
        entry = table_pc + ts_id * 9
        gfx_ptr = rom[entry+3] | (rom[entry+4] << 8) | (rom[entry+5] << 16)
        gfx_data = decompress_lz5(rom, snes_to_pc(gfx_ptr) + rom_start)

        # Load Kotlin output
        kotlin_file = output_dir / f"kotlin_gfx_ts{ts_id}.bin"
        try:
            kotlin_data = kotlin_file.read_bytes()
        except FileNotFoundError:
            print(f"Tileset {ts_id}: Kotlin file not found")
            failed = True
            continue

        print(f"\nTileset {ts_id}: Python={len(gfx_data)}, Kotlin={len(kotlin_data)}")

        if len(gfx_data) != len(kotlin_data):
            print("  SIZE MISMATCH!")
            failed = True

        # Compare byte by byte
        mismatches = 0
        first_mismatch = -1
        for i in range(min(len(gfx_data), len(kotlin_data))):
            if gfx_data[i] != kotlin_data[i]:
                if first_mismatch == -1:
                    first_mismatch = i
                mismatches += 1
                if mismatches <= 10:
                    print(f"  MISMATCH at byte {i}: Python=0x{gfx_data[i]:02x}, Kotlin=0x{kotlin_data[i]:02x}")

        if gfx_data == kotlin_data:
            print(f"  PERFECT MATCH ({len(gfx_data)} bytes)")
        else:
            failed = True
            print(f"  Total mismatches in common bytes: {mismatches} (first at byte {first_mismatch})")

    return int(failed)


if __name__ == "__main__":
    raise SystemExit(main())
