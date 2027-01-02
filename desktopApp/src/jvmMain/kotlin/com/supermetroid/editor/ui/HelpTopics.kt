package com.supermetroid.editor.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.ui.graphics.vector.ImageVector
import com.supermetroid.editor.mainTabs

internal data class HelpStep(val title: String, val text: String, val tool: ImageVector? = null)

internal data class HelpArticle(
    val title: String,
    val introduction: String,
    val steps: List<HelpStep>,
    val related: List<HelpTopic>,
)

/** Both the contents list and cross-references use topic identities, independent of display text. */
internal enum class HelpTopic(val section: String, val label: String) {
    PROJECTS("Getting started", "Projects and ROMs"),
    PLATFORM("Getting started", "Your first platform"),
    PAINT("Rooms", "Select and paint"),
    PATTERNS("Rooms", "Reusable patterns"),
    STATES("Rooms", "Room states"),
    COLLISION("Rooms", "Collision and slopes"),
    BACKGROUNDS("Rooms", "Backgrounds"),
    DOORS("Rooms", "Doors and links"),
    SWITCHES("Rooms", "Switches and rewards"),
    PIXELS("Other editors", "Tile pixels"),
    SOUND("Other editors", "Music and WAV"),
    MAP("Other editors", "Areas and map images"),
    ASSISTANT("Other editors", "AI assistant"),
    RUN("Testing and sharing", "Build and run"),
    EXPORT("Testing and sharing", "Export and logs"),
    KEYS("Reference", "Keyboard shortcuts");

    val article by lazy { articleFor(this) }
    private val searchText by lazy {
        buildString {
            appendLine(section)
            appendLine(label)
            appendLine(article.title)
            appendLine(article.introduction)
            article.steps.forEach {
                appendLine(it.title)
                appendLine(it.text)
            }
        }
    }

    fun matches(query: String): Boolean =
        query.split(' ').all { searchText.contains(it, ignoreCase = true) }
}

