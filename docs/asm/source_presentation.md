# Source annotations and the editor gutter

The source viewer and project editor hide exact `;A0C895;`-style annotations
from code. A following description remains an ordinary comment:
`dw CLCRTS_A0C2BC ;A0C895; 4: Shootable air` displays as
`dw CLCRTS_A0C2BC ; 4: Shootable air`. Existing whitespace is retained; this is
not a source formatter or a baseline migration.

Click anywhere in the gutter to cycle **Line numbers → Original SNES addresses →
Lines + original SNES addresses**. There is no separate label or header button;
the whole column, including blank rows, is clickable. It follows horizontal
scrolling and does not take typing focus from the editor. This preference is
shared by workspace panes for the session. An address comes only from an exact six-hex-digit tag
at the beginning of an actual comment. Quoted strings, ordinary comments,
labels, `org` directives, and executable `;@` lines are not address tags.
Missing addresses stay blank, with no extrapolation from neighbouring lines.
These are original SNES CPU addresses, not ROM file offsets or current-build
addresses. Edits can make an origin stale.

Right-click a tagged line in a reference or project bank and choose **Open
P.JBoy’s Vanilla Bank Log**. The live page stays above the main SMEDIT window
while you edit. Drag its title bar or resize its edges to keep it beside your
code. The log opens in dark mode. Use the page’s **Toggle dark mode** link for light mode.
Opening an address in the same bank keeps your search and pane widths.
Switching banks shows the new page when it has finished loading.
**Open in browser** opens the page in
your system browser. The embedded viewer uses OpenJFX WebKit. Linux desktops
need GTK 3, and the Windows installer uses the x64 runtime.

An edited line links to its recorded vanilla address, even if the project
build moved it. The site groups some data under a single entry, and
the shared music page uses the same offsets in multiple banks. In those cases
the viewer may open the bank page. It loads the commentary directly from
[P.JBoy’s site](https://patrickjohnston.org/bank/index.html).

## Source/display boundary

`AsmSourcePresentation` owns the projection and both offset conversions.
The authoritative workspace buffer, project overrides, frozen baseline,
compiler, native source readers, diagnostics and symbol tools still use full
source. Merely opening a document, selecting text, searching, or toggling
the gutter does not change source or create undo history.

The editable text field receives the projected text, rather than a hidden-text
visual transformation. Native arrow movement, deletion, selection and clipboard
operations therefore cannot step through or copy invisible address characters.
Syntax spans, links and find highlights use the same projection. Document-local
find searches visible code/comments and returns full-source coordinates for
navigation; address lookup remains available through the workspace address search.

Visible edits are reconciled into full source before entering the existing
source-edit/undo/save pipeline. Unchanged lines retain their exact source bytes.
Modified retained lines keep their annotation inside a comment. A split keeps
the origin on the first fragment (insertion before a line keeps it with the old
line); a join keeps the first available origin and moves it after the joined
code. Fully deleted lines lose their annotations, inserted lines get none, and
equal-line-count edits retain per-line identities. Pasted explicit annotations
take precedence. An intentionally empty ordinary comment is preserved even when
that requires dropping an origin that would otherwise hide the comment marker.
Unterminated string literals and executable `;@` lines likewise take precedence
over retaining an optional annotation; metadata must never change executable text.
Address annotations are historical context, not persistent instruction identities.

Tests cover lexical boundaries, bidirectional offsets, annotated spans, find
coordinates, CRLF/Unicode, splits/joins, deletion, indentation, pasting, and
randomized visible edits. Headless Compose tests exercise actual native arrow
and Backspace handling, clipboard copying, comment edits, undo/redo, saved raw
overrides, and gutter row alignment at the largest font size.
Gutter interaction tests cover clicks below EOF, missing-address rows, both
columns, focus/selection preservation, wheel scrolling, and horizontal clipping.

## Scrolling and selection

The editable view lays out 64 lines at a time. Wheel motion and scrollbar drags
change the viewport. They must preserve the selection anchor and active end in
full source coordinates, including the direction of a selection. A click on a
different line or explicit navigation moves the caret.

Each pane uses `AsmSourcePageIndex` to look up line starts. Changing the page
reuses that index while the immutable document is unchanged. After typing,
the next page request rebuilds the index from the current source.

`AsmEditorSelection` retains the owning page and its raw starting offset. When
both endpoints fit on the visible page, the field uses their local offsets.
Otherwise `AsmOffscreenInput` keeps the projected caret window available to
native input outside the rendered range. Only the edited window is reconciled
with raw source. `updateSourceEditChange` verifies its expected bytes before
applying a delta. The temporary boundary can never be saved.

To check a large bank, place the caret within the first line, scroll until the
first page is gone, and type without clicking. The first line should receive
the edit once. Undo should restore the original bytes. Repeat with Down before
typing. The edit should land one line below the original caret in the same
visible column, bounded by that line's length. Repeat with a selection,
drag the thumb to the end and back, and check that the same range is selected.
Request explicit completion after scrolling away from a partial symbol. Accept
the suggestion and verify that it replaces the original token. Then click
another page and verify that typing follows the click. The focused
Compose cases live in `AsmEditorViewportTest` and require no ROM.
