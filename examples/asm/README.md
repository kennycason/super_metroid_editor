# SMEDIT ASM module examples

These examples are Super Metroid source modules in SMEDIT's **ASM > Library > ASM Modules**.

| Example | What it demonstrates |
| --- | --- |
| [`simple_hud_mod.asm`](simple_hud_mod.asm) | A minimal fixed-location `org` override that draws a missile watermark in unused HUD tiles. |
| [`high_jump_without_boots.asm`](high_jump_without_boots.asm) | A symbolic data-table override that gives ordinary jumps the vanilla Hi-Jump velocities. |
| [`objectives_pause_screen.asm`](objectives_pause_screen.asm) | A complete third pause page with hooks, an extended state machine, runtime tilemap/DMA work, live boss-state reads, and Super Metroid's native pause font. |
| [`metroid_queen_render_probe.asm`](metroid_queen_render_probe.asm) | The placeable Metroid Queen enemy and its two sound programs. |

New Project ASM workspaces include `objectives_pause_screen.asm` in their Modules
list as a disabled starter reference. It changes no bytes until explicitly enabled;
the source remains available for reading, copying, and modification.

## Trying an example

1. Open a ROM-backed SMEDIT project and enable **Project ASM**.
2. Open an example under **Library > ASM Modules** and select **Add to Project**. New project
   copies start disabled. **Added to Project** indicates that the project already has the module.
   You can also choose an example from **Source > Custom ASM > + Module**.
3. Find the copy under **Source > Custom ASM**, enable it, and choose **Build** or launch **EMU**.
4. Use the module's sidebar **ON/OFF** toggle to test the same project without it.
   Use the editor gear to change its filename or description.

Choose **+ Module** or **Import .asm** under **Library > ASM Modules** to add local source.
Edit modules in the ASM editor and click **Save**. Saving a bundled example creates a local
version for that entry. **Assemble** checks the current module and its includes with available
ROM symbols, macros, and RAM labels on a temporary ROM image. Problems and Build Output
show Asar's results for the module. The project build checks the enabled modules together.

The module gear has **Clone** to copy the current source into Project ASM or the library
and **Export .asm** to share the source. Include any files referenced by `incsrc` or `incbin`
in the paths the module expects.

The in-app AI can inspect bundled, saved, and project modules. Its module copies and edits
use the same approval and undo controls as other AI mutations. Project-source edits appear
in the ASM draft for review and saving.

The examples target the pinned
[InsaneFirebat Super Metroid disassembly](https://github.com/InsaneFirebat/sm_disassembly)
used by SMEDIT. No ROM or extracted binary asset is included here. See the
[ASM workflow contract](../../docs/asm/reference_workspace.md) for workspace setup, source
authority, module ordering, and the compile-then-patch build pipeline.

## Compatibility notes

- Modules are assembled in their displayed project order. Two modules cannot safely own the
  same hook, table, or free-space range unless they were explicitly designed to cooperate.
- `objectives_pause_screen.asm` hooks vanilla pause-menu routines and uses `$82:F836..FAC2` for
  code/tables. Its placement intentionally follows SMEDIT's bundled Spider Ball range at
  `$82:F7C0..F835`. Text uses Super Metroid's existing pause-menu A-Z tiles `$30..$49`, so the
  module adds no font graphics and does not replace shared Equipment-screen tiles.
- The Queen claims enemy ID `$F7D3` and sound slots `2:80` and `3:30`. The library file stores
  both sound programs in its `SMEDIT sound effect` comments. They are assembled only when
  the module is enabled. A project using either slot for a different program gets a build error.
- Runnable copies also live in `projects/Super Metroid ASM Sandbox/asm/modules/`.