private fun articleFor(topic: HelpTopic): HelpArticle = when (topic) {
    HelpTopic.PROJECTS -> HelpArticle(
        "Start a project",
        "Keep this window beside SMEDIT while you work. Start with your own Super Metroid ROM or open an existing .smedit project.",
        listOf(
            HelpStep("Create a working copy", "Click NEW. Enter a project name and browse for a parent folder. Under Base ROM, choose your original .smc or .sfc file and click Create. SMEDIT copies it into the new folder.", Icons.Default.CreateNewFolder),
            HelpStep("Open an existing project", "Click OPEN and choose the .smedit file, or hover over OPEN to pick a recent project. If SMEDIT asks for a missing ROM, locate the original version you used to create the project.", Icons.Default.FolderOpen),
            HelpStep("Find a room", "In Rooms, search for Landing Site and click its name. Use the zoom slider above the room and turn on Grid to see individual tiles.", Icons.Default.Search),
            HelpStep("Save your work", "Save* means you have unsaved changes. Click Save to keep your edits in the project. Keep the project folder together when moving it between computers.", Icons.Default.Save),
        ),
        listOf(HelpTopic.PLATFORM, HelpTopic.RUN, HelpTopic.EXPORT),
    )
    HelpTopic.PLATFORM -> HelpArticle(
        "Build a platform in Landing Site",
        "Open Landing Site in Rooms and choose L1 (Terrain). Find the flat ground at the bottom, just right of center. Turn on Grid to count tiles.",
        listOf(
            HelpStep("Select two floor tiles", "Click Select, the dashed square above the room. Drag from one solid floor tile to its neighbor and release. A rectangle should surround both tiles.", Icons.Default.SelectAll),
            HelpStep("Turn the selection into a brush", "Click Paint. The pair now follows the pointer. The original floor stays in place.", Icons.Default.Brush),
            HelpStep("Place the first pair", "Move four tiles above the floor and click once. If prompted, choose Edit shared layout so the platform appears in every listed room state.", Icons.Default.TouchApp),
            HelpStep("Extend the ledge", "Move the preview two tiles to the right and click again. Click Select to stop painting. You now have a four-tile platform.", Icons.Default.SelectAll),
            HelpStep("Save it as a pattern", "Drag across all four tiles and right-click inside the selection. Choose Save Selection as Pattern… and name it “Short ledge”. Click Save, then find it under Rooms → Patterns.", Icons.Default.Save),
        ),
        listOf(HelpTopic.RUN, HelpTopic.PATTERNS, HelpTopic.STATES, HelpTopic.PAINT),
    )
    HelpTopic.PAINT -> HelpArticle(
        "Select and paint tiles",
        "Use the tools above the room. Hover over any tool to see its name and shortcut.",
        listOf(
            HelpStep("Select a rectangle", "Click Select. Hold the left mouse button on one corner, drag to the opposite corner and release. Right-click inside a multi-tile selection for actions such as Paint and Save Selection as Pattern…", Icons.Default.SelectAll),
            HelpStep("Paint several copies", "Click Paint with a selection to turn it into a brush. Click for each copy or drag for one continuous stroke. Click Select to finish.", Icons.Default.Brush),
            HelpStep("Pick up one tile", "Click Sample, then click the tile you want to copy. Check the brush preview before painting.", Icons.Default.Colorize),
            HelpStep("Fill a connected area", "Pick your brush first. Click Fill, then click inside the area. Check the edges before saving.", Icons.Default.FormatColorFill),
            HelpStep("Remove tiles", "Click Erase and drag over the tiles to clear. In a library background this restores the original artwork.", Icons.Outlined.Delete),
            HelpStep("Undo a stroke", "Click Undo to reverse the last stroke. A continuous drag counts as one stroke.", Icons.Default.Undo),
        ),
        listOf(HelpTopic.PATTERNS, HelpTopic.COLLISION, HelpTopic.KEYS),
    )
    HelpTopic.PATTERNS -> HelpArticle(
        "Save and reuse a pattern",
        "A brush is handy for repeated clicks. A named pattern stays in the project so you can use it again later.",
        listOf(
            HelpStep("Choose the rectangle", "Click Select and drag across the finished structure. Include empty cells only where you want the pattern to paint them.", Icons.Default.SelectAll),
            HelpStep("Save the selection", "Open Patterns in the Rooms sidebar and click Save selection as new… Check the preview, enter a name and click Save. You can also right-click the selection and choose Save Selection as Pattern…", Icons.Default.Save),
            HelpStep("Paint a copy", "Click the thumbnail in Rooms → Patterns, then click in the room. Click Select when you’re done. Edit the saved design under Tiles → Patterns.", Icons.Default.Brush),
            HelpStep("Check the tileset", "CRE means the pattern uses common tiles. A TS number identifies its area tileset. Match that number when reusing the pattern to keep its artwork consistent.", Icons.Default.GridOn),
        ),
        listOf(HelpTopic.PLATFORM, HelpTopic.PIXELS, HelpTopic.PAINT),
    )
    HelpTopic.STATES -> HelpArticle(
        "Which room states change?",
        "A state is a version of a room, such as Landing Site during the escape. Different states can use the same floor and walls. Rooms with one state skip the layout prompt.",
        listOf(
            HelpStep("Edit shared layout", "Choose this for most platforms, floors and walls. Every state listed in the prompt gets the edit. States with a separate layout keep their own tiles.", Icons.Default.Layers),
            HelpStep("Make unique…", "Choose this when the current state needs a different layout, like a wall that appears only during the escape. This copies the entire layout for that state. Future edits to the shared floor will no longer reach it.", Icons.Default.ContentCopy),
            HelpStep("Check before painting", "The State button shows whether the current layout is shared. To split it, choose State → Make layout unique to this state…", Icons.Default.Visibility),
            HelpStep("Check other room data separately", "The layout includes terrain, collision and embedded backgrounds. Items, enemies, music and effects have separate settings. Check the item’s state scope when placing a pickup.", Icons.Default.Tune),
        ),
        listOf(HelpTopic.PLATFORM, HelpTopic.BACKGROUNDS, HelpTopic.SWITCHES),
    )
    HelpTopic.COLLISION -> HelpArticle(
        "Make the artwork match the ground",
        "A tile can look like a platform and still let Samus fall through. Its block type and behavior byte (BTS) tell the game what happens on contact.",
        listOf(
            HelpStep("Inspect a known tile", "Choose L1 (Terrain) and right-click a floor tile to open Tile Meta. Look at Block Type. Click other tiles to compare their settings.", Icons.Default.Info),
            HelpStep("Set the shape", "Right-click your tile. Use a solid block for a full floor or choose a slope and match its visual shape and orientation to the artwork. Check both ends of a ramp.", Icons.Default.Terrain),
            HelpStep("Try it in the game", "Click Run and walk across the seam in both directions. If the ground still feels wrong, compare its collision with a working example in the same room.", Icons.Default.PlayArrow),
        ),
        listOf(HelpTopic.PAINT, HelpTopic.PIXELS, HelpTopic.RUN),
    )
    HelpTopic.BACKGROUNDS -> HelpArticle(
        "Line up a background",
        "L1 is the playable terrain. The available L2 buttons depend on how the room stores its background.",
        listOf(
            HelpStep("Choose a background", "L2 (BG) edits the embedded layer. L2 (Library BG) uses a separate background that may repeat. If it says View only, you can inspect the background here but cannot paint it."),
            HelpStep("Trace the foreground", "Turn on L1 outline to see the edges of walls and slopes. Use those lines to line up background details. Turn it off to check the artwork."),
            HelpStep("Check the result", "Use Room preview when editing a library background to check how it repeats. Return to L1 (Terrain) to edit collision or place objects."),
        ),
        listOf(HelpTopic.STATES, HelpTopic.PAINT, HelpTopic.COLLISION),
    )
    HelpTopic.DOORS -> HelpArticle(
        "Place and link a door",
        "The frame, cap and opening move together. The exit edge determines which side of a screen the door can use.",
        listOf(
            HelpStep("Choose a door", "In L1 (Terrain), click the blue door in the toolbar. Find the cap color on the left and the exit edge across the top. Hover over a door to see what opens it, then click its picture."),
            HelpStep("Preview the placement", "Move over the map. The door snaps to the center of the chosen edge on each screen. Click to open the link dialog, or Shift-click to leave the door unlinked."),
            HelpStep("Link the door", "Choose a destination room and entrance, then click Link door. You can drag the title bar to see the preview. Cancel returns to placement. Leave unlinked creates a blocked door you can click with Select to link later."),
            HelpStep("Set up a return trip", "When the destination is an unlinked frame in another room, check Set up the return link. After you link the first door, review the suggested trip back and click Link return door. Cancel keeps the first link one-way."),
            HelpStep("Follow a link", "$commandKeyLabel-click a doorway tile to see the destination at your current zoom. To choose a destination before placement, open the blue door menu and pick Choose destination first."),
        ),
        listOf(HelpTopic.SWITCHES, HelpTopic.STATES, HelpTopic.RUN),
    )
    HelpTopic.SWITCHES -> HelpArticle(
        "Connect a switch to a reward or gate",
        "The target must already exist in the room state you’re editing. A switch can reveal a pickup or control a compatible door cap or closed gate.",
        listOf(
            HelpStep("Place the target first", "For a reward, right-click the tile where the item should appear. Choose + Add Item and place a Visible pickup. Enabled custom pickups work too, including Hyper Beam."),
            HelpStep("Choose the trigger", "Right-click the button’s tile and click + Add Switch. Choose Shot for a target you shoot, Pressure for a plate you stand on, or Collision for a button you touch."),
            HelpStep("Check the link", "Pick the target in the list, for example Reveal Hyper Beam. Check the white outlines around the switch and its target. Only gates and doors can toggle open and closed."),
            HelpStep("Choose artwork and apply", "Keep the suggested tile or click Change to choose a tile or library design. Click Place switch for a new button or Apply when editing one. A pickup stays hidden until triggered and can be collected once."),
        ),
        listOf(HelpTopic.DOORS, HelpTopic.STATES, HelpTopic.PIXELS),
    )
    HelpTopic.PIXELS -> HelpArticle(
        "Edit a tile’s pixels",
        "Tiles are reusable artwork. Look for other places that use the same tile or its smaller graphics before changing them.",
        listOf(
            HelpStep("Choose the tile", "Open Tiles → Tilesets and select the tileset and tile. Choose Compose to rearrange its four 8×8 pieces or Pixels to draw.", Icons.Default.Brush),
            HelpStep("Copy part of a tile", "In Pixels, click Select and drag a rectangle. Click Copy pixels, then Paste pixels. Drag the preview and click Place.", Icons.Default.SelectAll),
            HelpStep("Keep the edit", "Click Apply or Save tile edits. Check the artwork in Rooms and click Save on the main toolbar to save the project.", Icons.Default.Save),
        ),
        listOf(HelpTopic.COLLISION, HelpTopic.PATTERNS, HelpTopic.SWITCHES),
    )
    HelpTopic.SOUND -> HelpArticle(
        "Listen to a track and export WAV",
        "Open Sound and select a music track. The waveform shows the audio over time. Edit Track opens the piano roll.",
        listOf(
            HelpStep("Audition a passage", "Click the waveform to set the cursor, then click Play. Toggle Loop to repeat playback. Stop before choosing another passage.", Icons.Default.PlayArrow),
            HelpStep("Choose a recording", "Open Export → WAV from the waveform or piano roll. Listening copy adjusts loudness for sharing. Original level keeps the game’s output level. Both leave your project mix alone.", Icons.Default.SaveAlt),
            HelpStep("Save the file", "Click Save WAV… to choose the file. A stereo render starts at the beginning and includes every voice for one pass, even if a voice was soloed in the preview.", Icons.Default.Save),
        ),
        listOf(HelpTopic.EXPORT, HelpTopic.RUN),
    )
    HelpTopic.MAP -> HelpArticle(
        "Edit areas and export maps",
        "Open Areas with $commandKeyLabel+7. Choose a single area to edit its pause map or open All Areas to arrange the world.",
        listOf(
            HelpStep("Rename an area", "Select the area, then open Properties to edit its in-game pause-map name. The game uses up to 12 uppercase letters and spaces.", Icons.Default.Map),
            HelpStep("Find a room", "Open the Room menu and type a name or hexadecimal ID. Use the arrow keys to browse, Enter to select or Esc to cancel."),
            HelpStep("Label area exits", "In Export PNG, turn on Exit labels to label doors and elevators with their destination area."),
            HelpStep("Arrange the world", "Open All Areas for the full map. Click an area in the sidebar to show its outline, or click it again to clear it. Drag an area and release to snap it to the grid, or use WASD or the arrow keys to move it one screen. Hold Shift to move five screens. Scroll or middle-drag to pan. Use Ctrl+scroll or Cmd+scroll to zoom around the cursor. Double-click an area to edit its minimap."),
            HelpStep("Arrange tiles within an area", "Choose an area and turn on Edit tiles. Drag a box to select screens, then drag the selection or use the arrow keys to move it. Hide tiles removes the selection from the combined map. Show hidden lets you select and restore hidden tiles. Reset area tiles restores the area’s source tile layout."),
            HelpStep("Zoom into room artwork", "Choose Show room artwork. The map loads native artwork around the visible area as you zoom in. Zoom up to 4× native size to inspect individual pixels."),
            HelpStep("Copy or reset positions", "Use Copy Layout to copy each area's screen coordinates. Reset layout restores the vanilla arrangement and can be undone. Save the project to keep your arrangement."),
            HelpStep("Export a map", "Finish any brush stroke or room move, then choose Export PNG. All Areas defaults to full-resolution room artwork in your saved arrangement. Area sheet lays the separate maps out as panels.", Icons.Default.SaveAlt),
            HelpStep("Set the export resolution", "Move the Resolution slider to choose the size of room artwork. Full resolution uses 16 × 16 pixels per tile and 256 × 256 pixels per screen."),
            HelpStep("Export a single room", "In Rooms, open the room and click Export room → Export as PNG. The PNG keeps the active overlays and native resolution at any zoom. Export as JSON transfers editable room data.", Icons.Default.SaveAlt),
        ),
        listOf(HelpTopic.EXPORT, HelpTopic.BACKGROUNDS),
    )
    HelpTopic.ASSISTANT -> HelpArticle(
        "Use the AI assistant",
        "AI requests send relevant project context to the configured provider and may incur API charges. You can use the rest of SMEDIT without connecting an account.",
        listOf(
            HelpStep("Connect a provider", "Open Settings → AI to configure a key. Click AI beside the build controls to open the assistant."),
            HelpStep("Ask for a specific result", "Name the room, state and goal. Try “Inspect Landing Site and tell me which states share the floor.” Review proposed edits before approving them."),
            HelpStep("Decide when to continue", "Continue starts another request. Auto can approve new plans and continue on its own, which may use multiple billed requests. Leave it off when you want to review each edit."),
        ),
        listOf(HelpTopic.STATES, HelpTopic.RUN),
    )
    HelpTopic.RUN -> HelpArticle(
        "Playtest your changes",
        "Save keeps the editable project. Run builds the game and opens it in the emulator.",
        listOf(
            HelpStep("Save and run", "Click Save, then click the triangle on the project toolbar. If the build fails, click the message at the bottom to open the log.", Icons.Default.PlayArrow),
            HelpStep("Give the game keyboard focus", "Click inside the emulator. With default controls, Enter is Start, the arrows move Samus, X jumps, S shoots and Z runs.", Icons.Default.Keyboard),
            HelpStep("Check your platform", "In Landing Site, jump onto the new ledge and walk off both ends. If Samus falls through, inspect the block type in Tile Meta. If the ledge is missing, check the room state.", Icons.Default.Visibility),
        ),
        listOf(HelpTopic.COLLISION, HelpTopic.STATES, HelpTopic.EXPORT),
    )
    HelpTopic.EXPORT -> HelpArticle(
        "Share a patch or investigate an error",
        "Keep the .smedit project for future changes. Exports are separate files.",
        listOf(
            HelpStep("Test the current revision", "Click Save and Run. Check the edited room or song before sharing."),
            HelpStep("Choose an output", "Click Export IPS for a patch that someone can apply to their own matching base ROM. Export ROM creates a playable file for local testing."),
            HelpStep("Read a failure", "Click the status bar at the bottom to open SMEDIT Log. Use Errors to isolate failures or All messages for the steps leading up to them. Select text to copy it."),
            HelpStep("Check a space warning", "If the error asks for contiguous bytes, compare the requested size with the largest compatible block. Free space split across banks may still be too small for a single asset."),
        ),
        listOf(HelpTopic.RUN, HelpTopic.MAP, HelpTopic.SOUND),
    )
    HelpTopic.KEYS -> HelpArticle(
        "Workspace and room shortcuts",
        "Move the pointer over the room first. When typing in a field, click back on the canvas to use room shortcuts.",
        listOf(
            HelpStep("Switch workspaces", mainTabs.joinToString("  ·  ") { "${it.shortcut} ${it.name}" }),
            HelpStep("Q or S   ·   Select", "Drag a rectangle. Press Esc to stop painting or cancel a floating preview.", Icons.Default.SelectAll),
            HelpStep("P or $commandKeyLabel+C   ·   Paint a selection", "Click for each copy. Use $commandKeyLabel+V for a floating paste, nudge with the arrow keys and confirm with Enter.", Icons.Default.Brush),
            HelpStep("$commandKeyLabel+P   ·   Save a pattern", "Select a rectangle, name the pattern and press Enter.", Icons.Default.Save),
            HelpStep("I, F and E   ·   Sample, fill and erase", "Use I to sample one tile, F to fill an area or E to erase. Delete or Backspace clears selected room tiles.", Icons.Default.Colorize),
            HelpStep("X, Y and R   ·   Transform", "Flip horizontally with X, vertically with Y or rotate clockwise with R.", Icons.Default.RotateRight),
            HelpStep("N   ·   Place enemies", "Search the Geemer picker and drag a sprite into the room. Right-click a placed enemy to edit its parameters. Click the red × in the inspector to delete it."),
            HelpStep("$commandKeyLabel+Z   ·   Undo", "Use $commandKeyLabel+Shift+Z to redo and $commandKeyLabel+S to save the project.", Icons.Default.Undo),
            HelpStep("Mouse side buttons", "Over the Rooms canvas, Back undoes and Forward redoes. Hold Shift to visit the previous or next room in your history. Hold Alt to cycle tools and see the tool name beside the pointer."),
        ),
        listOf(HelpTopic.PAINT, HelpTopic.PATTERNS),
    )
}
