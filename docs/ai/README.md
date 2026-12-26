# SMEDIT AI Assistant (Beta)

SMEDIT AI is an optional OpenAI-powered workspace assistant. It can inspect the
open project through structured tools, answer questions about SMEDIT and Super
Metroid data, and stage validated edits. SMEDIT builds a frozen plan and checks
it again before applying it. Review each plan by default or enable **Auto**
to let SMEDIT apply and continue through a task.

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
message can require multiple provider requests. SMEDIT allows eight rounds
of tool calls per turn, then asks the model to summarize its progress.
**Continue** starts another billed turn. A manual approval makes no provider
request. **Auto** can start further billed turns without another click.

Depending on the request, SMEDIT may send these inputs to OpenAI.

- Your prompt and the assistant’s conversation state
- The outcomes of up to three recent plans in this chat. When continuing
  or recovering missing provider history, SMEDIT can include excerpts of
  the last two substantive requests and the end of the last reply, up to
  1,200 characters each. Failed turns can also supply up to three prompts
  of 2,000 characters each.
- Previous tool arguments for an explicit room revision, up to 16,384 characters
- Semantic tool definitions available in the current version
- Requested tool results, which can include structured room, state, music,
  patch, palette and project validation data
- Sound preset names, IDs, revisions, playback settings and sizes when the
  assistant looks through your local library. Recordings and preview audio
  stay on your computer. The assistant can check signal peaks and whether
  the rendered audio changed.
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
module with its dependencies. Both use the same approval flow. New project modules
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
  bank edits, including saved sound presets and generated samples

Room IDs and other recognized references in assistant replies become navigation
links when the matching editor surface is available.

## Edit whole voices

Try “On Crateria Surface — Chill Cassette, lower voices 2 and 3 by 32
volume units. Keep every note and leave the other voices alone. Stage
both changes together.”

The assistant can work on up to eight voices of one track in one approval.
Use the voice numbers shown in the piano roll. You can lower a voice,
transpose its notes or swap one sound for another in the same bank.
**Mute** sets volume levels and fade targets to zero and keeps the notes.
Use **AI → Undo** to restore the original levels and fades. If you ask to
**clear notes**, SMEDIT removes all notes in those voices and keeps their
commands. Review the changes for each voice on the card before approving.

## Try a new sound

Try “Check my saved presets for this track. Stage a soft lead on sound 24.
Keep the notes unchanged. If needed, try a compact copy and tell me how
much room will remain.” Include the track name or its ID from **Sounds**.
You can also ask for a new triangle wave, a sine with quiet harmonics, a
pulse, a saw or noise.

1. Check the affected tracks on the card. All tracks in a bank share its
   instruments. To isolate a remix, ask for a clone with an independent bank
   first. A new sound in an empty slot needs a later note assignment.
2. Compare **Before** and **After** at several pitches. Use the sound menu
   to switch to the first 15 seconds of the track. Only the pending card
   can play the proposed edit. Use **Reject** to try another idea.
3. **Approve** applies one edit. Use **AI → Undo** to reverse it. To reuse
   a generated sound in other projects, save it from **Edit sound → Presets**.

Each recording needs a free directory entry and a contiguous gap in SPC
memory. A [compact copy](../rom/sound.md#reusable-sound-presets) can change
the timbre. You can ask to replace the current project recording to recover
space if that sound is its only user. The approval card identifies the
recording that will be removed.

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

## Auto

Check **Auto** below **Send** or **Continue**, then press the button above it.
Checking the box alone has no effect on the project or API usage. Auto starts
off in new and reopened conversations. It stays on for further requests in
the current chat and project until you turn it off or a run fails or is cancelled.

After a successful reply, SMEDIT applies the newly staged plan and sends a
follow-up with the outcome. Each applied plan is marked **Applied by Auto**
and has its own **Undo** step. Auto also continues when a turn reaches the
tool limit. A regular answer or question without a plan ends the run.
Keep Auto off when you want to audition a sound, review shared changes or
revise a room before applying it.

- Uncheck **Auto** to let the current turn finish and review its proposal manually.
- Choose **Cancel** to stop the request. Earlier applied edits remain available
  in AI Undo. Existing proposals always stay under manual review.
- A failed request, timeout or blocked approval stops the run. Check any
  remaining proposal before continuing. A project switch stops the existing task.
- To limit unexpected API charges, a run pauses after 32 turns. Check Auto again
  and choose **Continue** to resume automatically. Each turn can use multiple API requests.

## Approval and recovery

Read tools leave the workspace unchanged. SMEDIT holds one pending proposal.
An explicit revision can replace it after validation. The previous draft stays
available if you cancel, the request fails, or the assistant asks a question.
**Reject** discards the draft.
Previewing, revising and rejecting preserve the project and both undo and redo
history. Only the final approved version creates an AI undo entry.

With Auto off, check the proposed next step after
approval. With an empty message box, choose **Continue** to pick up the
same request. You can also type a correction. Continue is available after
approval, redo or the tool limit. Each new proposal still needs approval.
If the provider reports that the previous conversation expired or grew
too long, SMEDIT can retry once using recent local messages. This retry
is only available before any tool has run in that turn.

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
