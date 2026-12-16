# Super Metroid Diagnostic Scripts

Python scripts for analyzing and debugging Super Metroid ROMs.
Designed for iterative development — run these to validate changes
rather than re-deriving ROM internals from scratch.

## Scripts

### `scan_state_selectors.py`
Scans ALL rooms and catalogs every state selector code encountered.
Validates entry sizes, state data pointers, and checks for codes
our Kotlin parser doesn't handle.

```bash
python3 scan_state_selectors.py <rom_path> [--verbose]
python3 scan_state_selectors.py "$SMEDIT_TEST_ROM"
```

### `compare_doors.py`
Compares door entries and PLM sets between two ROMs. Identifies
changes in DoorDef structures, orientation/cap flags, and PLM sets.

```bash
python3 compare_doors.py <vanilla_rom> <modified_rom> [room_ids...]
python3 compare_doors.py vanilla.smc edited.smc 0x92FD 0xDD58
```

### `dump_room_data.py`
Dumps detailed room data for a specific room: header, state selectors,
state data blocks, door entries with cap flag analysis, and PLM sets.

```bash
python3 dump_room_data.py <rom_path> <room_id>
python3 dump_room_data.py vanilla.smc 0x91F8   # Landing Site
python3 dump_room_data.py edited.smc 0xDD58     # Mother Brain
```

### Other diagnostics

- `scan_enemies.py <rom_path> --json` lists enemy headers.
- `check_xor_cmds.py`, `dump_tileset_table.py`, `verify_ceres_gfx.py` and `verify_ceres_lz5.py` inspect graphics and compression.
- `try_all_formats.py` and `verify_noninterleaved.py` are image experiments and require Pillow.
- `dump_and_compare.py` compares the independent [Python LZ5 decoder](../../parity/lz5_oracle.py) against `CeresGfxDumpTest`. Run that test first. Kotlin and Python use `shared/build/test-output` by default.

The seven graphics utilities take a positional ROM path or use `SMEDIT_TEST_ROM`.
Use `--output-dir` to select a different comparison or image directory. The
room tools use the editor's `room_mapping_complete.json` and the shared Python
reader in `room_state.py`. The native pointer spans three bytes. Tileset and
music start at offsets 3, 4 and 5.

From the repository root, with Python 3.9 or later, run the synthetic checks
without a ROM or compare the tools using a configured local fixture.

```sh
python3 -m unittest discover -s docs/code
python3 docs/code/dump_room_data.py "$SMEDIT_TEST_ROM" 0x91F8
./gradlew :shared:jvmTest --tests '*.CeresGfxDumpTest'
python3 docs/code/dump_and_compare.py
```

## Key References

- `~/code/sm/` — snesrev Super Metroid C decompilation
- `~/code/sm/src/sm_8f.c` — Room state selector dispatch
- `~/code/sm/src/sm_82.c` — Door transition engine, SpawnDoorClosingPLM
- `~/code/sm/src/ida_types.h` — DoorDef, RoomState structures
- `~/code/sm/assets/restool.py` — Binary ROM parser (room/state format)
- `~/code/sm/assets/names.txt` — Function/symbol addresses
- `~/code/MapRandomizer/` — Rust-based SM randomizer (room reconnection)
