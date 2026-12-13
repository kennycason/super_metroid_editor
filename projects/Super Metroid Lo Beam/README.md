# Super Metroid Lo Beam

Open `Super Metroid Lo Beam.smedit` in SMEDIT. The project uses the vanilla Super Metroid (Japan, USA) ROM. If prompted, select your copy of that ROM. Apply `Super Metroid Lo Beam-v0.3.ips` to that ROM to play, or use **Export IPS** to build a patch with the project's current settings and room placements.

## Playtest

There is a blue refill station to the left of the Landing Site gunship and a Beam Ammo Expansion on the ground to its right. The Beam Ammo patch defaults to 30 starting rounds and 10 rounds per expansion. Walk into either side of a blue station with Samus's cannon level with the port to refill. Green Brinstar, Norfair, and West Sand Hole have expansions in their former reserve tank locations. The Dachora and Kraid refill rooms have blue stations.

Normal, charged, and Hyper Beam shots cost one round each. Mother Brain's scripted Hyper Beam and the escape sequence have unlimited beam ammo. The gunship and blue stations show **Beam Refilled** when they restore rounds. Capacity pickups show **Beam Expanded**. Current ammo and capacity are stored in the normal save slot.

Normal and charged shots start with a 96-pixel range. The Chozo pickup in Spore Spawn Super Room restores vanilla range and saves the upgrade to Samus's save slot.

## Editor settings

- **Patches → Beam Ammo** sets starting ammo and how much expansions and enemy pickups grant. Small pickups restore 2 rounds by default and big pickups restore 3. Capacity tops out at 999.
- **Patches → Long Beam** sets starting range and offers up to four placeable upgrades with customizable names and orb palettes. Fixed range uses the highest unlocked distance. Stacking bonuses add once per upgrade. A collected upgrade set to **Vanilla range** restores vanilla behavior in either mode.
- **Patches → Auto Charge** adds a placeable upgrade that builds charge while the beam is selected. Press Shot once to fire at the current charge. Select **A CHRG** and press A in the Weapons menu to toggle it after collecting the upgrade.
- **Show in inventory** is enabled for Auto Charge, Quick Charge, Overcharge, and Long Beam in this project. Press A on a collected upgrade in Weapons to toggle it. Long Beam has a separate toggle for each collected tier. Saving at a station saves your equipment choices.
- **Patches → Bombs Don't Open Doors** makes blue and unlocked grey doors ignore regular Morph Ball bombs. Power bombs still open yellow doors, and regular bombs still break bombable blocks.
- **Enemy Drop Rates** shows the normal and beam ammo rolls separately. A setting of **48 small** and **16 big** gives about a **25%** chance of a beam ammo pickup, with **191 out of 255** outcomes keeping the normal drop. The ammo roll applies when Samus has space for more rounds and critical-energy protection is off. The **Keep normal** and **Ammo odds** columns update as you edit.
- Search by enemy name, group, or bank-$A0 species ID. The roster includes enemy variants and boss attacks with their own drop tables. Actors without a pickup roll are labeled in the editor. A shared normal drop table affects all its listed species, while beam ammo weights are per species.
- Most respawning enemies start at **24 small / 8 big**. Gamets, Zebs, and Zebbos use **96 / 48** for farming, about a 56% ammo chance when the ammo roll is active. Common enemies start at **48 / 16** and tougher enemies at **56 / 32**. Boss and miniboss weights apply per spawned pickup. Ceres Ridley and Mother Brain each roll one pickup near Samus when their escapes start.
- **Tile Properties → Add Item** offers visible, Chozo, and hidden Beam Ammo Expansions. Each uses the missile canister with a glowing blue orb and plays the item fanfare on pickup.
- **Add Station / Gate** stamps the refill station's 3×3 footprint around the selected tile. Select the center two tile rows above flat ground with space on both sides. The game draws and animates the two center tiles.
- **Beam Ammo HUD & Reserve Removal** removes reserve pickups and reserve controls and adds the beam counter left of missiles when Beam Ammo is enabled. Placed beam expansions and stations require Beam Ammo to build.

Permanent ammo-capacity expansions as enemy rewards are planned. The two blue enemy pickups in this project replenish current ammo.
