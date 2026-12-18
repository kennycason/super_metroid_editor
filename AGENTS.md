# Working in SMEDIT

Start with `git status --short --branch`. Check the task against the current checkout. Projects often contain work in progress. Keep unrelated edits and local ROMs, exports and caches out of source changes.

## Jump to a task

Run `python3 tools/context.py` from this checkout to list topics. With a topic it prints source locations, boundaries, documentation and focused Gradle commands. Start with `viewport`, `arrival`, `explain`, `l2`, `fx`, `save`, `export`, `cli` or `assistant`. Use `python3 tools/context.py --sections asm/reference_workspace.md` to locate a section in a long guide. The script reads [the generated ASM index](tools/asm-context.json), the matrix and a few workflow entry points. After changing a contract, regenerate its index with `./gradlew :desktopApp:generateAsmContext`. Run `python3 tools/context.py --check` after moving files or symbols.

## Find the owner of an edit

- **Number inputs** — Prefer `EditableNumberRow` and its `EditableIntRow` / `EditableHexRow` wrappers in [RoomPropertyInputs.kt](desktopApp/src/jvmMain/kotlin/com/supermetroid/editor/ui/RoomPropertyInputs.kt), with DEC/HEX/BIN switching. Use `EditableNumberField` for compact table cells and patch controls; `decimalPlaces` preserves fixed-point fractions in DEC while HEX/BIN display raw units. Reuse or adapt this shared control when adding or revisiting numeric fields; avoid new bespoke digits-only inputs. Preserve ranges, signed/sentinel values, mixed selections and commit/undo behavior. Base switching changes presentation without applying a model edit. See [the migration follow-up](docs/project/roadmap.md#number-input-migration); `RoomStateNumberInputTest` and `PatchNumberInputTest` cover the shared behavior.
- **Room or asset** — Look up the family in [the ASM matrix](docs/asm/capability_matrix.md). `AsmIntegrationContract.kt` names the authority, supported shapes, boundaries, implementation classes and evidence suites. Follow `RoomLayoutEditSession.kt` for layout sharing and scope decisions. Use [room semantics](docs/project/room_model.md) for sharing, selectors and stable identities.
- **ASM editor** — Follow `AsmWorkspace.kt` → `AsmSourceEditPage.kt` → `AsmEditorSelection.kt` → `AsmSourcePresentation.kt` → `AsmWorkspaceState.kt`. [Projection rules](docs/asm/source_presentation.md) explain the distinction between displayed and raw offsets. Start with `AsmEditorViewportTest` and `AsmSourcePresentationTest`.
- **Persistence** — Follow `Main.kt` → `EditorState.saveProjectWithSources` → `ProjectSaveCoordinator` → `ProjectFileService` → `SmEditProjectFormat`. Synchronous callers of `saveProject` share the same write lock. Check `saveForExecution` for Build and Run. [Project format](docs/project/project_format.md) distinguishes authored `asm/`, frozen `asm/base/` and generated `smedit/`. Compare pending, saved and built source explicitly.
- **Room entry and state changes** — Run `python3 tools/context.py arrival` for the incoming door, first matching selector, FX and scroll grid. Use `python3 tools/context.py states` for `RoomStateLoader` and `EditorState.installRoomState`. Keep read-only previews separate from canvas changes. `RoomDoorEditing.kt` plans connection edits. Compare observations in `RoomArrivalVerification.kt` only after matching the running ROM, physical room and built door pointer.
- **Entrance cameras and presets** — Run `python3 tools/context.py camera`. The default is inferred for added/retargeted entrances; native/custom behavior and explicit advanced overrides are retained. Freeze native evidence before applying room changes. Generated arrivals never supply evidence for each other. Keep trigger writes separate from initial scrolls. Verify both shared export and the source materializer.
- **Room connections and routes** — Run `python3 tools/context.py connections`. The browser and AI share a read-only effective door graph. Preserve native slots around elevator placeholders, reject last-good source as route evidence, and report incomplete data. Directed links do not prove gameplay reachability or reciprocal openings.
- **New rooms and JSON** — Run `python3 tools/context.py room-json`. Cloning and export share `EditorState.captureRoomSeed`. Imports create new identities. Keep version 1.x changes optional and additive.
- **AI room previews and revisions** — Run `python3 tools/context.py room-drafts`. Render the frozen layout for the selected state. Confirm failed revisions keep the original proposal and only approval affects undo history.
- **Assistant tile regions** — Run `python3 tools/context.py regions`. Preserve the difference between a library background program and embedded Layer 2. Check donor revisions, collision, BTS and undo.
- **Missing tile or record in a build** — Run `python3 tools/context.py explain` and follow [Explain this build](docs/project/explain_build.md). Look up the stable room and state before comparing the draft, saved and built values. The assistant shares these reads through `explain_tile_build` and `explain_room_build`. Door, PLM, enemy and FX indices are positions in each revision.
- **Failed placement** — Run `python3 tools/context.py allocation` and read [allocation failures](docs/rom/write_safety.md#diagnose-an-allocation-failure). Inspect the original request, alignment and bank restriction before changing capacity. Resolve links in `AsmAllocationSource.kt` from authored identities.
- **ROM writes** — Read [write safety](docs/rom/write_safety.md) and the relevant part of [data format](docs/rom/data_format.md). Desktop `RomExporter` and JVM `SmeditBuildService` share `ProjectRoomExporter`, `RomWritePlan` and `RomFreeSpaceAllocator`. Check each supported output mode for omissions. Use parser conversion helpers and keep headerless PC, file offsets and SNES addresses distinct.
- **Assistant** — Read [semantic safety](docs/ai/semantic_safety.md). Start at `SmeditToolRegistry` and `DesktopSmeditWorkspaceAccess` for inspection. Trace `SmeditMutationController` through plan, approve, undo and redo. Keep reads side-effect free and recheck stale inputs at each transition.
- **Music, generation and engine details** — Start with [sound](docs/rom/sound.md), [generation](room_model/README.md), or [the ROM index](docs/CONTEXT.md). Search headings in large guides before reading whole files. Prior reviews and roadmaps are historical leads. Verify their claims against code.

## Run a focused check

JDK 17, native compiler, CMake and initialized submodules are described in [the build guide](README.md#building-from-source). From the repository root, pick the relevant command.

```sh
./gradlew :desktopApp:jvmTest --tests '*.AsmEditorViewportTest' --tests '*.AsmSourcePresentationTest'
./gradlew :desktopApp:jvmTest --tests '*.TileBuildInspectionTest' --tests '*.RoomResourceInspectionTest' --tests '*.LayoutBuildRoundTripTest'
./gradlew :desktopApp:jvmTest --tests '*.RoomArrivalPreviewTest' --tests '*.RoomStatePreviewTest' --tests '*.DoorArrivalMonitorTest' --tests '*.RoomDoorEditingTest'
./gradlew :desktopApp:asmFastTest
./gradlew :shared:jvmTest --tests '*.ProjectRoomExporterTest' --tests '*.RomSegmentAllocationTest' --tests '*.RomFreeSpaceAllocatorTest'
./gradlew :cli:jvmTest :smedit-service:jvmTest
```

Use `SMEDIT_TEST_ROM` or `-Dsmedit.testRom=…` with a private clean, unheadered fixture for ROM checks. Read [parity setup](parity/README.md) for strict source verification. Count discovered and skipped tests in Gradle XML. Give expression-bodied JUnit coroutine tests an explicit `runBlocking<Unit>` return type.

Report what was exercised, pre-existing failures and what remains unverified. Separate parser evidence, built-byte comparisons and emulator observations.

Pull requests run [ROM-free checks](.github/workflows/checks.yml). For a private fixture run, configure `SMEDIT_TEST_ROM` locally, then run the following commands. The XML reflects only the most recent selection for each module. Use the summary before rerunning a subset. Keep logs, test outputs and fixtures local.

```sh
./gradlew --continue --rerun-tasks :shared:jvmTest :cli:jvmTest :smedit-service:jvmTest :desktopApp:jvmTest
python3 tools/test_results.py --list
```
