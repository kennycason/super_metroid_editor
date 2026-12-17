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

SMEDIT sends the following to OpenAI as needed:

- the user's prompts and the assistant's conversation state;
- the semantic tool definitions available in the current version;
- tool results requested by the model, which can include structured room,
  state, music, patch, palette, and project-validation data;
- bounded text from project notes or documentation; and
- bounded live ASM source text, including unsaved buffers, when the model calls
  the corresponding read/search tools.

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

## Approval and recovery

Read tools cannot mutate the workspace. Mutation tools only create one pending
plan, and another mutation cannot be staged until that plan is approved or
rejected.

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
4. Stage one small mutation and confirm the approval card matches the request.
5. Reject it and verify nothing changed.
6. Stage it again, approve it, then exercise AI Undo and Redo.
7. Start a new conversation, reopen the previous conversation, and restart the
   app to verify local history and model selection.
8. Run project validation and build/playtest the resulting project separately.

The deterministic safety contract and implementation notes live in
[`semantic_safety.md`](semantic_safety.md).
