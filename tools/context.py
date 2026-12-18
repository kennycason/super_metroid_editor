#!/usr/bin/env python3
"""Read-only navigation for SMEDIT source, docs and tests. Run from a checkout, e.g. python3 tools/context.py l2."""
import argparse
import json
import re
import subprocess
import sys
from collections import defaultdict
from pathlib import Path
from urllib.parse import unquote

# Handwritten additions describe only the seams outside the checked ASM registry.
# Each path is resolved against tracked filenames. The text after @ is a literal anchor.
EXTRA = {
    "connections": (
        "Capture current directed door links without changing the workspace. Missing source never proves disconnection or playability.",
        "RoomConnections.kt@class RoomConnectionGraph|RoomConnectionSnapshot.kt@fun EditorState.captureRoomConnections|"
        "RoomsTabSidebar.kt@fun RoomsTabSidebar|RoomsSidebarState.kt@class RoomsSidebarState|"
        "RoomConnectionsPanel.kt@fun RoomRoutingTab|RoomConnectionsPanel.kt@fun RoomConnectionsPanel|"
        "SmeditRoomConnections.kt@fun RoomConnectionGraph.describeRoomConnections|"
        'SmeditToolRegistry.kt@name = "inspect_room_connections"|DesktopSmeditWorkspaceAccess.kt@override fun roomConnections',
        "docs/project/room_connections.md docs/ai/semantic_safety.md",
        "RoomConnectionsTest RoomConnectionSnapshotTest RoomConnectionsPanelTest RoomSidebarTabsTest RoomsSidebarStateTest AppLayoutSettingsTest SmeditToolRegistryTest AsmDoorSourceTest RoomListViewTest"),
    "asm-editor": (
        "A wheel gesture moves the viewport. Keep document selection in full source coordinates.",
        "AsmSourceEditPage.kt@class AsmSourcePageIndex|AsmWorkspace.kt@val pageKey = AsmEditPageKey|"
        "AsmTextEditing.kt@fun asmApplyTabIndentation|AsmEditorSelection.kt@class AsmEditorSelection|AsmSourcePresentation.kt@fun sourceValue|AsmWorkspaceState.kt@fun updateSourceEditChange|AsmDocumentFind.kt",
        "docs/asm/source_presentation.md", "AsmEditorViewportTest AsmSourceEditPageTest AsmSourcePresentationTest AsmDocumentFindTest"),
    "save": (
        "Coordinate draft persistence, project revision and export ordering. Check synchronous and suspended callers.",
        "Main.kt@fun buildAsmProject|EditorState.kt@fun saveProjectWithSources|ProjectSaveCoordinator.kt@fun saveProjectWithSources|"
        "ProjectSaveCoordinator.kt@fun saveProject(|ProjectSaveCoordinator.kt@fun saveProjectAsync|ProjectSaveCoordinator.kt@fun saveForExecution|"
        "AsmWorkspaceState.kt@fun saveAllSources|ProjectFileService.kt@fun saveSerializedProject|ProjectLifecycle.kt@fun verify",
        "docs/project/project_format.md", "ProjectFileServiceTest ProjectSaveHydrationTest ProjectLifecycleTest"),
    "format": (
        "Keep read, explicit normalization and new object defaults distinct. Verify two previews of identical bytes.",
        "EditState.kt@data class SmEditProject(|SmEditProjectFormat.kt@fun decode|ProjectFormatTool.kt@fun planProjectNormalization",
        "docs/project/project_format.md", "SmEditProjectFormatTest ProjectFormatToolTest"),
    "room-json": (
        "Exchange one effective state. Verify dependencies and placement before inserting a new project room.",
        "RoomListView.kt@fun NewRoomDialog|RoomJson.kt@object RoomJson|RoomExport.kt@data class RoomExportData|"
        "RoomJson.kt@fun EditorState.exportSelectedRoom|RoomJson.kt@fun EditorState.importSeed|"
        "RoomCreation.kt@fun EditorState.captureRoomSeed|RoomCreation.kt@fun EditorState.createProjectRoom|"
        "EditorState.kt@fun createNewRoomWorkspace|ProjectNewRoomMaterializer.kt@fun materialize(",
        "docs/project/room_model.md", "RoomJsonTest NewRoomCreationTest RoomExportTest"),
    "regions": (
        "Inspect a donor state, choose embedded layers or a library background, then check the approval and replay paths.",
        "SmeditToolRegistry.kt@fun roomRegionsSchema|DesktopSmeditWorkspaceAccess.kt@fun roomTileContext|"
        "RoomTileRegions.kt@class RoomTileRegions|RoomTileRegions.kt@fun EditorState.checkRegionSources|"
        "SmeditMutationController.kt@fun planRoomTiles|RoomCreation.kt@fun EditorState.suggestRoomPosition|"
        "RoomLayoutEditSession.kt@fun effectiveVisualLevelData|SmeditMutationController.kt@fun replaceRoomContent",
        "docs/ai/semantic_safety.md docs/project/room_model.md",
        "SmeditMutationControllerTest DesktopSmeditWorkspaceAccessTest SmeditToolRegistryTest"),
    "room-drafts": (
        "Trace a live proposal into the preview, then revise it without publishing changes or consuming undo history.",
        "RoomDraftAccess.kt@interface RoomDraftAccess|SmeditMutationController.kt@fun checkRoomDraft|"
        "SmeditMutationController.kt@override fun roomDraft|AiRoomDraft.kt@class DraftChanges|"
        "AiRoomDraft.kt@class AiRoomDraft|AiRoomPreview.kt@fun AiRoomPreview|"
        "AiRoomPreview.kt@class DraftViewport|DraftSelection.kt@class DraftSelection|"
        "AiWorkspace.kt@fun attachSelection|AiWorkspace.kt@fun requestRoomChanges|RoomRevisionTurn.kt@class RoomRevisionTurn|"
        "SmeditToolRegistry.kt@fun draftRegionsTool|RoomTileRegions.kt@class RoomTileRegions|"
        "SmeditMutationController.kt@override fun reviseRoom|SmeditMutationController.kt@fun reviseDraftRegions|"
        "AiWorkspace.kt@candidate.publish()|"
        "SmeditMutationController.kt@override fun approve",
        "docs/ai/README.md docs/ai/semantic_safety.md",
        "AiRoomDraftTest AiWorkspaceMutationTest SmeditMutationControllerTest"),
    "camera": (
        "Resolve current entrance intent after room resources. Keep later trigger effects separate from the initial grid and preserve custom ASM ownership.",
        "RoomCameraEditing.kt@fun EditorState.previewDoorCamera|RoomCameraControls.kt@fun RoomCameraSection|"
        "shared/src/commonMain/kotlin/com/supermetroid/editor/rom/RoomCamera.kt@fun inferDoorCameraSetup|"
        "shared/src/commonMain/kotlin/com/supermetroid/editor/rom/RoomCamera.kt@fun resolveRoomCamera|"
        "ProjectCameraExporter.kt@class ProjectCameraExporter|ProjectRoomExporter.kt@ProjectCameraExporter(|"
        "AsmDoorStructure.kt@val policies =|AsmSourceRoomMaterializer.kt@val generatedCamera|"
        "RoomArrivalPreview.kt@fun RoomBuildInspection.initialCameraGrid",
        "docs/project/camera_automation_plan.md",
        "RoomCameraTest ProjectCameraExporterTest RoomCameraEditingTest AsmDoorSourceTest RoomCameraRuntimeTest"),
    "arrival": (
        "Select an incoming door, evaluate the first matching state and trace its FX, background and scrolls. Keep unknown runtime effects explicit.",
        "RoomDoorsSection.kt@fun RoomDoorsSection|RoomPropertiesPanel.kt@RoomStateSimulatorDialog(|RoomStateConditionUi.kt@fun RoomStateSimulatorDialog|"
        "IncomingDoorConditionOptions.kt@fun EditorState.roomEntrances|RoomStateConditionSimulator.kt@fun ProjectRoomStateCondition.matches|"
        "RoomArrivalPreview.kt@fun RoomBuildInspection.arrivalPreview|RoomStateLoader.kt@object RoomStateLoader|"
        "DoorAsmUtils.kt@fun analyzeDoorScrollAsm|RoomArrivalVerification.kt@fun RoomBuildInspection.compareArrival|"
        "FollowLiveRoom.kt@fun FollowLiveRoom|RoomBuildEvidence.kt@fun liveSelection|DoorArrivalMonitor.kt@fun selectorInputs|"
        "LibretroBackend.kt@private fun captureStep|DoorArrivalMonitor.kt@class DoorArrivalMonitor|DoorArrivalMonitor.kt@fun LibretroCore.beginDoorTransition",
        "docs/project/explain_build.md docs/project/room_model.md",
        "RoomArrivalPreviewTest RoomStatePreviewTest ScrollRuntimeDiagnosticsTest DoorArrivalMonitorTest DoorArrivalRuntimeTest"),
    "explain-build": (
        "Compare a tile or ordered row across working, saved and last built data. Distinguish stream addresses from record addresses.",
        "RoomPropertiesPanel.kt@ExplainRoomBuild(|ExplainRoomBuild.kt@fun ExplainRoomBuild|RoomBuildInspection.kt@class RoomBuildInspection|"
        "RoomLayoutEditSession.kt@fun effectiveVisualLevelData|AsmRoomLayoutSource.kt@fun fieldLine|"
        "ProjectSaveCoordinator.kt@private fun finishBuild|RoomBuildEvidence.kt@class RoomBuildEvidence|"
        "RoomResourceInspection.kt@fun RoomBuildInspection.explainResource|"
        'SmeditToolRegistry.kt@name = "explain_tile_build"|DesktopSmeditWorkspaceAccess.kt@override fun explainTileBuild|'
        'SmeditToolRegistry.kt@name = "explain_room_build"|DesktopSmeditWorkspaceAccess.kt@override fun explainRoomBuild',
        "docs/project/explain_build.md docs/ai/semantic_safety.md",
        "TileBuildInspectionTest RoomResourceInspectionTest RoomRuntimeInspectorTest LayoutBuildRoundTripTest AsmPreparedBuildDiskCacheTest"),
    "allocation": (
        "Check the request owner, bank restriction and aligned contiguous space. Keep failed reservations distinct from published writes.",
        "RomSegmentAllocation.kt@data class RomSegmentFailure|RomSegmentAllocation.kt@fun failure(request|"
        "RomFreeSpaceAllocator.kt@private fun reserveInBank|RomExporter.kt@data class RomSpaceBuildSnapshot|"
        "ProjectSaveCoordinator.kt@fun buildRomPreview|AsmRomPreview.kt@fun blockedBanks|AsmRomSpacePlanner.kt@fun AsmRomSpacePlannerCanvas|"
        "AsmAllocationSource.kt@fun allocationSources|AsmWorkspaceState.kt@fun openAllocationSource",
        "docs/rom/write_safety.md",
        "RomSegmentAllocationTest RomFreeSpaceAllocatorTest ProjectRoomExporterTest AsmRomPreviewTest AsmAllocationSourceTest ProjectFileServiceTest"),
    "export": (
        "Check project/base identity, target support, byte ownership, allocations, postflight and final file paths.",
        "ProjectFileService.kt@fun prepareBuildBase|RomExporter.kt@fun verifyExportedRom|StagedOutputs.kt@fun publish|"
        "SmeditBuildService.kt@fun applyRequest|ProjectRoomExporter.kt@fun exportRooms|RomWritePlan.kt@class RomWritePlan(|"
        "RomFreeSpaceAllocator.kt@fun reserveOrThrow|RomValidator.kt@fun validate",
        "docs/rom/write_safety.md docs/project/rom_write_safety_test_notes.md",
        "RomWritePlanTest RomFreeSpaceAllocatorTest ProjectRoomExporterTest SmeditBuildServiceTest RomWritePlanIntegrationTest"),
    "cli": (
        "CLI and HTTP share the JVM service. Check both serializers and schema metadata.",
        "CliMain.kt@fun cmdBuild|StagedOutputs.kt@class StagedOutputs|SmeditServiceMain.kt@fun serviceMetadata|SmeditBuildService.kt@fun addUnsupportedProjectWarnings|"
        "SmeditPatchCatalog.kt@fun support|smedit-service-app/src/App.tsx@const patchOptions|smedit-service-app/src/patchOptions.ts",
        "CLI.md smedit-service/README.md", "CliOutputsTest ProjectFormatToolTest SmeditBuildServiceTest SmeditServiceTest"),
    "assistant": (
        "Trace definition, effective read, staged mutation, approval, undo and redo. Exercise stale revisions.",
        "SmeditToolRegistry.kt@class SmeditToolRegistry|DesktopSmeditWorkspaceAccess.kt@fun searchDocs|SmeditDocumentation.kt@fun search|"
        "RoomTileEditArguments.kt@fun parseRoomTileEdits|SmeditMutationController.kt@override fun plan(|SmeditMutationController.kt@override fun approve|"
        "AiWorkspace.kt@fun executeToolCall|RoomRevisionTurn.kt@class RoomRevisionTurn|AiRoomPreview.kt@fun AiRoomPreview|OpenAiProvider.kt@fun responsePayload",
        "docs/ai/README.md docs/ai/semantic_safety.md",
        "SmeditToolRegistryTest DesktopSmeditWorkspaceAccessTest SmeditMutationControllerTest AiRoomDraftTest AiWorkspaceMutationTest OpenAiProviderTest"),
    "validation": (
        "Compare effective project data, compiled output and fixture evidence. Missing fixtures can skip tests.",
        "RomValidator.kt@fun validate|RoomRuntimeInspector.kt@fun buildRoomRuntimeSnapshot|"
        "DesktopSmeditWorkspaceAccess.kt@val expectedStateIds = room.states|TestRomHelper.kt@fun requireRomBytes|shared/build.gradle.kts@parityTest",
        "docs/validation/README.md parity/README.md", "RomValidatorTest RoomRuntimeInspectorTest TestFixtureContractTest"),
    "generator": (
        "Preserve current room identity, state, layout and protected fixtures across preview and apply.",
        "RoomTrainingExporter.kt@fun exportRoom|room_model/src/smedit_room_model/data.py@def load_and_split_rooms|"
        "room_model/src/smedit_room_model/generate.py@def candidate_score|LearnedRoomProposal.kt@fun prepare|"
        "EditorState.kt@fun applyLearnedRoomProposal", "room_model/README.md docs/project/creative_room_generation_plan.md",
        "LearnedRoomProposalTest EditorStateTest"),
    "room-layouts": (
        "Check shared and private states. Embedded L2 follows allocated BTS. Library BG uses a separate program.",
        "LevelDataLayout.kt@fun embeddedLayer2StartOffset|EditorState.kt@fun setEmbeddedBackgroundEnabled|"
        "LibraryBackgroundPickerDialog.kt@fun libraryBackgroundOptions|ProjectRoomExporter.kt@fun applySourceLayouts|"
        "ProjectRoomExporter.kt@fun applyLibraryBackgroundEdits", "docs/project/layer2_editing_test_notes.md docs/project/room_model.md",
        "MapCanvasLayerTest EmbeddedLayer2Test LibraryBackgroundEditingTest NewRoomCreationTest ProjectRoomExporterTest"),
    "room-records": (
        "Compare typed project conditions with readable runtime selectors and preserve the default state.",
        "ProjectRoomStates.kt|RoomStateInspection.kt|RoomStateLoader.kt@object RoomStateLoader|"
        "EditorState.kt@private fun installRoomState|RoomRuntimeInspector.kt@fun buildRoomRuntimeSnapshot",
        "docs/project/room_model.md docs/rom/data_format.md", "ProjectRoomStatesTest RoomStateInspectionTest RoomStatePreviewTest RoomRuntimeInspectorTest"),
    "doors-arrivals-saves": (
        "Distinguish the eight save slots from mixed load-station records and preserve intentional one-way topology.",
        "RoomDoorEditing.kt@fun EditorState.resolveRoomDoors|RoomDoorEditing.kt@fun EditorState.planRoomDoor|"
        "RoomDoorEditing.kt@fun planDoorwayShifts|EditorState.kt@fun removeProjectRoomDoor|"
        "EditorState.kt@fun effectiveSaveStationSpawn|ProjectNewRoomMaterializer.kt@fun resolveDestination",
        "docs/rom/load_stations.md docs/project/save_station_spawn_test_notes.md", "SaveStationTest NewRoomCreationTest RoomDoorEditingTest DoorControlsLayoutTest"),
    "room-fx": ("Preserve state-specific and incoming-door variants.",
        "EditorState.kt@fun editSourceFx|SmeditMutationController.kt@fun planRoomFx",
        "docs/rom/lava_acid_fx_rendering.md docs/rom/environmental_damage.md", "SmeditMutationControllerTest"),
    "sound-music": ("Verify native playback separately from encoding and export.",
        "SoundEditorState.kt|NspcSequence.kt|SpcData.kt", "docs/rom/sound.md docs/sound/sound_encode.md",
        "NspcSequenceTest MusicEditExportTest"),
    "tileset-graphics": ("Keep the shared CRE and variable area tile tables distinct.",
        "TilesetEditor.kt@fun MetatileComposer|TileGraphics.kt", "docs/graphics/tile_pipeline.md docs/project/metatile_composer_test_notes.md",
        "TileGraphicsTest"),
}
ALIASES = {
    "routes":"connections", "graph":"connections",
    "json":"room-json", "room-import":"room-json", "tile-copy":"regions", "ai-preview":"room-drafts", "sync":"arrival",
    "l2":"room-layouts", "layer-2":"room-layouts", "bts":"room-layouts", "bg":"room-layouts",
    "fx":"room-fx", "plm":"placed-objects", "doors":"doors-arrivals-saves", "saves":"doors-arrivals-saves",
    "arrivals":"arrival", "simulate":"arrival", "explain":"explain-build", "viewport":"asm-editor", "gutter":"asm-editor", "ai":"assistant", "tools":"assistant",
    "ips":"export", "allocator":"allocation", "space":"allocation", "headless":"cli", "service":"cli", "states":"room-records",
    "music":"sound-music", "procgen":"generator", "metatile":"tileset-graphics", "parity":"validation",
}

