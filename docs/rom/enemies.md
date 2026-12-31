# Super Metroid Enemy System Reference

## Enemy Species Header (Bank $A0, 64 bytes each)

The vanilla NTSC source assembles 164 enemy species headers, each 64 bytes at
`$A0:XXXX`. The species ID is the 16-bit address within bank $A0. The name pointer
at offset `+0x3E` points to a ROM string in bank $B4 (Japanese dev names like
RSTONE, SABOTEN, HOTARY).

This inventory is source/ROM verified as of 2026-10-04. `parityEnemyHeaders`
evaluates all 4,756 `EnemyHeader` macro fields, checks the complete records through
SMEDIT's production parser, and maps the 155 nonempty raw `GRAPHADR` associations
to named extracted assets. The mapping deliberately preserves shared starts,
exact aliases, partial overlaps, and transfers spanning adjacent assets. See
[`../graphics/sprites.md`](../graphics/sprites.md#source-backed-header-and-graphadr-verification-2026-10-04)
for the byte layout and edit-safety implications; machine-readable evidence is in
ignored `parity/reports/enemy-headers.json`.

## Vulnerability Table (Bank $B4)

Enemy header offset `+$3C` points to a 22-byte vulnerability table in bank `$B4`.
The byte indexes are source-verified against `EnemyVulnerabilities` in
`labels.asm`; they are not the reverse presentation order historically used by
some editor UIs:

| Index | Weapon/contact case |
|---:|---|
| 0–3 | Power, Wave, Ice, Ice + Wave |
| 4–7 | Spazer, Spazer + Wave, Spazer + Ice, Spazer + Ice + Wave |
| 8–11 | Plasma, Plasma + Wave / shinespark echo, Plasma + Ice, Plasma + Ice + Wave |
| 12–15 | Missile, Super Missile, Bomb, Power Bomb |
| 16–18 | Speed Booster contact, Shinespark contact, Screw Attack |
| 19–21 | Charged Beam (including SBA), Pseudo-Screw Attack, Unused |

Pseudo-Screw is spin-jump contact while holding a fully charged beam; it is not
Space Jump. The low seven bits store twice the damage multiplier (`2` = 1× and
`4` = 2×). Bit 7 normally prevents freezing, so `130` (`$82`) means normal
damage without freezing. `$FF` is the special freeze-without-damage value.

The end-game Baby Metroid (`$EEBF`) shares its vanilla table with corpse
enemies, so SMEDIT manages its mortal/freezable behavior through a private
relocated table. See [Baby Metroid patch](baby_metroid.md).

## Enemy Population Set (Bank $A1)

Each room state references an enemy population set. Each entry is 16 bytes:

| Offset | Size | WRAM | Field | Description |
|--------|------|------|-------|-------------|
| +0 | 2 | $0F78,x | Species ID | Bank $A0 address of species header |
| +2 | 2 | $0F7A,x | X position | Pixel X coordinate in room |
| +4 | 2 | $0F7E,x | Y position | Pixel Y coordinate in room |
| +6 | 2 | $0F92,x | Init parameter | Stored to instruction list pointer; meaning varies by species |
| +8 | 2 | $0F86,x | Properties | Per-instance behaviour flags (see below) |
| +10 | 2 | $0F88,x | Extra properties (extra1) | Includes extended spritemap bit $0004 |
| +12 | 2 | $0FB4,x | Parameter 1 (extra2) | Species-specific movement or setup value |
| +14 | 2 | $0FB6,x | Parameter 2 (extra3) | Species-specific movement or setup value |

Terminated by species ID `0xFFFF`.

The native loader clears `$0800` bytes at `Enemy.ID` (`$A0:8A76..8A87`)
and advances the runtime slot by `$40` per record (`$A0:8BB7..8BBC`).
`memory.asm` places the next owner at `$1778`, after the array starting `$0F78`:
the native capacity is **32 slots**, not the tolerant parser's 64-record bound.
AI-spawned or possessed companions can require additional slots; byte-valid
population data alone does not prove that an encounter has enough free slots.
The word terminator is followed by one required-kill-count byte. Empty native
populations sometimes omit that byte because initialization exits before reading it.

Reciprocal ASM authoring keeps population and GFX values in one `bank_A1.asm`
buffer, with independent state references and checked placement into `$A1/$B4`.
The GFX loader matches species IDs, not equal graphics pointers. New transfers
are checked against four entries, palette offsets 0–7, LoROM source boundaries,
and the `$7000..97FF` staging buffer. Zero-byte graphics headers must not acquire
invented transfer entries. See [enemy source authoring](../asm/reference_workspace.md#reciprocal-enemy-populations-and-gfx).

### Properties Field Flags (offset +8)

| Bit | Mask | Name |
|-----|------|------|
| 8 | 0x0100 | Invisible |
| 9 | 0x0200 | Delete |
| 10 | 0x0400 | Intangible |
| 11 | 0x0800 | Process off-screen |
| 12 | 0x1000 | Block plasma |
| 13 | 0x2000 | Process instructions |
| 14 | 0x4000 | Respawn |
| 15 | 0x8000 | Hitbox solid to Samus |

### Editing enemy movement in a room

In **Rooms**, click the Geemer icon or press **N**, then search by name, alias, or header ID.
Drag a sprite into the room and release it to place the enemy at that pixel. You
can also choose a result and click the room to place it. Drag the title bar to
move the picker. Leave it open for more placements or click **Close** when done.
Right-click a placed enemy to open its parameters. Click the red **×** in the
inspector to delete it. In **Select**, left-click the sprite to select the tile
underneath and open its tile properties.

**Edit Tile Metadata → Runtime Objects → Add Enemy & Objects** also places
actors at the selected tile. Click the pencil there to edit one placement.
Both placement pickers and the **Enemies** tab list species from the current
room state first.
Actors without available graphics use the room placement marker. **Advanced**
exposes the original population words.
Both views edit one draft, and **Save** records one edit in the current room state.
Each pencil edits its own population slot, including when two enemies share a tile and coordinates.

Of the **150 native catalog headers**, 114 have guided placement profiles.
Kraid has a separate [encounter inspector](#kraid-encounter). The remaining
headers cover 12 other bosses or encounters and 23 components counted with
their parents. The Runtime Objects picker groups all eight Kraid headers into one row.

A room state has **four enemy graphics slots**. More copies of a loaded species share its slot.
Gripper and regular Ripper use separate slots. When all four are in use, the picker lists their
owners and crosses out choices that need another slot. Actors that use shared or zero-byte graphics
can still be placed. If a saved room exceeds the limit, the **Enemies** overlay draws a red box
and X on each affected placement. Select its tile to see which species already have slots.
In a ROM project, removing the last placement of a species you added can free its slot.
The game can also load graphics without a corresponding placement, so native and explicitly
authored transfers keep their slots. In an ASM project, release an unused transfer by editing
the state's Graphics macro.

| Species | Placement controls | Vanilla behavior |
|---------|--------------------|------------------|
| Geemer (Wrecked Ship) `$DC3F` | Starting surface, initial travel, crawl speed | Crawls toward Samus along the surface. The Pre-Bowling placement starts on the floor at 0.5 px/frame. |
| Zoomer `$DCFF`, Stone Zoomer `$DD3F`, Zeela `$DC7F`, Sova `$DCBF` | Starting surface, initial travel, crawl speed | Follow surfaces around corners. New placements set parameter 2 to the native turn-script offset (0, 0, 2 and 4 respectively). |
| Sciser `$D77F`, Zero `$D7BF` | Starting surface, initial travel, crawl speed | Start on the floor moving right at 0.75 and 0.25 px/frame respectively. Each has its own sprite for each surface. |
| Viola `$DABF` | Starting path, crawl speed | Choose a wall to crawl down, or a floor or ceiling to crawl right along. New Violas start against a right wall at 0.75 px/frame. |
| Ripper `$D47F`, Ripper II `$D43F` | Initial travel and flight speed | Reverse on horizontal collision. Parameter 1 selects the speed. Parameter 2 is zero for left and nonzero for right. |
| Gripper (Grapple Ripper) `$D3FF` | Flight speed, patrol distance or custom limits | Starts right at native moving speeds and reverses at limits or walls. Speed uses the low init byte. Parameters 1 and 2 are absolute room X coordinates. |
| Stoke (Mini-Crocomire) `$CEFF` | Initial travel, walk speed, place on floor | Place its center 8 px above a solid floor. It walks back and forth between walls and ledges and occasionally pauses to spit. Stationary Stokes can still spit. |
| Sidehopper `$D93F`, Dessgeega `$D97F`, large Sidehopper `$D9BF`, Tourian Sidehopper `$D9FF`, large Dessgeega `$DA3F` | Starting surface | Place the enemy just above a floor or just below a ceiling. It hops away from that surface toward Samus. |
| Puyo `$CFBF` | Hop pause (frames), long hop range (px) | A new Puyo waits 32 frames on the ground. When Samus is fewer than 22 pixels away horizontally, its random hop choices include long hops. A range of zero leaves the ordinary hops available. |
| Boyon `$CEBF` | Bounce, trigger range (px) | Choose Low, Medium or High, each with a quick variation. A new Boyon uses Low and starts bouncing when Samus is fewer than 32 pixels away horizontally. Zero range keeps it idle. |
| Waver `$D63F` | Initial travel | Flies left or right in a wave and reverses at walls. The game sets its flight speed. |
| Skultera `$D6FF` | Initial travel, swim speed, swim path | Sets horizontal speed in pixels per frame. Choose Level, Gentle wave, Rolling wave or Deep wave for the vertical motion. A new fish starts right at 1 px/frame with a rolling wave. |
| Cacatac `$CFFF` | Mount, patrol speed, initial travel, patrol radius | Starts on the floor and walks left with a 64 px radius, as on Noob Bridge. Select **Stationary** for a cactus that fires in place. |
| Choot `$D3BF` | Glide pattern, glide height, jump delay | The East Ocean placement waits 16 frames, jumps, then starts a very wide glide 96 px above its starting point. |
| Sbug (roach) `$D87F`, alternate VRAM `$D8BF` | Movement, starting direction, scurry speed, trigger range | Both use the Parlor roach's settings. It scurries straight down-left at medium speed when Samus is fewer than 80 px away on both axes. |
| Wrecked Ship spark `$EA3F` | Spark pattern, timing, active time or drop interval | The Attic spark starts active for 32 frames, switches off for 40, then repeats. |
| Rinka `$D23F` | Launch point, preferred vent in Mother Brain's encounter | Rinka Shaft uses fixed launch points. Each ring aims at Samus when it fires, flies straight, and returns to its launch point after leaving the screen. |
| Beetom `$E87F` | Lunge range preview, respawn after defeat | The Green Brinstar Beetoms stay defeated for the rest of the visit. When choosing a move, they lunge if Samus is fewer than 96 px away horizontally. |
| Bull `$E97F` | Charge speed, charge buildup | The powered Sponge Bath Bull takes 72 frames of uninterrupted acceleration to reach about 3.63 px/frame. It brakes and aims again after a miss. |
| Owtch `$D03F` | Patrol speed, initial travel, patrol radius, time underground | The Pseudo Plasma Spark Room placement starts right at 0.5 px/frame with a 48 px radius. Each time it burrows, it waits 64 frames underground. |
| Dragon `$D4BF` | Paired body and wings, resting Y, fireball Y | The Norfair Reserve Tank Room uses two consecutive records per Dragon. It rises 49 px, fires three times toward the side Samus occupied at the start of the rise, then sinks. |
| Multiviola `$D1BF` | Starting direction, flight speed | The Magdollite Tunnel placement starts down-right at about 2 px/frame and bounces on contact with solid tiles. |
| Boulder `$DFBF` | Movement, travel direction, drop height, trigger width and height | The Lower Norfair Fireflea Room uses a rightward roll with a 128 × 80 px trigger. The Blue Brinstar Boulders drop 160 px, bounce left and shatter. |
| Reo (Rio) `$D27F` | Swoop range preview, check for Samus off-screen | The Pre-Map Flyway Reo waits near the camera until Samus is fewer than 160 px away horizontally. It swoops toward her and can attack again. |
| Skree `$DB7F` | Dive range preview, check for Samus off-screen | The Skree Boost Room enemies dive when Samus is fewer than 48 px away horizontally. They burrow on impact and scatter four fragments. |
| Atomic `$E9FF` | Chase speed, spin animation | The powered Basement placement chases at 0.5 px/frame on each axis. The four spin animations share the same pursuit behavior. |
| Zoa `$DA7F` | Launch range preview, check for Samus off-screen, respawn after defeat | The Butterfly Room Zoas start hidden, activate within 128 px horizontally, rise to Samus's height and fly toward the side she occupied at launch. |
| Geruta `$D2FF` | Paired body and flames, swoop range preview, check for Samus off-screen | Cathedral uses two consecutive records per Geruta. It can swoop within 192 px horizontally, then climbs back to the ceiling. |
| Holtz `$D33F` | Paired body and flames, swoop range preview, check for Samus off-screen | Acid Statue Room uses consecutive body/flame records. It can swoop within 112 px horizontally and aims toward Samus at launch. |
| Squeept `$D2BF` | Paired body and flames, launch Y, highest-jump preview | Rising Tide uses a launch point at Y 240. Native random jumps rise 59–151 px, then return to the launch point after falling. |
| Alcoon `$E9BF` | Hiding Y, place under nearby floor, landing and emergence-area preview, camera activity | Crateria Power Bomb Room starts with buried Alcoons. They emerge when Samus is within 80 px horizontally and 32 px of their predicted landing height. |
| Lavaman (Magdollite) `$E83F` | Linked head, pillar and hand, head Y, attack range and preview, arm speed, camera activity | Magdollite Tunnel uses a 96 px attack range and 3.625 px/frame arm speed. All three records occupy the same authored position. |
| Evir `$E63F` + `$E67F` | Linked body, arms and projectile, starting Y, vertical speed, turn interval, firing-range preview, camera activity | West Sand Hall uses 0.5 px/frame and 249 frames per repeating leg. The three records share one graphics transfer. |
| Polyp `$D1FF` | Vent Y, eruption trigger preview, visibility, camera activity | Volcano uses hidden lava-rock vents. Samus must be strictly within 64 px on both axes before each eruption. |
| Reflec `$DBFF` | Eight facings and matching surface previews | The native debug population starts facing left. Opposite facings share a reflection axis; the remaining parameter words are retained. |
| Ninja Space Pirates (Mk.II, `$F593`, `$F613`) | Starting post, post spacing, rounded post guide, standing Y, camera activity | Metal Pirates uses left-starting gold ninjas with 192 px requested spacing. The escape Climb uses silver ninjas with zero spacing. |
| Puu / Powamp `$E8BF` | Paired balloon and body, resting Y, grapple rise target, camera activity | Mt. Everest uses grapple rise targets of 112, 288 and 48 px. The normal rise target is 64 px, followed by wiggle centering. |
| Oum `$D37F` | Drop Y, initial rolling-trigger preview, camera activity | Halfie Climb uses Oums that remain active off-screen. They settle on a floor, start rolling strictly inside 24 px horizontally, and can attack inside a separate 32 px range. |
| Eye `$E6BF` | Paired mount and watcher, mount position, closed-eye direction, activation preview | Final Missile uses a left-side mount and a right-facing eye in the first two enemy slots. The light activates after Morph Ball is collected and tracks nearby Samus. |
| Kzan `$DFFF` + `$E03F` | Paired platform and lower collision piece, upper Y, drop distance, starting fall speed, top pause, camera activity | Powered Spiky Death starts with a 104 px drop, 4 px/frame initial speed and a 16-update top pause. It pauses below for 64 updates, then returns at 0.5 px/frame. |
| Puromi `$E0BF` | Arc center and base Y, travel direction, radius, head travel time, pause, path preview | Pillar Room uses a 64 px radius, right-to-left travel, roughly 160 updates for the head's full arc and a 33-update pause after its trailing segments finish. |
| Bang `$DB3F` | Linked electricity, core and shell; stationary/chase movement, speed target, acceleration cadence, camera activity | The native debug population uses three records with a stationary core. It grows while absorbing shots, releases a charged beam matching Samus's equipped beam, then removes all three parts. |
| Kame / mother turtle `$CF3F`, Tatori / baby turtle `$CF7F` | Mother plus four babies, shell base Y, per-baby horizontal offsets and starting crawl, activity, resting-family preview and ride-height guide | Mama Turtle Room places the mother at `(472, 973)` and babies at offsets `−40, 0, 16, 64`, initially left, left, right, right. Her native ride threshold is Y 488. |
| Metroid `$DD7F` | Check for Samus off-screen, freeze threshold | Tourian's placements start near the camera with a 5-point ice-damage threshold for their first freeze. They pursue Samus and latch on to drain energy. |
| Mochtroid `$D8FF` | Check for Samus off-screen | The Maridia placements start pursuing near the camera and drain energy on contact. Solid tiles block their flight. |
| Work Robot `$E8FF` | Inactive pose and preview | The powered Basement uses Neutral. The robot wakes when bit 0 of its area's boss byte is set, which represents Phantoon in Wrecked Ship. |
| Work Robot (deactivated) `$E93F` | Pose and preview | The unpowered Basement uses both Neutral and Lean left. This header keeps its pose when area power changes. |
| Metaree `$D67F` | Dive range preview, check for Samus off-screen | The Dachora Room placements dive when Samus is fewer than 72 px away horizontally. Her height at activation sets the fall speed. |
| Tripper `$D7FF` | Initial travel, horizontal speed, vertical speed, resting Y | The West Ocean placement starts left at 1 px/frame and stays level while carrying Samus. |
| Suspensor Platform `$D83F` | Initial travel, horizontal speed, vertical speed, resting Y | East Ocean uses stationary platforms with a vertical speed cap of about 3.21 px/frame. They sink under Samus and return after she steps off. |
| Yard `$DBBF` | Starting path, crawl speed | The Shaktool Room placement starts left along the floor at 0.5 px/frame. Yards hide when Samus faces them and can crawl around corners. |
| Hibashi `$E07F` | Paired flame and damage hitbox, base Y, burst pause, damage reach preview | The Main Hall entry uses an 81-frame pause between bursts. A new pillar fires its first burst on entry. |
| Kago `$E7FF` | Hits to break | Lower Mushrooms uses a native counter of 10, which breaks the nest on hit 11. Every hit releases a bug. |
| Kihunter green `$EABF`, gold `$EB3F`, red `$EBBF` | Paired body and wings, starting form, swoop activation preview | Crateria Kihunter Room and Red Kihunter Shaft use winged enemies. Attic includes both forms. New placements start winged. |
| Fireflea `$D6BF` | Circle or vertical flight, direction, travel radius, pace, starting point, path preview | Green Brinstar Firefleas uses a clockwise 24 px orbit at 256 frames per orbit. Other native placements move vertically. |
| Koma (face block) `$EA7F` | Trigger range, activation side, activation area preview | Morph Ball Room uses a 64 px range with left- and right-activated faces. Other rooms use range zero for decorative faces. |
| Mellow `$D0FF`, Mella `$D13F`, Menu / Memu `$D17F` | Swoop range preview, check for Samus off-screen | Circle in alternating directions, swoop when Samus is fewer than 112 px away horizontally, then retreat. Flight passes through solid tiles. |
| Walking Space Pirates (Mk.III, `$F653`–`$F793`) | Initial travel, patrol radius, reaction to nearby shots | Patrol on level ground and aim at Samus when she is within 16 pixels of their height. |
| Wall Space Pirates (`$F353`, `$F413`, `$F453`, `$F493`) | Starting wall, wall spacing, jump pace | Climb the selected wall. When Samus comes within 32 pixels of their height, they fire and jump toward the opposite wall. |
| Fune `$E6FF`, Namihe `$E73F` | Mount, attack style, shot pause or vertical range, fireball speed | Fire away from the selected wall. Fune defaults to an 80-frame pause between attack animations. Namihe starts its attack when Samus is fewer than 128 pixels above or below it. |
| Yapping Maw `$E7BF` | Mount, lunge range | A new Maw faces up from the floor and detects Samus within 112 pixels. A ceiling mount starts facing down. |
| Zeb `$F193`, Zebbo `$F1D3` | Visibility on room entry, respawn after defeat | Wait at the pipe mouth, rise past Samus's height, then fly toward the side she was on when they launched. |
| Gamet `$F213` | Swarm trigger range, dash speed | Places five Gamets at one pipe. They rise to Samus's height, fan out vertically, and dash toward her one at a time. |
| Geega `$F253` | Launch direction, horizontal speed, visibility on room entry, respawn after defeat | Waits for Samus in front of the pipe, flies out in the selected direction, then dips. The Red Tower placement starts right at 2 px/frame. |

Place a floor crawler in the air tile immediately above a solid floor. For crawlers with a **Starting surface** picker,
the low two init bits select the pose. The low two property bits set velocity signs. Zero negates X, two negates Y, and one or three keep both positive.
The surface picker pairs the selected pose with signs that press into the surface. Imported combinations remain editable in Advanced.
Viola uses those same property bits for both pose and direction at `$A3:B66F`. **Starting path** edits them together.

New Grippers travel **3 tiles each way** at 1 px/frame. **6 tiles each way** sets a longer patrol.
Both presets follow edits to the starting X and stop at the room edges. **Wall to wall** spans the room.
Choose **Custom limits** to enter exact room X coordinates. The map shows the limits while the pencil is open.
Native Gripper tests the speed word at `$A2:E1E6`, so every ordinary moving speed starts right.

New Stokes start left at 1 px/frame. When adding one on a flat floor tile, the editor places
its feet on the surface. For a floating or embedded Stoke, open its pencil and use **Place on floor** to choose
the suggested coordinates, then **Save**. The action preserves its direction and speed. Choose a nonzero
**Walk speed** to make a stationary Stoke walk. If there is no nearby landing, move it to the air tile above
a flat solid block. The native two-pixel ledge probe ignores slopes, and Stoke never falls onto the surface below it.

The original debug placement at `$B4:E9D5` walks left at 0.0625 px/frame. Init at `$A2:89AD` reads parameter 1
as direction (zero for left, nonzero for right) and parameter 2 as the walking speed index. The native AI can
choose to spit on the same frame it steps past a ledge, discarding its turn. For persistent patrols on open
platforms, enable **Patches → Fix Stoke Patrol**. This project-wide patch lets Stoke finish its turn before
choosing another attack. A grounded stationary Stoke can still spit.

The hopper init at `$A3:AB09` reads parameter 1 as a whole word. Zero selects the floor. Native ceiling
placements use `$0001` for small hoppers and `$8000` for large hoppers. The editor recognizes every nonzero
value as Ceiling and retains the original word when the selection stays the same.

Skultera init at `$A3:90B5` takes horizontal speed from the low byte of parameter 1 and direction from
the high byte. Parameter 2 combines vertical radius (low byte) and phase advance (high byte).
Rolling wave uses the common vanilla `$0210` path. Gentle and Deep use the same rhythm with radii of
8 and 32 pixels. Level uses the vanilla `$1001` path, whose one-unit radius produces zero whole-pixel
displacement. Imported wave patterns remain editable in **Advanced**.

Puyo reloads its pause from parameter 1 after each grounded countdown (`$A2:9B65`). Boyon uses that
word for its jump-height and speed-multiplier indices (`$A2:871C`). Its six presets are the combinations
found in vanilla room populations. In the NTSC game, Low, Medium and High rise 46, 67 and 97 pixels.
Their quick variations rise 52, 70 and 100 pixels respectively. Editing the trigger range on a custom
bounce preserves the original pair.

Search **walking pirate** or **wall pirate** in the placement picker. For a walking pirate,
**Patrol radius** applies on both sides of the starting X. A two-tile radius gives it four tiles
of level floor to patrol. For a wall pirate, place it against the selected **Starting wall** and
set **Wall spacing** to the full horizontal distance across the gap. The game uses this distance
to build the jump (`$B2:EED4`). Both controls offer tile presets and **Custom distance** in pixels.
The room map marks the two patrol posts or the configured jump span while the pencil is open.

New pirates use the settings of a vanilla placement of their own color, including the extended
spritemap flag in extra properties (`$0004`). For example, a grey walking pirate patrols one tile
each way and flinches near shots. The grey wall pirate starts on the left wall and makes a slow
ten-tile jump. The magenta wall pirate's native gap is 26 tiles, so choose a shorter spacing
when placing it in a narrow shaft.

Search **wall spitter** to find Fune and Namihe together. Either species can use either attack
style. **Timed spit** uses Fune's mouth animation and fireball. **Height-triggered spit** uses
Namihe's and checks only the vertical distance to Samus. A vertical range of zero keeps it idle.
Switching styles keeps the values entered for each. The Double Chamber Fune fires at 2 px/frame
and the Lava Dive Namihe fires at 1.5 px/frame. These are the new placement defaults.

For **Yapping Maw**, set **Lunge range** to the distance at which it should notice Samus.
The native AI starts a lunge when its distance estimate is at least 32 px and below the selected
range. Its neck targets at most 64 px of extension even when it notices Samus farther away.
The floor mount and 112 px default come from Gauntlet Entrance.

Search **pipe flyer** to find Zeb, Zebbo, and Geega. Open the placement pencil to see the
shaded area where Samus's center triggers a launch. Move the placement or change Geega's
direction to line the area up with a platform. Zeb and Zebbo trigger when Samus is 1–96 px
above them and fewer than 64 px away horizontally. Geega's area extends 12 tiles in its
launch direction and just under three tiles above and below its center.

All three start hidden and respawn after defeat by default. **On room entry** controls their
initial visibility. A flyer that escapes off screen returns to its starting point and hides
again. **After defeat** controls whether a killed flyer can return during the same room visit.
New Zeb and Zebbo placements use their own rising animations (`$B3:883B`). If a placement uses
the other species' animation, its pencil offers **Use Zeb animation** or **Use Zebbo animation**.

Search **swarm** in **Add Enemy & Objects** and place **Gamet swarm (5)** at a pipe mouth.
Open its pencil to see where Samus can trigger the swarm. Her center must be at or above the
pipe and closer horizontally than the selected range. The Purple Farming Room defaults are
48 px of trigger range and 3 px/frame of dash speed. Moving, editing, or removing this row
affects all five members in one undo step. The picker shows how many enemy slots are free
when a room state cannot fit the swarm.

The native leader reads the low byte of parameter 2 and directs the next four slots
(`$B3:8BCD`). Each follower has a zero low byte. All five read dash speed from the high byte.
The inspector also groups existing swarms whose five consecutive records match this layout
and share all other fields. Custom formations with individual offsets or settings retain
their individual inspector rows.

Search **cactus** to place a Cacatac. Its pencil draws a horizontal line between the two
turning thresholds. The cactus stays at its placed height even over a gap. A floor mount
fires spikes upward and sideways. A ceiling mount fires downward and sideways. A stationary
cactus keeps its travel direction and radius for the next time you give it a patrol speed.
The native initialization reads six patrol radii from `$A2:9F36`.

Search **glider** to place a Choot. The pencil traces its fall from the chosen glide height
back to the placement. Samus triggers the jump from fewer than 80 px away horizontally.
The selected pattern repeats in whole cycles. Changing the pattern keeps the closest
available height. The editor reads the five offset and distance tables through `$A2:DF5E`
and `$A2:DF6A` and offers heights the ROM's jump-speed table can reach.

Search **roach** and open its placement pencil to see the trigger square. The Sbug waits
until Samus's center enters it. A range of zero keeps it idle. **Straight**, **Zigzag**
and **Short bursts** use the starting direction. A short burst lasts 32 frames before the
roach checks the range again. **Toward Samus** and **Away from Samus** take their direction
when triggered. The two wander patterns choose their own directions too, so the compass
sets their facing at rest. The thumbnail follows the eight native poses. Imported headings
between compass points keep their exact angle until you choose a new direction.
Use **Sbug (roach)** for ordinary placements. The alternate VRAM header shares its AI and
requires a matching graphics layout. Vanilla rooms only place the standard header.

Search **spark** or **Spa (variant)** for the Wrecked Ship spark. Choose **Steady** for a
continuous arc, **Intermittent** for bursts, or **Falling sparks** to drop projectiles from
the placement. For bursts, the off phase lasts eight frames longer than the active setting.
For falling sparks, **Drop interval** sets the time between emissions. **Random** rolls a
fresh 4–67 frames each time the timer resets. Steady retains the timer for later use.
An imported zero counts down for 65,536 frames, with an eight-frame off phase in intermittent mode.

Search **ring emitter** to place a Rinka. Open its pencil and move X or Y to position its
launch marker. In a state with Mother Brain's body in the first enemy slot, **Launch site**
also offers **Mother Brain arena**. Its map shows the vents from the ROM's table at
`$A2:B75B`. Choose a **Preferred vent** to set both coordinates. If that site is off
screen or occupied, the boss AI looks for another available vent. Existing boss records
keep their original nonzero parameter 1 values. New Rinkas use a fixed point by default.
Vanilla graphics sets load Rinka's palette into enemy palette row 2, which its AI selects at launch setup.

Search **Beetom** and open its pencil to see the horizontal band where it can choose a
lunge from its starting position. As the Beetom moves, the game measures the distance
from its current X. The editor reads the range at `$A8:B817`; the vanilla value is
six tiles. **After defeat → Respawn** lets a defeated Beetom return during the same visit.

Search **Bull** or its former picker name **Zeb Spawner (pipe)**. **Charge speed** shows
the approximate speed in straight flight. **Charge buildup** measures the time from the
start of acceleration to full speed. The ROM pairs each acceleration interval with a
braking interval at `$A8:D895`. The two highest vanilla thresholds at `$A8:D885` reach
the same speed, so they share one menu choice. Editing the buildup preserves either encoding.

For an **Owtch**, the line through its starting point marks where it turns. The pencil
reads the patrol distances and underground timers from `$A2:A3DD` and `$A2:A3ED`.
**Time underground** starts once the Owtch has sunk one tile. Choose **Stationary**
to keep it burrowing and resurfacing in one spot.

Choose **Dragon** once to place its body and wings. Set **Fireball Y** to the height
where its shots should start. The arrow measures from its resting center to that height.
In vanilla this is 77 px, including the 28 px from its raised center to its mouth.
Moving or removing a paired Dragon edits both slots together. An individual body or
custom wing record keeps its own pencil. The native body moves the slot immediately after it.

Open a **Multiviola** pencil to see where it will travel in eight updates in open space.
The speed and arrow use the loaded ROM's sine table at `$A0:B7EE`. **Nearly right** and
**Nearly up** use the closest angles that avoid the native one-pixel drift on those axes.
Imported angles keep their exact value when you change speed.

Open a **Boulder** pencil and choose **Roll**, **Drop and roll** or **Drop and shatter**.
The shaded rectangle is where Samus can start it moving. It extends in the direction
of travel and down from the boulder's starting height. A zero width or height disables
the trigger. For a drop, **Bounce Y** marks where the initial fall ends and **Drop height**
sets how far above that point it starts. The arrow connects the two. **Drop and shatter**
always bounces left and breaks on its next ground contact. A rolling boulder breaks at a wall.

Open the pencil on a **Reo** or **Skree** to see its horizontal attack range from the
placed X. Samus can trigger it at any height. The range comes from the ROM at
`$A2:BBED` for Reo and `$A3:C6E5` for Skree. Choose **Check for Samus → Even off-screen**
to let one react while the camera is elsewhere. Both default to **Near the camera**.
A Skree continues its dive once launched, even if the camera moves away.

An **Atomic** follows Samus on each axis, passing through solid tiles. **Chase speed**
uses the ROM's common movement table in bank `$A8`. **Stationary** keeps it spinning in
place. **Spin animation** selects one of four native animation sequences.

Place a **Zoa** below the height where you want it to fly. Its shaded band marks the
launch range read from `$A3:B485`. It rises until it reaches Samus's current height,
then keeps flying toward the side she occupied when it launched. Leaving the screen
returns it to its placed point. **After defeat** controls whether it can respawn
during the visit. New Zoas use the Butterfly Room settings.

Choose **Geruta** once to place its body and flames together. Its shaded band reads
the swoop range at `$A2:C2EF`. The AI can start a swoop on each idle update inside
that range. **Check for Samus → Even off-screen** keeps both parts active. Moving,
removing and undoing a paired placement includes both records. Imported individual
bodies or custom flame records retain their own pencils.

For a **Metroid** or **Mochtroid**, choose **Check for Samus → Even off-screen** to let
its pursuit continue beyond the camera. Both default to **Near the camera** and
collide with solid tiles. Metroid previews include the shell, electricity and insides.
**Freeze threshold** sets the ice damage needed for a Metroid's first freeze. Each
ice hit subtracts its projectile damage until the threshold reaches zero. A zero
threshold freezes on the first ice hit. After freezing once, the native threshold
stays at zero. New Metroids use Tourian's value of 5.

A **Work Robot** wakes according to its area's first boss flag. In Wrecked Ship,
defeating Phantoon powers it. Place its center 32 px above a solid floor for its
walking pose. **Inactive pose** selects **Neutral**, **Lean left** or **Lean right**,
with a preview beside the control. **Work Robot (deactivated)** retains its selected
pose regardless of the area's boss flags and can also be found by its former name
**Work Robot (broken)**.

The native inactive-pose clamp accepts 0–3, but its pointer table at `$A8:CC30`
contains entries 0–2. Imported 3 appears as a custom value with a prompt to select a
supported pose. Other imported values resolve to Neutral in the native AI and
retain their exact word when editing another field.

Place a **Metaree** above Samus's path. Its pencil shows the horizontal trigger band
read from `$A3:8997`. It waits at exactly 72 px and starts its windup closer than that.
At activation, vanilla sets its fall speed to 4 plus one pixel per frame for each
24 px of vertical distance to Samus. It steers horizontally at 2 px/frame, burrows
on contact with the ground and scatters four metal fragments. The native proximity
check also accepts Samus above it, so overhead placement keeps the speed calculation
within its intended use.

**Tripper** and **Suspensor Platform** share the same movement controls. **Horizontal
speed** and **Initial travel** set a patrol that reverses at walls. **Vertical speed**
sets the maximum speed while sinking under Samus and rising after she steps off.
Choose **Stay level** to carry her horizontally at the placed height. **Resting Y**
sets the return height. The native return can overshoot it by a few pixels.
Vertical choices read the ROM's quadratic speed table at `$A3:838F`, including its
fractional speeds. Editing one speed preserves the other byte in parameter 2.

For a **Yard**, choose one of eight **Starting path** options covering both directions
on the floor, ceiling or either wall. Place its center 8 px from the selected solid
surface. **Crawl speed** reads the Yard table at `$A3:CCA2`. **Stationary** uses
native speed entry 31. The starting pose follows the loaded direction table at
`$A3:CD42`, including the setup instructions before its first visible frame.

Choose **Hibashi** once to place both the visible flame and its moving damage hitbox.
**Base Y** marks the pillar's base. The orange area shows the union of its damage
bounds across the full burst, using the ROM's offset and radius tables. In vanilla
it reaches 118 px above the base and 19 px below it. **Burst pause** measures inactive
AI updates between bursts. The first burst starts on room entry. A native parameter 1
of 80 produces an 81-frame pause. Moving, deleting, saving and undoing a paired
placement includes both population records. Custom individual parts keep their own pencils.

For **Kago**, set **Hits to break** directly. Its native counter stores one less than
the number shown, so vanilla parameter 1 = 10 appears as 11 hits. A bug is released
on each shot, including the final hit. Both this counter and Hibashi's pause use
decrement-then-signed-branch logic. Imported values above `$8000` expire after one
step, while `$8000` takes 32,769 steps. Unrelated edits preserve equivalent imported
encodings.

Choose a **Kihunter** color once to place its body and matching wings together.
**Starting form** selects **Winged** or **Wingless** using only parameter 1's sign
bit, preserving the other bits. Winged Kihunters start flying left, reverse at walls
and bob within 16 px of their starting height. Their shaded area shows the swoop
activation zone from the placed position: Samus must be fewer than 96 px away
horizontally and at least 32 px below. This zone moves with the flying body; its
thresholds read the loaded ROM at `$A8:F180` and `$A8:F2FC`.

Wingless Kihunters fall onto solid ground, hop toward Samus and spit acid when
nearby. Both forms reserve two consecutive population records: even a wingless
body accesses the next slot when shot or killed. Wings use their matching body
header's graphics transfer and palette, so the pair needs only one graphics slot.
Previews include wings only for the winged form. Moving, removing and undoing a
placement includes both records. Custom wings, including edited wing-loss health
thresholds (native wings parameter 1 = 32), retain their individual pencils and
exact bytes. Red defaults retain the native body's otherwise unused low value 80.

For a **Fireflea**, choose **Circle** or **Up and down**. **Center X** and **Center Y**
place the center of a circle; vertical movement uses **X** and **Center Y**.
**Travel radius** reads the loaded ROM's eight radii at `$A3:8D1D` (8–64 px in vanilla).
The circle's **Starting point** selects its initial position, and its thumbnail and
room sprite retain that offset from the center. The path uses the ROM's 8-bit sine
table and native integer rounding: a nominal 24 px circle reaches 23 px from its center.
The initial position follows the first main-AI update; native initialization briefly
ignores the selected angle before that update.

**Orbit pace** reports AI frames per orbit, using the native 8.8 angular increment.
**Vertical speed** reports pixels per AI frame. Both read the linear speed table at
`$A3:8187`; **Stationary** retains the configured radius and starting point.
Vertical Firefleas can move a little past their nominal limits before reversing.
Both movement modes pass through solid tiles. Editing movement or direction preserves
the remaining bits of parameter 1, and editing speed or radius preserves the other
byte of parameter 2. Imported table indices outside the supported ranges remain
custom and omit a path preview until a supported value is selected.

For **Koma**, the blue Brinstar face block, **Trigger range** sets a square proximity
check on the selected **Activation side**. **0** keeps the face forward as decoration.
A positive range requires Samus strictly inside that distance on both axes, after
Morph Ball has been collected. Equal X belongs to the right side. The face turns once
and keeps that pose for the visit. The side control edits only parameter 2 bit 0;
imported signed/custom ranges remain available in Advanced without being normalized.

Choose **Kame family (5)** (searchable as **mother turtle** or **mama turtle**)
to place the mother and four babies together. It must be the first placement in
the population: her collision routine reads the first enemy slot directly, and
her init binds exactly the next four slots to her. The picker protects this order
and directs baby-only additions to the family preset. Existing families later in
a population show a warning. It uses five of the 32 enemy slots and one graphics
transfer; native header checks prevent custom AI from inheriting this exception.

**Shell base Y** positions the family. Moving or removing the mother, Save,
Cancel and undo affect the whole group. **Babies (4)** exposes each baby's signed
horizontal spawn offset and initial Left, Right or Still crawl. Unrecognized
velocity words remain custom until explicitly changed. Babies move in animation
steps, rather than at a constant per-frame crawl speed, and native turns reset
their step. Their nominal travel radius is read from `$A2:8D50` (48 px in vanilla).
**Activity** changes off-screen processing on all five records while retaining
each child's other flag bits and imported init, parameter and extra-property words.
New baby spawns are kept within the room's horizontal coordinate range.

The resting preview combines the sleeping mother with all four babies, applying
their first crawl step and the native sleeping-shell shape (`$A2:8E80`). A nearby
wall or floor can stop that first step in-game. Either the mother or a baby's
displayed position selects the group. Custom children remain grouped when they
are four consecutive baby records within 255 px of the mother on each axis;
incomplete, reordered or more distant custom records retain individual editing.

Disturb a baby to wake the mother, then board her hovering shell to ride upward.
The inspector reads the fixed ride threshold at `$A2:8D60` and speed at `$A2:8D62`
(Y 488 and 7 px/update in vanilla); these are ROM settings, not per-placement
words. The arrow marks the height from the authored position, not a prediction
of where her horizontal patrol will be when boarded. She rises strictly past the
threshold, pauses, then falls. Starting above it still permits a family but does
not produce a long upward ride. Stand briefly on a baby to stop it; step off and
back on while it is tucked in to launch its spin.

Evidence: `$A2:8D6C..8E09` initializes the family and graphics links;
`$A2:9083..90E0` controls the boarded rise and peak pause;
`$A2:9381..9445` controls baby crawl and turn range. New defaults match all five
records in Mama Turtle Room (`$D055`), with each baby's opaque words preserved.

For **Bang**, the picker places three consecutive records in native order:
electricity, core, shell. The inspector edits the middle core while move, delete,
Save and undo replace the whole placement atomically. It reserves three of the
32 enemy slots and one graphics transfer. The placement preview combines its
growth-zero core and shell; the electricity is initially invisible. This is the
unused enemy's debug preset (`$B4:E309`), not an invented room population default.

**Movement** chooses **Stationary** or **Chase Samus**. A nonzero imported init
word already means Chase and remains unchanged when that choice is reselected.
Chase exposes **Speed target**, read from `$A3:BA84`, and **Acceleration**, read
from `$A3:BC6A`. The inspector also reads the paired braking cadence at `$A3:BC6C`.
The target is approximate: native acceleration can step past it before stopping.
Movement passes through solid tiles, and shots can knock a moving Bang back.
The shared activity setting changes off-screen processing on all three parts.

The core absorbs shot damage while growing, fires a charged beam toward Samus
using her equipped beam type and the accumulated damage after its final growth animation, then deletes
itself and both visual parts. The growth sequence, discharge and shot knockback
are native AI behavior rather than editable population settings. Imported core
properties, extra properties and custom speed/response values are preserved until
explicitly changed. Exact canonical triples group together; custom, incomplete,
reordered or separately positioned parts keep individual advanced editing.
Changing the core's role pointer in Advanced disables grouped Save.

Evidence: init and movement selection `$A3:BAB3..BB24`, neighbor positioning and
discharge `$A3:BB66..BC49`, acceleration/deceleration `$A3:BD4F..BDB8`, and shot
absorption `$A3:BEFD..BF7C`. Table labels verify the loaded indexed instructions
and retain unsupported code shapes as custom values.

For **Puromi**, **Center X** and **Base Y** locate the center of its fire arc,
not the head's starting position. **Travel** chooses left-to-right or
right-to-left. **Arc radius** accepts 0–255 px, and the path follows the native
sine table and integer rounding. Both ends extend below the base, so place the
base at the lava or ground surface with room above. Solid tiles do not stop it.
The map sprite is anchored at the native head start, and clicking either that
displayed head or the authored center selects the placement.

**Arc speed** presents the approximate head travel time from the loaded
`$A6:8187` angular-speed table, rather than labeling angular units as pixel speed.
It describes the head's full path; the tail finishes afterward. Zero speed stays
explicitly **Stationary**. **Arc pause** accepts 1–256 updates after the tail
finishes; native parameter 2's high byte stores one less than the displayed count.
Custom direction and speed words remain explicit until a preset is chosen.
Radius, direction, speed, pause and position edits retain unrelated imported
init, properties and extra-property words through Save, Cancel and undo.

Puromi uses one enemy record and one graphics transfer. Its init creates four
enemy-projectile body segments and three visual sprite objects automatically;
they are not population companions. It waits near the camera between arcs,
then sets off-screen processing while active and clears it after the tail
finishes. The inspector explains this native cycle instead of offering an
activity override that the AI would replace.

Evidence: parameter decoding and body creation at `$A6:94C4..95F5`, direction
tables at `$A6:95F6..960C`, pause/active state at `$A6:9615..9720`, and end-of-tail
inactivity at `$A6:97D5..97E8`. The preview checks the native angle-table operands
and omits unsupported directions, speed indices and code shapes. New defaults
match Pillar Room (`$B457`): parameter words `$4010`, `$2001`, properties `$2000`.

For **Kzan**, **Upper Y** sets its initial platform center. **Drop distance**
sets the lower target, 0–255 px below it; the arrow shows that travel.
**Starting fall speed** reads the loaded `$A6:8187` table. Falling accelerates
through the table to its last supported speed, so a starting speed of zero still
moves. Kzan passes through solid tiles instead of stopping against them; keep
the route clear. Its solid top can carry Samus as it descends and rises.

**Top pause** accepts 1–255 updates. Imported raw zero stays explicit as a
65,536-update wait, with shorter choices available; it is not an immediate start.
The lower pause and return speed are set by the game. The inspector reads their
loaded immediates at `$A6:8C05`, `$A6:8C68` and `$A6:8C6D` (64 updates and
0.5 px/frame on NTSC). **Movement** controls whether the platform cycles near the
camera or even off-screen. It does not wait for Samus to enter a trigger area.

The picker reserves two population slots and one graphics transfer. The native
lower collision record is authored 8 px below the top; its AI follows 12 px below
the top at runtime (`$A6:8B85..8BAC`). Its invisible flag and disabled animation
processing remain intact in legacy ROM export and source builds. Native header
checks keep custom AI from inheriting this graphics exception. Moving, deleting
and undoing a recognized pair affect both slots together; custom or incomplete
records keep individual advanced editing. Position, timing, speed and activity
edits preserve unrelated imported words and the high byte of parameter 1.
New defaults match the first powered Spiky Death pair, room `$CB8B`, state `$CBB7`.

For **Eye**, the picker places its mount and watcher together in the first two
enemy slots. Native beam code reads slot 1 directly, so the picker explains why
Eye must be added before other enemies and prevents adding another pair. Existing
pairs later in a population show a warning; the editor does not reorder actors.
**Mount position** chooses the native left, right, above or below mount offset.
**Closed eye faces** chooses the initial horizontal eye pose independently of the
mount. The eye opens only after Morph Ball has been collected, with Samus strictly
inside 128 px on both axes. After a 32-update opening delay its light tracks
Samus; it closes at 176 px horizontally or 128 px vertically. It has no damaging
shot. These distances and the activation guide follow the loaded native checks;
custom code shapes omit the guide. Moving or removing a recognized pair is one
undoable edit. Each member retains its own imported words, including unused bits
in the direction word. Separate, reversed, unsupported-mount or differently
positioned records retain individual advanced editing.

Eye evidence: mount offsets and role selection at `$A8:9058..90E0`, Morph Ball
and proximity checks at `$A8:90E2..9172`, and beam reads of the second enemy's
angle and position at `$88:E98B..E9A1`. New defaults match Final Missile's first
state with an Eye population (`$A1:8586`).

For **Oum**, **Drop Y** sets its initial center above a solid floor. It falls and
bounces before checking whether Samus is near. The shaded area reads the native
rolling trigger at `$A2:CE0D`: Samus must be strictly within 24 px horizontally
in vanilla, at any height, after it settles. The band describes starting the roll,
not its full travel range. Once moving it turns at walls, falls and bounces when
ground drops away, and can attack strictly inside 32 px horizontally when its
cooldown and rotation animation permit. The inspector reads that separate range
at `$A2:CE67`. Samus can hold it back by pushing against it.

New defaults match Halfie Climb: properties `$A800`, extra properties 4, and zero
init and parameter words. **Check for Samus** controls whether an off-screen Oum
can fall and settle. Its facing, rolling speed, bounce behavior and attack timing
come from the AI, so the inspector does not present unused words as those inputs.
Imported words remain unchanged through position/activity edits, Save, Cancel and
undo. The initial preview follows its extended map at `$A2:CA4B`, including native
OAM overlap priority. Unsupported trigger code shapes omit their read-only guide.

Choose **Puu** (also searchable as **Powamp**) once to place its balloon followed
by its body. The picker and map combine their native resting sprites, with the
deflated balloon 12 px above the authored body center. **Resting Y** positions
both records. **Grapple rise** sets the body's nominal target distance above its
resting position while the Grapple Beam is attached. The arrow shows that target,
not an exact flight path or final stopping point: the native AI can keep rising
slightly while it finishes its horizontal wiggle, and ceilings can stop it early.
Zero requests the resting height; it does not disable Grapple or the normal cycle.

New defaults match the first Mt. Everest pair: balloon role 1, properties `$2C00`
and grapple rise 112, then body role 0 with properties `$2800` and parameter 2 zero.
Both records begin at the same authored X/Y. Without Grapple, it inflates, rises
toward a 64 px target, deflates, sinks and repeats. The inspector reads this
normal target from the loaded ROM at `$A8:C19F` and checks its use at `$A8:C335`.
Inflation timing, vertical speed and wiggle are set by the game, so they are not
presented as placement parameters. **Check for Samus** edits activity on both parts.

Add, move, Save, delete and undo operate on an exact consecutive pair together,
reserving two population slots and one graphics transfer. The grapple rise belongs
to the balloon's parameter 2; the body reads it from the preceding record. Changing
the grouped role to body in Advanced disables Save. Custom or incomplete parts stay
individually editable, and imported signed/custom rise words remain explicit until
a supported preset is chosen. Unrelated init, flag and parameter words are retained.

For **Ninja Space Pirates (Mk.II)**, **Starting post** chooses Left (initially
faces right) or Right (initially faces left). **Post spacing** requests 0–255 px
between fighting posts. New gold placements match Metal Pirates: Left, 192 px,
properties `$2800` and extra properties 4. New silver placements match the escape
Climb: Right and zero spacing, with the same flags. Both variants can be found by
their color plus “ninja” in the picker.

The native initialization at `$B2:F632..F665` rounds the posts using an accumulated
acceleration loop. The guide and the sprite's starting position use those rounded
coordinates from the loaded ROM, rather than assuming the requested endpoints.
For example, a gold pirate authored at X 232 with Left and spacing 192 starts at
X 231, with its other post at X 425. **Standing Y** is the resting center; place
its feet on level ground with headroom for jumps. Posts are fighting anchors,
not collision walls: horizontal spin jumps do not stop at terrain, while the
divekick's downward phase checks collision before it walks back to a post.

Zero spacing puts both posts together and omits the patrol line. It is a valid
native configuration; the pirate can still kick, jump and throw claws. Attack
choices and movement pace are controlled by the game, so the inspector has no
speed, flinch or jump-pace fields. **Check for Samus** controls off-screen activity.
Changing the starting post edits only parameter 1 bit 0, and spacing edits only
parameter 2. Imported custom spacing outside 0–255 remains explicit until a
preset is chosen; unrelated init words, extra properties and parameter bits stay
intact through Save, Cancel and undo. Wrapped coordinates or unsupported rounding
code omit the post guide without normalizing the record.

For **Polyp**, **Vent Y** positions a stationary lava-rock emitter. New defaults
match Volcano: properties `$2500`, keeping the vent hidden and its ordinary
collision disabled. **On room entry** can make the emitter visible; **Check for
Samus** controls camera activity. The shaded rectangle reads both native checks
at `$A2:B599` and `$A2:B5A2`: Samus must be strictly within 64 px horizontally and
vertically in vanilla. It is an eruption trigger, not the rocks' flight envelope.
The vent checks proximity again after its random cooldown, so moving away stops
new eruptions after the current one. The game randomly selects rock velocities,
arcs and pauses; no population parameter supplies those controls. Imported init
and parameter words are preserved when editing position or flags. Unsupported
trigger code shapes omit the guide.

For **Reflec**, **Facing** offers all eight native surface poses, from Left through
Down-left. The inspector and picker render the selected surface from the loaded
ROM's init pointer table at `$A3:DC0B`, skipping its reflection-axis instruction
before the first visible frame. Left and Right reflect across a vertical axis,
Up and Down across a horizontal axis, and opposite diagonal facings share their
diagonal axis. It stays in place; no speed or patrol controls are needed. Shots
parallel to the reflection surface are not redirected. New defaults match the
native debug population at `$B4:E86F`. Choosing a facing changes parameter 1 only;
imported custom values remain explicit in the menu and Advanced, and unrelated
init, flag and parameter words survive position edits and undo.

Choose **Evir** once to place its body, arms and detachable projectile together.
The picker and room show a combined resting preview. **Starting Y** positions the
body, **Vertical speed** selects the loaded ROM's speed at `$A8:8187`, and **Turn
every** sets each repeating vertical leg to 1–256 frames. The inspector also shows
the distance traveled per repeating leg. It passes through solid tiles and faces
Samus automatically, so it has no facing or wall-boundary controls. A stationary
speed keeps the body at its placed Y while retaining its firing behavior.

New defaults match the first West Sand Hall triple: `$F808`, or 0.5 px/frame for
249 frames per repeating leg (124.5 px). The native initialization at `$A8:8811`
reads its first movement timer using the speed-table offset in Y rather than the
body's enemy slot in X. That first leg can depend on other enemy memory. The
editor therefore describes repeated travel without drawing fixed endpoints or
presenting the starting Y as the center of a guaranteed patrol.

The shaded firing band reads the native horizontal check at `$A8:89DC`: exactly
128 px away stays idle in vanilla. At any height inside the band, a ready
projectile aims toward Samus and launches. It regrows beside the body after flying
far off-screen, then can fire again. The band is the activation area, not the
projectile's flight path. **Check for Samus** changes body and arms activity; the
projectile retains its native off-screen activity so it can complete regeneration.

The arms and projectile records retain their native roles and authored body
position. Add, move, Save, delete and undo treat exact consecutive triples as one
placement and reserve three population slots. Custom, incomplete or interrupted
parts remain separate Advanced records. The native projectile init at `$A8:88B0`
copies the palette and tile offset from two enemy slots earlier. Graphics planning
omits an added projectile transfer only when every projectile has native headers
and correctly ordered body/arms predecessors. Existing transfers remain retained,
and orphaned or custom-header projectiles do not imply graphics sharing. The same
rule applies to source completion, legacy export and the editor's capacity check.

Choose **Lavaman (Magdollite)** once to place its head, growing pillar and throwing
hand as one editable placement. **Head Y** sets the resting head position, normally
at a liquid surface with open space above. **Attack range** is the horizontal
distance from the head: Samus must be strictly inside it, at any height, and the
hand must be ready to attack again. Zero disables attacks. The shaded band shows
this proximity check, not the lava projectile's reach. The head faces Samus,
submerges, grows its arm toward her height (up to its native height limit), throws
three lava projectiles and retracts before resurfacing.

**Arm speed** reads the loaded ROM's linear speed table at `$A8:8187`. It changes
the high byte of parameter 2 while **Attack range** changes only the low byte.
New placements match Magdollite Tunnel: `$3A60`, or 3.625 px/frame and a 96 px
range. The speed menu offers moving presets; an imported stationary speed warns
that the arm cannot rise toward Samus above it. The native pillar reads its growth
and retraction velocities from the head, so its own parameter 2 remains zero. **Check for Samus**
updates the off-screen flag on all three records. Add, move, Save, delete and undo
operate on the triple together and reserve three population slots. Only exact
consecutive companion records are grouped; custom, interrupted or incomplete
records stay individually editable in Advanced, with their role named explicitly.
Unrelated imported words are retained, and a grouped head cannot be saved as a
pillar or hand by changing its role in Advanced.

For **Alcoon**, **Hiding Y** sets its resting point inside the ground. Native
initialization first simulates its upward jump without terrain collision, then
falls with collision to determine its landing center. Its emergence check uses
that landing Y, not its hiding Y. In vanilla, Samus must be strictly within 80 px
horizontally and 32 px vertically of the landing center. Equal boundary distances
keep it waiting. It jumps out, lands, walks and spits fireballs, then hides again
once it reaches 112 px from its starting X. Movement and firing pace are set by
the game; the population's initialization and parameter words are retained without
presenting them as speed inputs.

The inspector previews the landing and emergence area for a clear air shaft ending
on ordinary flat solid blocks. Its arrow connects the hiding point to the landing
center. The probe reads the active ROM's jump constants, hitbox radii and trigger
values, and updates when the draft position or room terrain changes. Slopes,
extension blocks, other collision types, insufficient headroom, unavailable layout
data or unrecognized movement code omit the preview. These cases keep manual
placement available. **Place under floor** offers a nearby position only when the
entire hiding hitbox fits inside solid ground and the probe lands on that floor.
It changes the draft only; Cancel, Save and undo behave like the other placement
controls. New defaults match Crateria Power Bomb Room, with camera activity set
to **Even off-screen**. Imported flags and parameter words stay intact when another
field is edited.

Choose **Holtz** once to place its body and flames together. Its shaded swoop band
reads the loaded ROM at `$A2:C779`; exactly 112 px stays idle in vanilla, while an
enemy inside the range can still wait for its native random decision. It aims
horizontally toward Samus when it launches, reverses at walls, and climbs until
it reaches a ceiling. Visible flames follow 12 px below the body. The native AI
does not use the initialization word as a facing setting, so that old control is
removed; imported initialization words are preserved. **Check for Samus** updates
the off-screen flag on both records. New defaults match Acid Statue Room, including
the flame record's initialization word 6.

Choose **Squeept** once to place its body and flame record. **Launch Y** is the
return point, normally at a liquid surface with clear room above. The game chooses
one of four upward velocities on each jump; it has no per-placement speed or
height field. The guide reads the active velocity table at `$A2:BE86` and matching
gravity in all three movement phases. Vanilla rises are 150–151, 115–116, 92–93,
or 59–60 px because the game retains its subpixel fraction between jumps. The
arrow marks the highest possible rise. A changed movement shape hides the guide.
Squeept ignores solid tiles while moving vertically. It resets when falling into
the last 16 px of a 256 px room screen, then jumps again from its placed position.
New defaults match Rising Tide, including the flame record's initialization word 2.

Both pairs reserve consecutive slots and use one graphics transfer per species.
Moving, deleting, saving and undoing includes both records. Grouping requires an
exact recognized follower, so custom, missing or interrupted parts keep individual
editors and their original words, as with Geruta. Advanced cannot change a grouped
body into a flame without its own individual record.

**Mellow**, **Mella** and **Menu** (also searchable as **Memu**) share the fly AI at
`$A2:B06B`. New placements match Flyway, Ice Beam Gate and Pants Room respectively:
instructions enabled, activity near the camera, and zero initialization/parameter words.
Their native AI ignores those three placement words. Flight speed, the small alternating
idle circles and retreat timing are set by the game, so the guided inspector exposes
the activity flag and a read-only swoop range instead of a speed input.

While circling, each fly can attack from any height when Samus is strictly inside
the horizontal range. The shaded band starts at the placed X and moves with the fly
in gameplay. Both circle directions have separate checks at `$A2:B159` and `$A2:B187`;
the guide reads the loaded ROM and appears only when both recognized checks agree.
Exactly 112 px stays idle in vanilla. After a swoop reaches Samus's height at launch,
the fly reverses vertical travel to retreat. Both idle and attack movement ignore
solid terrain. Advanced retains imported parameter words unchanged when another
field is edited. The picker and room preview use the shared first animation record
at `$A2:B013` with each species' own graphics and palette.

#### Shutters, platforms and elevators

Search **shutter** to see all five bank-A2 mechanisms. The arrow shows the
intended travel of the center. The shaded band marks a horizontal proximity
trigger, independent of Samus's height.

| Entry | Placement | Native example |
|---|---|---|
| Growing Shutter `$D4FF` | Extends once from 16 to 64 px. Choose up or down, a growth speed and either a delay or a proximity trigger. | Early Supers |
| Vertical Shutter `$D53F` | Starts upward. Choose **Each shot** and **Hold here** at both ends to alternate positions on successive hits. | X-Ray Scope |
| Horizontal Shutter `$D57F` | Uses the same settings with left and right stops. | Unused in original populations. The preset mirrors the vertical shutter. |
| Breakable Shutter `$D5BF` | Starts on a timer. Pair opposite directions for a closing gate. | Tourian Escape 1 |
| Kamer `$D5FF` | Carries Samus vertically. The default has two short pauses and starts when she approaches. | Double Chamber |
| Elevator `$D73F` | Set **Departure** and **Resting Y**. **Arrival Y** is the absolute starting height for incoming rides. Add the elevator door and activation tiles separately. | Green Brinstar Elevator |

The growing shutter reads its own speed table at `$A2:EA56`. The other four use
`$A2:8187`. Their extra properties word holds the two end stops. Each byte
represents a pause of `16 × value + 1` updates, with `$FF` holding the stop.
The moving shutters and Kamer interpret a zero start timer as 65,536 updates.
Choose **Immediately** to skip the timer. Elevator direction changes swap
the common 320 and 24 px arrival heights while preserving custom heights.

#### Animals and linked placements

- **Etecoon** (`$E5BF`) uses the low byte of parameter 2 for the wall-jump
  run-up and the high byte for an initial frame delay. The Green Brinstar
  group uses one of each run-up. The wake-up band spans the room.
- **Dachora** (`$E5FF`) places a leader and four hidden echoes. Facing and
  camera activity follow the leader. The trigger area uses the loaded
  ROM's distance checks. Both teachers depend on their original terrain.
- **Shaktool** (`$F07F`) places seven consecutive records. The first saw
  anchors the group. The editor uses the native angles and fractional
  offsets from `$AA:DC2A` and `$AA:DE43` to draw the complete arm. The
  curl setting changes the direction bit on all seven records.
- **Samus' Ship** (`$D07F` with two `$D0BF` parts) requires the first three
  enemy slots and graphics for both hulls. The landed preview includes
  the pad. The ship's events still depend on the Landing Site scripts.
- **Escape Etecoons** (`$F2D3`) use three rescue roles. The game replaces
  their coordinates with the chosen role's start. The overlay shows the
  script position. **Escape Dachora** (`$F313`) also needs the rescue scene.

Editing a complete group moves, saves, deletes and undoes all parts together.
An incomplete or modified set of followers stays individually editable.
**Use original position** changes only the draft and appears when the
original coordinates fit the room.

#### Scripted mechanisms and scenery

- **Steam** (`$E1FF`) supports four fixed directions and two rotating Ceres
  elevator variants. **Ceres Door FX** (`$E23F`) uses the Ceres graphics
  layout. The two regular door roles show a proximity rectangle.
- **Sidehopper Corpse** (`$ED7F`, `$EDBF`) starts drained by default. The
  living encounter forces its own start. **Zoomer**, **Ripper** and **Skree**
  corpses (`$EDFF`, `$EE3F`, `$EE7F`) have three, two and three poses
  respectively. They share the Sidehopper Corpse graphics. The living
  Sidehopper also uses the large graphics block. **Dust Torizo**
  (`$ED3F`) is the crumbling statue and uses slot zero and a fixed sand heap.
- **Glass Tunnel** (`$F0BF`) loads palettes. The break also needs the tunnel's
  block and scripts. **Chozo** (`$F0FF`) selects Bowling Alley or Acid Statue.
  The script places the hand at a fixed tile. **Tourian Statue** (`$EFFF`)
  has separate base, Ridley and Phantoon records.
- **Zebetite** (`$E27F`) uses a single controller and events 3–5. The editor
  outlines four sites from the ROM, with split hitboxes at sites two and
  four. The game creates the lower halves. The guide leaves event state,
  room graphics and encounter scripts unchanged.

#### Kraid encounter

Reuse **Kraid’s Room** (`$8F:A59F`) in Brinstar. Reconnect its doors and keep
the left entrance for the fight. The defeated state must be checked before
the default fight state. Cloning a single state omits the other one, and
another copy in the same area shares the main boss flag. Moving Kraid into
a different area can make him share a flag with that area's boss.

Open **Kraid encounter** under **Runtime Objects** on any tile in the
arena. Elsewhere, search for Kraid or a part ID to open the review and jump
to the original room. Opening the review makes no edits. The AI writes its
own starting coordinates at `$A7:AA4E` and uses the first eight slots in
order. **Advanced records** exposes the stored words. **HP & damage** and
**Behavior** open project-wide Boss settings.

The review checks the state order and the selected state's actors, graphics,
room setup, background, initial scrolls, grey door caps and conflicting FX.
Switch states to check each one. Test door connections and progression in game.

- **Rise** outlines the nine ceiling tiles that break as Kraid grows.
  **After defeat** outlines all 37 ceiling and spike tiles cleared on re-entry.
  The guides follow the boss script in the loaded ROM.
- **Restore collision** restores type and BTS on the amber tiles from the
  base arena, preserving tile art and flips. The usual layout sharing choice
  applies. The script still replaces those tiles in game.
- **Restore missing parts** appends missing trailing records from the base
  population when all preceding records match and the setup checks pass.
  It leaves custom records and unrelated actors in place. Each restore is
  one undoable edit. Unrecognized script signatures disable both repairs.

#### Extending guided placement

To add another species, trace its exact bank-A0 header to the initialization and movement routines, then
compare the decoded values against actual bank-A1 placements. Register its defaults and first visible animation
records in `EnemyPlacementProfile.kt`. The picker, inspector, summary and room preview share that profile.
Reuse a movement family when the field encodings match. For a new encoding, define which bits each control
reads and writes, then exercise both orientations, imported values, Save/Cancel/Undo and an exported room.

### Facing Direction Encoding

Enemy facing is **not universal** — each species uses different fields and bits.
Most enemies determine facing at **runtime** via AI (reacting to Samus position,
walls, etc.). The following species encode static facing in the population data:

| Species | Field | Bit/Value | Default (0) | Set |
|---------|-------|-----------|-------------|-----|
| Wall Space Pirates ($F353..$F493) | Parameter 1 (extra2) | bit 0 (0x0001) | Right-facing (left wall) | Left-facing (right wall) |
| Ninja and walking Space Pirates ($F4D3..$F793) | Parameter 1 (extra2) | bit 0 (0x0001) | Left-facing | Right-facing |
| Namihe ($E73F), Fune ($E6FF) | Parameter 1 (extra2) | bits 4–7 (0x00F0) | Right wall, fires left | Left wall, fires right |
| Yapping Maw ($E7BF) | Parameter 2 (extra3) | nonzero | Ceiling, faces down | Floor, faces up |
| Ripper ($D43F/$D47F) | Parameter 2 (extra3) | non-zero | Left | Right |
| Waver ($D63F) | Parameter 1 (extra2) | bit 0 | Left | Right |
| Skultera ($D6FF) | Parameter 1 (extra2) | high byte nonzero | Right | Left |

All 18 Space Pirate variants test bit 0 of parameter 1 at `$0FB4,x` (`Enemy.init0`).
Wall initialization at `$B2:EF9F` chooses `$ED36` (left wall, facing right)
or `$EDAC` (right wall, facing left). Ninja initialization at `$B2:F5DE`
and walking initialization at `$B2:FD02` instead choose explicitly left/right-facing
lists, with bit 0 clear for left and set for right. The editor toggle follows each
family's encoding and preserves the other bits in parameter 1.

Fune and Namihe share the init routine at `$A8:96E3`. The low nibble of parameter 1 selects
the attack style (zero for timed), and any nonzero value in bits 4–7 selects the left wall.
The high byte sets the timed pause. The high byte of parameter 2 sets vertical range and
the low byte selects one of eight fireball velocities in the table at `$86:DEB6`.

## Multi-Piece Enemies and Possessors

Not all multi-piece enemies are possessors, but all possessors are multi-piece enemies.
Possessors usually require at least two pieces (enemy indexes) to function completely,
and some forcibly use a neighboring enemy index as their other piece, which could crash
the game if it's the wrong type.

### Possessor Types

- **Type A**: Automatically possesses neighboring index enemies. Wrong type = crash.
- **Type B**: Should only possess identical/intended types. Wrong type = probably won't work.
- **Type C**: Only possesses pieces when given correct speed values.
- **Type D**: Can possess other enemy types and still function. Creative hack potential.

### Possessor Enemies

| Enemy | ID(s) | Pieces | Type | Notes |
|-------|-------|--------|------|-------|
| Shaktool | $F07F | 7, all required | A | Saw, two links, head, two links, saw. Parameter 2 runs from 0 to 12 in steps of 2. |
| Gamet | $F213 | 5, all required | B | |
| Dachora | $E5FF | 5 (main + 4 shinespark echoes) | B | Pieces 2-5 not required if last enemy index |
| Bang | $DB3F | 3 | D | Native order: electricity, core, shell. The middle core positions both neighbors and removes them after discharge. |
| Lavaman / Magdollite | $E83F | 3, all required | C | 1=floating head, 2=rising pillar, 3=hand throwing lavaballs |
| Evir | $E63F, $E67F | 3 | B | 1=falling body, 2=animated legs (optional), 3=spiny projectile (optional, separate type) |
| Samus's Ship | $D07F, $D0BF | 3, all required | B | The first three slots hold the upper hull, lower hull and entrance pad. |
| Dragon | $D4BF | 2, both required | A | 1=main enemy, 2=animated wings |
| Hibashi | $E07F | 2, both required | D | 1=graphics and sound, 2=hitbox movement |
| Puu | $E8BF | 2, both required | A | 1=grapplable bottom, 2=main rising body |
| Kzan | $DFFF, $E03F | 2 | B | 1=visible spike-platform top, 2=invisible lower collision follower |
| Kihunter | $EABF/$EB3F/$EBBF + $EAFF/$EB7F/$EBFF | 2 | B/D | 1=main, 2=wings (separate type, not in room list). Wings can attach to non-Kihunter enemies. |

### Multi-Piece Enemies (Non-Possessor)

These don't require all pieces; missing pieces just remove some visual element:

| Enemy | ID | Pieces | Notes |
|-------|-----|--------|-------|
| Geruta | $D2FF | 2 | 1=main, 2=flame animation |
| Squeept | $D2BF | 2 | 1=main, 2=flame animation |
| Holtz | $D33F | 2 | 1=main, 2=flame animation |
| Eye | $E6BF | 2 | 1=decorative mount, 2=eye tracking Samus. The beam reads slot 1 directly, so the guided pair occupies the first two enemy slots. |

Excluding Holtz/Geruta/Squeept flame pieces can create variants (e.g., blue Squeept
from water instead of lava) when combined with shared palette values.

### Important Rules

- Certain enemies (Wrecked Ship ghosts, bosses) must be **enemy index $00** (first in the list).
- Possessor piece indexes must be **adjacent** in the enemy list.
- Incorrect enemy data values for possessors can easily crash the game.
- Elevators, escape steam and Zebetites have population records in `$A1` and
  use shared graphics. They need no separate `$B4` graphics entry. The same
  applies to linked Kihunter wings, the Evir projectile and Kzan's lower piece.

## Enemy Name Mapping

Our name mapping is verified against:
1. SMILE GIF sprites (visual identification)
2. ROM name strings at bank $B4
3. Community standard names (speedrunning wiki)

Key corrections from vanilla SM analysis (April 2026):

| ID | SMILE Dev Name | Community Name | Visual |
|----|----------------|----------------|--------|
| $CFFF | SABOTEN | Cacatac | Cactus with spines |
| $D03F | TOGE | Owtch | Thorn enemy |
| $D0FF | — | Mellow | Purple flying bat |
| $D27F | — | Reo | Green flying creature |
| $D3BF | HIRU | Choot | Leech enemy |
| $D6BF | HOTARY | Fireflea | Brinstar firefly |
| $D6FF | FISH | Skultera | Maridia fish |
| $D77F | KANI | Sciser | Crab enemy |
| $D7FF | KAMER | Tripper | Rideable flying creature |
| $D87F/$D8BF | SBUG | Sbug (roach) | Eight-direction animated roach; second header uses alternate VRAM layout |
| $D93F | SSIDE | Sidehopper | Small green hopper |
| $D97F | SDEATH | Dessgeega | Blue 4-legged hopper |
| $D9BF | SIDE | Sidehopper (big) | Large green hopper |
| $DA3F | DESGEEGA | Dessgeega | Large variant |
| $DABF | — | Viola | Blue/turquoise sphere |
| $DCBF | NOVA | Sova | Orange Norfair wall crawler |
| $DD3F | MZOOMER | Stone Zoomer | Armored wall crawler |
| $DFBF | — | Boulder | Rolling stone in Blue Brinstar |
| $E03F | — | Kzan bottom | Invisible collision follower; `$DFFF` owns the visible spike platform |
| $E5FF | — | Dachora | Ostrich-like friendly creature |
| $E63F | EBI | Evir | Falling body enemy, 3 pieces |
| $E6BF | EYE | Eye | Eye enemy attached to wall |
| $E7BF | HAND | Yapping Maw | Skull-faced snapping creature |
| $E87F | — | Beetom | Green hopping bug |
| $E8BF | PUU | Puu | Grapple point puffball |
| $E97F | PIPE | Bull | Flying enemy that charges toward Samus |
| $EABF | HACHI1 | Kihunter (green) | Green body, pink wings |
| $EB3F | HACHI2 | Kihunter (gold) | Yellow/Wrecked Ship variant |
| $EBBF | HACHI3 | Kihunter (red) | Red/Lower Norfair variant |
| $F07F | DORI | Shaktool | 7-piece digging robot |
| $F193 | ZEB | Zeb | Small spawner fly |
| $F1D3 | ZEBBO | Zebbo | Spawner fly variant |
| $F353 | BATTA1 | Space Pirate | Crateria pirate |

Note: SMILE dev names are Japanese abbreviations found in bank $B4 of the ROM.
HACHI = "bee" (Kihunter), SSIDE = "small side(hopper)", SDEATH = "small death(geega)",
NOVA = "nova" (community: Sova), HOTARY = "hotaru" = firefly.
