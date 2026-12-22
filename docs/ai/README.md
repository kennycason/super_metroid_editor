# SMEDIT AI Assistant (Beta)

SMEDIT AI is an optional OpenAI-powered workspace assistant. It can inspect the
open project through structured tools, answer questions about SMEDIT and Super
Metroid data, and stage validated edits. The model never writes a mutation
directly: SMEDIT builds a frozen approval plan, shows its exact scope, and only
applies it after explicit approval.

## Setup

1. Obtain an OpenAI API key with API billing enabled. A ChatGPT subscription
   does not automatically include API usage.
2. Open **Settings → AI**.
3. Choose either:
   - **Environment** to use `OPENAI_API_KEY`; or
   - **Open API Key** to store a key locally and connect.
4. SMEDIT loads only models compatible with its Responses API and function-tool
   workflow. The newest full-size general model is selected automatically when
   no previous selection exists. Open the assistant with **AI** beside **Run**
   in the toolbar to choose another compatible model.

An API key saved by SMEDIT is stored in `~/.smedit/credentials.json`. SMEDIT
requests owner-only filesystem permissions where the platform supports POSIX
permissions. Environment variables avoid storing the key in SMEDIT.

## Data, privacy, and cost

OpenAI API usage is billed to the account that owns the configured key. One
message can require multiple provider requests while the assistant performs
tool calls; SMEDIT caps each turn at eight tool rounds and stops with a bounded
summary when that budget is exhausted.

Depending on the request, SMEDIT may send these inputs to OpenAI.

- Your prompt and the assistant’s conversation state
- Previous tool arguments for an explicit room revision, up to 16,384 characters
- Semantic tool definitions available in the current version
- Requested tool results, which can include structured room, state, music,
  patch, palette and project validation data
- Bounded excerpts from project notes, documentation or live ASM source,
  including unsaved buffers when the model uses the corresponding tools

SMEDIT does not directly expose raw ROM bytes, save states, images, hidden
files, workspace internals, or the raw `.smedit` project payload through AI
tools. File tools constrain reads to documented project text and ASM sources.
OpenAI processes provider requests under the policies and account settings for
the configured API account.

Conversation transcripts and approval cards are also stored locally with
owner-only permissions under `~/.smedit/ai/conversations/`. They are separate
from project files and API credentials.

## What it can do

The Beta exposes structured inspection for the workspace, rooms and state
graphs, runtime resources, tiles and metatiles, objects and items, enemies and
GFX, initial scrolls and scroll triggers, doors, FX, palettes, patches, music
tracks and instruments, project changes, validation, documentation, project
notes, and live ASM source.

