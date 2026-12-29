# <img src="AppIcon.png" width="64" alt="SMEDIT icon" /> Super Metroid Editor (SMEDIT)

The MS Paint of Super Metroid ROM hacking. A native cross-platform desktop editor built with Kotlin/Compose.

Work visually, write ASM, or move between both. Two-way data sync connects the code
and visual editors, with direct navigation between them. Build and playtest the same
project without leaving the app.

<img src="screenshots/smedit_spike_olympics_dark_theme_and_emulator.png" width="100%" alt="SMEDIT room editor with an embedded emulator running the edited room" />

[Download](#download) · [Features](#features) · [Screenshots](#screenshots) · [Build from source](#building-from-source) · [Documentation](#documentation)

## Download

Get the latest release from [GitHub Releases](https://github.com/kennycason/super_metroid_editor/releases):
macOS (`.dmg`), Windows (`.msi`), or Linux (`.deb`). Releases include the Java runtime and Asar assembler.

## Getting Started

Bring your own Super Metroid ROM; no ROM is bundled.

1. Choose **NEW** to create a named project from your ROM, or **OPEN** an existing `.smedit` project.
2. Edit, then press **Run** to build and playtest. **EMU** shows or hides the emulator; **HEX** opens live memory inspection.
3. Save your project and export a ROM or IPS patch to share your changes. Your base ROM stays unchanged.

Click **?** next to Settings to open **SMEDIT Help**. Keep the resizable window beside the
editor while you work. Search the topics on the left or follow the links at the end of a
guide. In a narrow window, click **Topics** to see the list.

For a first exercise, choose **Getting started → Your first platform**.

1. Open **Landing Site** in **Rooms**. Click **Select** (the dashed square) and drag across two adjacent floor tiles on the flat ground just right of center.
2. Click **Paint** (the brush). Move four tiles above the floor and click once. If prompted, choose **Edit shared layout**. Click beside the first pair to make a four-tile ledge, then click **Select** to finish.
3. Drag over the ledge, right-click the selection and choose **Save Selection as Pattern…**. Name the pattern and click **Save**. Select it in **Rooms → Patterns** to paint another ledge in one click.

A room state is one version of a room. Rooms with one state skip the layout prompt.
Keep the layout shared for most floors, walls and platforms. **Make unique…** gives the
current state its own copy of the whole layout, useful for a wall that appears only during the escape.

See [room shortcuts](docs/project/room_model.md#room-selection-and-paste),
[map images](docs/rom/minimap.md#export-a-map-image), [project setup](docs/project/project_format.md#project-root-and-opening-workflow) and
[ROM compatibility](docs/project/project_format.md#rom-compatibility-is-separate) for details.

<details>
<summary>Emulator controls</summary>

Focus the emulator for keyboard input, or use an SDL-compatible controller.

- **Keyboard:** arrows for D-pad; Z/X/A/S for B/A/Y/X; Q/W for L/R; Enter for Start; Shift or Tab for Select.
- **Controller save state:** R + Y + Select.
- **Controller load state:** L + Y + Select.
- **Controller change save slot:** L + R + Y + D-pad Up/Down.

</details>

## Features

- **Rooms & States** — Paint layouts, place items and enemies, edit conditional room states, create or clone rooms, and connect doors.
- **Room Generation** — Generate themed layouts and mazes, or remix existing rooms.
- **Tiles & FX** — Edit tile pixels, slopes and BTS properties, save reusable patterns, and configure water, lava, fog, and other room effects.
- **Sprites & Animations** — Edit Samus, enemies, bosses, projectiles, and title/intro/ending artwork with live previews.
- **Community Sprites** — Browse bundled SMEDIT sheets and the MapRandoSprites catalog, preview animations, and use the sprites in your project. Export the loaded ROM's Samus as a compatible PNG.
- **Minimap Editor** — Paint pause maps, position rooms, edit station reveal data, and export pause maps or room artwork as PNGs.
- **Patches & Tuning** — Manage IPS patches and tune Samus physics, enemy/boss stats, drops, vulnerabilities, beam damage, and more.
- **ASM Workspace** — Annotated disassembly, code completion, definitions and usages, split views, custom modules, an instruction library, and integrated Asar builds.
- **Emulator & Hex Editor** — Play with controller support and save states; inspect and edit live game memory with named bookmarks.
- **Sound & Text** — Browse and preview SPC music and edit in-game text.
- **AI Assistant (Beta)** — Inspect project, room and ASM context through OpenAI. Review each edit or enable [Auto](docs/ai/README.md#auto) for multi-step tasks. Both modes support AI Undo/Redo.
- **Projects & Export** — Non-destructive `.smedit` projects, Undo/Redo, validation, and ROM or IPS export.

## Screenshots

### Room Editing & Image Export

<p>
  <img src="screenshots/smedit_spike_olympics_landing_site.png" width="49%" alt="Painting a custom Landing Site room" />
  <img src="screenshots/smedit_spike_olympics_landing_site_with_meta.png" width="49%" alt="The same room with block-type and object overlays" />
</p>
<p>
  <img src="screenshots/Landing_Site.png" width="49%" alt="Exported Landing Site room image" />
  <img src="screenshots/Landing_Site_With_Meta.png" width="49%" alt="Exported room image with metadata overlays" />
</p>

### Emulator & Live Hex Editor

<p>
  <img src="screenshots/smedit_emulator_hex_editor.png" width="66%" alt="Room editing, live memory editing, and emulator playtesting together" />
  <img src="screenshots/smedit_hex_editor.png" width="32%" alt="Live hex editor with game-state, energy, inventory, and position bookmarks" />
</p>

### Community Sprites

SMEDIT bundles Santa Samus by Luke Vinze and DOOMGirl by Khaotik Neutral. Find them at the top of Community Sprites.

Prime Series Samus by Mattroid and Kirby by Wandering Spider, from the community catalog.

<p>
  <img src="screenshots/smedit_sprites_samus_community_prime.png" width="49%" alt="Prime Series Samus sprite gallery with artist credits and project selection" />
  <img src="screenshots/smedit_sprites_samus_community_kirby.png" width="49%" alt="Kirby community sprite sheet in the Samus catalog" />
</p>

### Tiles, Pixels & Slopes

<p>
  <img src="screenshots/smedit_tile_editor.png" width="54%" alt="Room tileset and metatile editor" />
  <img src="screenshots/smedit_tile_pixel_editor.png" width="44%" alt="Painting individual tile pixels" />
</p>
<p>
  <img src="screenshots/smedit_slopes_01.png" width="49%" alt="Room slope editing" />
  <img src="screenshots/smedit_slopes_02.png" width="49%" alt="Slope shapes and block properties" />
</p>

### Sprites & Artwork

<p>
  <img src="screenshots/smedit_phantoon_sprite_editor.png" width="49%" alt="Phantoon sprite composition and animation preview" />
  <img src="screenshots/smedit_phantoon_sprite_editor_edited.png" width="49%" alt="Editing Phantoon sprite artwork" />
</p>
<p>
  <img src="screenshots/smedit_phantoon_edited_01.png" width="49%" alt="Custom Phantoon artwork in-game" />
  <img src="screenshots/smedit_phantoon_edited_03.png" width="49%" alt="Another in-game view of edited Phantoon sprites" />
</p>
<p>
  <img src="screenshots/smedit_sprites_g4_edit.png" width="49%" alt="Golden Four statue pixel editing with an assembled preview" />
  <img src="screenshots/smedit_sprites_title_screen_edit.png" width="49%" alt="Title-screen artwork editing with a live composition preview" />
</p>

### Minimap

<p>
  <img src="screenshots/smedit_minimap.png" width="49%" alt="Pause-map editor" />
  <img src="screenshots/smedit_minimap_kentroid.png" width="49%" alt="Custom Kentroid pause map" />
</p>


### ASM ↔ Visual Editor

<img src="screenshots/smedit_asm_enemy_vulnerabilities.png" width="100%" alt="Editable enemy vulnerability ASM with project modules and links back to visual editors" />

<p>
  <img src="screenshots/smedit_asm_plm_data.png" width="49%" alt="Named room object and item data in editable ASM" />
  <img src="screenshots/smedit_asm_auto_complete.png" width="49%" alt="ASM code completion offering matching symbols" />
</p>

### Layer 3 FX

<p>
  <img src="screenshots/smedit_layer3_fx_fog.png" width="49%" alt="Room fog effects" />
  <img src="screenshots/smedit_layer3_fx_water.png" width="49%" alt="Room water effects" />
</p>


### Patches & Tuning

<p>
  <img src="screenshots/smedit_patches_samus_physics.png" width="49%" alt="Samus physics tuning" />
  <img src="screenshots/smedit_patches_enemy_drop_rate.png" width="49%" alt="Enemy drop-rate editing" />
</p>
<p>
  <img src="screenshots/smedit_enemy_vulnerability.png" width="49%" alt="Enemy weapon-vulnerability editor with shared-table highlighting and ASM links" />
  <img src="screenshots/smedit_patches_boss_stats.png" width="49%" alt="Boss HP and contact-damage editing" />
</p>
<p>
  <img src="screenshots/smedit_patches_beams.png" width="49%" alt="Beam damage tuning" />
</p>

### Sound

<img src="screenshots/smedit_sound_editor.png" width="100%" alt="Music track browser, piano roll, and sound export controls" />

<p>
  <img src="screenshots/smedit_sound_note_editor.png" width="49%" alt="Note sound editor with piano audition, envelope knobs, and tuning controls" />
  <img src="screenshots/smedit_sound_sample_editor.png" width="49%" alt="Sample workbench with waveform generation, trimming, loop editing, and crossfade controls" />
</p>
<p>
  <img src="screenshots/smedit_sound_event_editor.png" width="49%" alt="Expression event timeline and editor for timed sound changes" />
  <img src="screenshots/smedit_sound_effect_editor.png" width="49%" alt="Sound effect browser with native audition and editable program steps" />
</p>

## Building from Source

Requires JDK 17, Git, CMake, and a C++ compiler (Xcode Command Line Tools on macOS,
`g++` on Linux, or MinGW on Windows). Gradle builds the native audio and emulator libraries.

For a Windows build, install `make`, `mingw-w64-x86_64-gcc`, `mingw-w64-x86_64-zlib` and
`mingw-w64-x86_64-winpthreads` in MSYS2 MINGW64. The build links zlib and winpthreads
into the Snes9x core so the installed editor can run without MSYS2.

```bash
git clone --recurse-submodules https://github.com/kennycason/super_metroid_editor.git
cd super_metroid_editor

# Run the editor
./gradlew :desktopApp:run

# Run tests
./gradlew :shared:jvmTest :desktopApp:jvmTest

# Verify packaged native audio without a ROM fixture
./gradlew :shared:spcRuntimeSmokeTest

# Package for your platform
./gradlew :desktopApp:packageDistributionForCurrentOS
```

Already cloned? Sync the dependency URLs before fetching the native sources:

```bash
git submodule sync --recursive
git submodule update --init --recursive
```

### Snes9x Debugger Fork

SMEDIT builds the exact `tools/snes9x` submodule commit from the
[`kennycason/snes9x` `smedit-debugger` branch](https://github.com/kennycason/snes9x/tree/smedit-debugger),
not a stock Snes9x checkout. The versioned CPU-debugger ABI used for stepping,
breakpoints, watches, and data watchpoints lives in that fork. CI and releases
build only the commit pinned by this repository.

The submodule is a separate Git repository. Running `git add -A` or committing
in the SMEDIT root does **not** include uncommitted files inside `tools/snes9x`.
Native debugger changes must be committed and pushed first, followed by a
second parent-repository commit that advances the submodule pointer:

```bash
cd tools/snes9x
git status
git add <changed-native-files>
git commit -m "Describe the debugger change"
git push origin smedit-debugger

cd ../..
git add tools/snes9x
git commit -m "Update Snes9x debugger core"
git push
```

Before advancing the pointer, build the native core and run its real-core
debugger test against an explicit ROM fixture:

```bash
./gradlew --no-daemon :buildLibretroCore
SMEDIT_TEST_ROM="$PWD/path/to/test-rom.smc" \
  ./gradlew --no-daemon :desktopApp:jvmTest \
  --tests com.supermetroid.editor.emulator.LibretroCpuDebuggerTest --rerun
```

Finally, `git -C tools/snes9x status --short` should be empty and
`git submodule status tools/snes9x` should show the newly pushed commit without
a leading `+` or `-`. Keep the fork's `upstream` remote pointed at
`libretro/snes9x`; upstream updates should be deliberately rebased or merged
into `smedit-debugger`, retested, and then pinned by SMEDIT.

Source-backed regression tests use private ROM fixtures. See the [parity setup](parity/README.md)
and [validation matrix](docs/validation/README.md) for setup, focused checks, and reports.

## Documentation

- [ASM workflow guide](docs/asm/reference_workspace.md) and [example ASM modules](examples/asm/README.md).
- [Project files, folder layout, and ROM compatibility](docs/project/project_format.md).
- [CLI and headless patch building](CLI.md).
- [Learned room-generation workflow](room_model/README.md).
- [ROM write safety](docs/rom/write_safety.md).
- [AI Assistant Beta setup, privacy, supported tools, and limits](docs/ai/README.md).
- [Development roadmap](docs/project/roadmap.md) and [open issues](https://github.com/kennycason/super_metroid_editor/issues).

### Possible future room formats

- [ ] Import and export rooms in SMR format.
- [ ] Import and export rooms in SMART format.

## Contributing

Pull requests welcome. Run `./gradlew :shared:jvmTest :desktopApp:jvmTest` before submitting.

## License

Original SMEDIT code and documentation are licensed under the
[Apache License 2.0](LICENSE), Copyright 2025-2026 Kenny Cason and Lucas
"Luke" Vinze. Third-party tools, patches, compatibility schemas, community
artwork, and Nintendo material are not relicensed under Apache-2.0; review
[the third-party notices](THIRD_PARTY_NOTICES.md) before redistribution or
commercial use. In particular, the embedded Snes9x core has a separate
non-commercial license.

## Special Thanks

This project would not be possible without the incredible Super Metroid ROM hacking community and the resources they've built over the years.

SMEDIT was developed with help from AI coding tools.

### Documentation & Research

- **[Metroid Construction Wiki](https://wiki.metroidconstruction.com/)** — the central hub for Super Metroid ROM hacking knowledge
- **[Patrick Johnston's Annotated Disassembly](https://patrickjohnston.org/bank/)** — per-bank disassembly with full annotations, critical for understanding door systems, PLM sets, and boss AI
- **[Kejardon's SM Documentation](https://patrickjohnston.org/ASM/ROM%20data/Super%20Metroid/Kejardon's%20docs/)** — authoritative sources for room headers, state data, and PLM structures
- **[SNESLab Wiki](https://sneslab.net/wiki/Graphics_Format)** — SNES graphics format reference
- **[snes.nesdev.org](https://snes.nesdev.org/wiki/Tiles)** — SNES tile system documentation
- **[65816 Opcodes](https://github.com/undisbeliever/snesdev-notes/blob/master/pages/65816-opcodes.md)** (undisbeliever, with contributions by InsaneFirebat) — CC BY-SA 4.0 instruction reference used to validate SMEDIT's embedded ASM Library
- **[W65C816S documentation](https://www.westerndesigncenter.com/wdc/documentation/w65c816s.pdf)** (Western Design Center) — authoritative processor reference linked by the ASM Library

### Projects & Tools

- **[SMILE Editor](https://wiki.metroidconstruction.com/doku.php?id=sm:editor_utility_guides:smile2.5)** — the original Super Metroid level editor that powered 15+ years of community hacks and served as the architectural reference for binary ROM patching
- **[MapRandomizer](https://github.com/blkerby/MapRandomizer)** (maddo, kyleb) — door handling, room geometry, and ASM patch references
- **[MapRandoSprites](https://github.com/blkerby/MapRandoSprites)** and its artists — community sprite catalog and artwork
- **[SpriteSomething](https://github.com/Artheau/SpriteSomething)** — community sprite-sheet and animation schemas
- **[Super Metroid Decompilation](https://github.com/snesrev/sm)** (snesrev) — full C reimplementation with struct definitions and per-bank implementations
- **[SM-SPC](https://github.com/PJBoy/SM-SPC)** (PJBoy) — fully symbolic, assemblable source code for Super Metroid's SPC audio engine
- **[SM Mod 3.0.80](https://metroidconstruction.com/SMMM/)** — community reference for species IDs and PLM editing conventions
- **[Asar](https://github.com/RPGHacker/asar)** (Alcaro, RPG Hacker, and contributors) — GPLv3 assembler and syntax documentation used by the Super Metroid source workspace; release packages include a native build of pinned version 1.81
- **[Super Metroid disassembly](https://github.com/InsaneFirebat/sm_disassembly)** (InsaneFirebat and contributors) — pinned annotated source used by the ASM reference and project build workspace

### Bundled Patches

Many built-in patches are sourced from or inspired by community work:

- Respin (Kejardon, P.JBoy)
- Fast Doors (NobodyNada)
- Momentum Conservation (Scyzer, Nodever2, OmegaDragnet7)
- Hyper Beam Item (SMEDIT; placeable native Hyper Beam pickup with no custom inventory bit)
- Vanilla Bugfixes (total, PJBoy, strotlog, ouiche, Maddo, NobodyNada, Stag Shot)
- Skip Intro / New Game (theonlydude - RandomMetroidSolver, maddo)

### Embedded Libraries

- **[snes9x](https://github.com/snes9xgit/snes9x/)** — SNES emulator by Gary Henderson, Jeremy Koot, and many others, loaded via libretro
- **[snes_spc](http://www.slack.net/~ant/libs/audio.html#snes_spc)** (Shay Green / blargg) — cycle-accurate SPC700 APU emulator for music playback
- **Jamepad** — SDL2-based gamepad support for controller input
- **JNA** — Java Native Access for loading native libraries in-process