def load(root):
    paths = subprocess.check_output(["git", "ls-files", "--cached", "--others", "--exclude-standard", "-z", "--", "*/src/**", "docs/**", "room_model/**", "*.md", "shared/build.gradle.kts"], cwd=root).decode().strip("\0").split("\0")
    index = defaultdict(list)
    for p in paths:
        if "/src/" in p:
            index[Path(p).name].append(p)
    def resolve(token):
        name, _, marker = token.partition("@")
        choices = [name] if "/" in name or name in paths else index[name]
        if len(choices) != 1:
            raise ValueError("Ambiguous or missing file " + name)
        path = choices[0]
        file = root / path
        if not file.is_file() or not file.resolve().is_relative_to(root):
            raise ValueError("Missing or external file " + path)
        if marker:
            for n, line in enumerate(file.read_text(encoding="utf-8").splitlines(), 1):
                if marker in line:
                    return f"{path}:{n}  {marker}"
            raise ValueError("Missing anchor " + token)
        return path

    manifest = json.loads((root / "tools/asm-context.json").read_text(encoding="utf-8"))
    matrix = (root / "docs/asm/capability_matrix.md").read_text(encoding="utf-8")
    documented = set(re.findall(r"^\| `([a-z0-9-]+)` \|", matrix, re.M))
    if not manifest or documented != set(manifest):
        raise ValueError("ASM matrix and manifest differ. Run ./gradlew :desktopApp:generateAsmContext")
    routes = {}
    for key, entry in manifest.items():
        info = [
            entry["title"],
            "Authority — " + entry["authority"],
            "Boundary — " + entry["boundary"],
            "Editors — " + ", ".join(entry["editors"]),
            "ASM files — " + ", ".join(entry["sources"]),
        ]
        sources = entry["implementations"] + [f'AsmIntegrationContract.kt@id = "{key}"']
        tests = [suite.split(".")[-1] for suite in entry["fast"]]
        routes[key] = (info, sources, ["docs/asm/capability_matrix.md"], tests)
    for key, (note, sources, docs, tests) in EXTRA.items():
        info, files, references, suites = routes.setdefault(key, ([], [], [], []))
        info.append(note)
        files.extend(sources.split("|"))
        references.extend(docs.split())
        suites.extend(tests.split())
    def render(key):
        info, files, docs, tests = routes[key]
        rows = ["# " + key, *info, "", "Read first"]
        rows.extend("  " + resolve(f) for f in docs)
        rows.append("Follow the code")
        rows.extend("  " + resolve(f) for f in files)
        by_module = defaultdict(list)
        for test in dict.fromkeys(tests):
            path = resolve(test+".kt")
            if "/src/jvmTest/" not in path:
                raise ValueError("Check test location " + path)
            by_module[path.split("/")[0]].append("--tests '*." + test + "'")
        rows.append("Focused tests (some cases need SMEDIT_TEST_ROM or native tools)")
        rows.extend("./gradlew :"+mod+":jvmTest "+" ".join(args) for mod,args in by_module.items())
        cold = manifest.get(key, {}).get("cold", [])
        if cold:
            rows.append("Cold build evidence (check fixture requirements)")
            for suite in cold:
                resolve(suite.split(".")[-1] + ".kt")
            rows.append("./gradlew :desktopApp:jvmTest " + " ".join(f"--tests '{suite}'" for suite in cold))
        return "\n".join(rows)
    return routes, render

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("topic", nargs="?")
    parser.add_argument("--root", type=Path, default=Path.cwd())
    parser.add_argument("--check", action="store_true")
    parser.add_argument("--sections", metavar="GUIDE", help="List H2 line ranges in a guide under docs/")
    args = parser.parse_args()
    root = Path(subprocess.check_output(["git","rev-parse","--show-toplevel"], cwd=args.root, text=True).strip()).resolve()
    if args.sections:
        docs = (root / "docs").resolve()
        path = (docs / args.sections).resolve()
        if path.suffix != ".md" or not path.is_relative_to(docs) or not path.is_file():
            parser.error("Expected a Markdown file relative to docs/")
        lines = path.read_text(encoding="utf-8").splitlines()
        headings = [(n, line[3:]) for n, line in enumerate(lines, 1) if line.startswith("## ")]
        for (start, heading), (end, _) in zip(headings, headings[1:] + [(len(lines) + 1, "")]):
            print(f"{path.relative_to(root)}:{start}-{end - 1}  {heading}")
        return
    routes, render = load(root)
    if args.check:
        errors = []
        for alias, target in ALIASES.items():
            if target not in routes:
                errors.append(f"Invalid alias {alias} -> {target}")
        index = (root / "docs/CONTEXT.md").read_text(encoding="utf-8")
        guides = set(subprocess.check_output(
            ["git", "ls-files", "--cached", "--others", "--exclude-standard", "docs/*.md"],
            cwd=root, text=True,
        ).splitlines())
        for path in sorted(guides | {"AGENTS.md", "CLI.md"}):
            if path in guides and path != "docs/CONTEXT.md" and path[5:] not in index:
                errors.append(f"Missing from docs/CONTEXT.md: {path}")
            guide = root / path
            for line, text in enumerate(guide.read_text(encoding="utf-8").splitlines(), 1):
                for target in re.findall(r"\]\(([^ )#]+)(?:#[^)]+)?\)", text):
                    if ":" not in target and not target.startswith(("/", "~")):
                        destination = (guide.parent / unquote(target)).resolve()
                        if not destination.is_relative_to(root) or not destination.exists():
                            errors.append(f"{path}:{line} missing relative link {target}")
        packaged = root / "desktopApp/src/jvmMain/resources/smedit-docs/index.txt"
        for path in packaged.read_text(encoding="utf-8").splitlines():
            if path and "docs/" + path not in guides:
                errors.append(f"Unknown packaged guide: {path}")
        for key in routes:
            try:
                render(key)
            except ValueError as error:
                errors.append(f"{key} — {error}")
        if errors:
            sys.exit("\n".join(errors))
        print(f"Checked {len(routes)} routes and {len(guides)} Markdown guides under docs/. No tests executed.")
    elif not args.topic:
        print("Topics\n  " + "\n  ".join(sorted(routes)) + "\nAliases\n  " + ", ".join(sorted(ALIASES)))
    else:
        key = args.topic.lower().replace(" ", "-")
        key = ALIASES.get(key, key)
        if key not in routes:
            parser.error("Unknown topic. Run without a topic to list routes.")
        print(render(key))

if __name__ == "__main__":
    main()