Ask “What links to Baby Croc's Cavern?” or “Find a route from Landing Site to
Parlor.” The [connections tool](../project/room_connections.md#ai-inspection)
reads current door links, follows direction and reports missing source data.
It describes topology; it cannot prove that Samus can traverse a route.

Try asking “Does the first outgoing door in Landing Site match my last
build?” The assistant can [compare a tile or record](../project/explain_build.md)
in your working project, saved files and most recent desktop build. It reports
when a build is missing or out of date. For a specific branch, include the
state ID or ask the assistant to list the states first.

`search_docs` and `read_doc` use the versioned references listed in
[the packaged index](../../desktopApp/src/jvmMain/resources/smedit-docs/index.txt).
Rebuild the application after editing a reference. Search accepts short terms
such as `FX` and `L2` and limits repeated results from the same section.
Project notes have separate project-file tools.

`write_asm_module` can propose creating a module or replacing a unique text
match at an inspected revision. `copy_asm_module` can propose copying a
module with its dependencies. Both require approval. New project modules
start disabled. Changes to existing project modules enter the shared draft.

Approval-backed mutations include:

- blank or seeded rooms, suggested map placement and cloning one explicit state
- [rectangle fill, copy and repeat](semantic_safety.md#room-tile-regions) across rooms and library background reuse
- room-state scalar fields, conditions, add/duplicate/delete, and ordering
- room music and FX
- item, generic object, enemy/GFX, initial-scroll, scroll-trigger, tile, and
  existing DoorDef field changes
- palette and patch configuration
- music track clone/rename/replace, note/command edits, and shared instrument
  bank edits

Room IDs and other recognized references in assistant replies become navigation
links when the matching editor surface is available.

## Review a room draft

Try “Create a 5×5-screen Brinstar room with Parlor’s tileset and library
background. Add a floor and two platforms.” Open **Expand** on the approval
card and click a block to see its zero-based coordinates and hexadecimal
tile values. Zoom in and use **Pan** to move around the layout. Each screen
spans 16×16 blocks.

For edits to existing layouts, choose an affected state and switch between
**Before** and **After**. **Highlight** marks changed blocks, including
collision and BTS changes that can look identical. **Background** shows the
room’s library background when present. Use **Embedded L2** to see a separate
plane behind that library choice. The preview shows terrain and backgrounds.
Objects, enemies, effects and runtime animation are outside this view.

For a new room, clone or tile edit, choose **Revise**, describe the adjustment
and select **Revise draft**. For example, “Move the floor up one block and
keep both platforms.” Review the replacement before approving it. To ask a
question without requesting a replacement, use the regular composer.
Layout resets also have a preview. To change a reset, reject it and request a
different scope.

### Use a selection in a revision

1. In **Expand**, choose a state and layer. For an existing room, **Before**
   supplies the original blocks and **After** supplies the proposed ones.
2. Choose **Select** and drag across the blocks you want. Both corners count.
   A click selects one block. The cyan outline shows the rectangle. Check the
   layer and size, then choose **Attach selection**.
3. In the composer, try “Repeat this strip to the right edge at the same
   height” or “Copy this platform four blocks higher, keeping the original.”
   Check the state scope. In an all-states proposal the selected state supplies
   the blocks for every destination state.
4. Choose **Revise draft** and inspect the result. **Remove** detaches the
   rectangle while keeping your text. **Cancel revision** exits revision mode.

The attachment lasts for one request. The provider receives the rectangle,
state, view, layers, room dimensions and tileset. SMEDIT reads the blocks
locally, including for a new room that has no address yet. **Combined** selects
both planes when the background is embedded. With a library background it
selects terrain only. Library backgrounds are separate assets.

After a successful selection edit, **Revise** keeps the current draft and
accepts further tile regions. Attach a fresh rectangle to copy from the
updated draft. To change the room size, tileset or clone source at that point,
reject the proposal and request a new one.

## Approval and recovery

Read tools leave the workspace unchanged. SMEDIT holds one pending proposal.
An explicit revision can replace it after validation. The previous draft stays
available if you cancel, the request fails, or the assistant asks a question.
**Reject** discards the draft.
Previewing, revising and rejecting preserve the project and both undo and redo
history. Only the final approved version creates an AI undo entry.

The preview images and full layout snapshots stay in memory on your computer.
Conversation history keeps the approval summaries, including a **Replaced draft**
label. Unapproved plans expire when you leave the conversation or restart.

Approval cards show the exact target and important sharing or exclusion rules.
SMEDIT compares optimistic project, ROM, resource, and live-source revisions at
approval time. A newer overlapping edit blocks the action instead of replacing
it. Applied AI actions use the assistant's guarded **Undo** and **Redo** controls.
Those transitions also fail closed when their inputs are stale.

Save the project normally after reviewing the applied result. AI approval is
not a substitute for project validation, building, or gameplay testing.

## Beta limits

The assistant cannot currently:

- write arbitrary bank source or modify bundled modules in place;
- add, remove, or edit save stations;
- add/remove structural or reciprocal door connections;
- move, resize, or delete rooms;
- edit sprite pixels, title/cinematic art, or in-game text through AI tools;
- build/export a ROM or IPS patch; or
- control the emulator.

The existing visual and ASM editors remain the authority for those workflows.
Cloning a room copies one selected effective state, not its full state graph;
save stations, incoming/reciprocal doors, and door-selected FX are deliberately
excluded. Optional copied outgoing doors receive independent DoorDefs.

OpenAI is the only active provider in this Beta. Claude is visible as a planned
provider but is not connected yet.

## Release smoke check

Before publishing a build with AI changes:

1. Start the packaged application with a real OpenAI API key.
2. Confirm a compatible model loads and a recommendation is selected.
3. Ask the assistant to summarize the open workspace and read a harmless
   project note or ASM symbol.
4. Stage a tile fill. Compare the preview with the active room, then revise
   the rectangle. Confirm the previous card is marked **Replaced draft**.
5. Reject it and verify the room and undo history are unchanged.
6. Stage another fill. In **Expand**, drag across the pattern and attach it.
   Ask for a horizontal repeat. Check that the fill and repeat both appear.
   Approve once and confirm a single AI Undo restores the original layout.
   Redo should restore the final proposal.
7. Start a new conversation, reopen the previous conversation, and restart the
   app to verify local history and model selection.
8. Run project validation and build/playtest the resulting project separately.

The deterministic safety contract and implementation notes live in
[`semantic_safety.md`](semantic_safety.md).
