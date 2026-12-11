# Super Metroid Lo Beam

Open `Super Metroid Lo Beam.smedit` in SMEDIT. The project uses the vanilla Super Metroid (Japan, USA) ROM. If prompted, select your copy of that ROM. Apply `Super Metroid Lo Beam-v1.0.ips` to that ROM to play, or use **Export IPS** to build a patch with the project's current settings and room placements.

## Playtest

There is a blue refill station to the left of the Landing Site gunship and a Beam Ammo Expansion on the ground to its right. The Lo Beam patch defaults to 30 starting rounds and 10 rounds per expansion. Walk into either side of a blue station with Samus's cannon level with the port to refill. Green Brinstar, Norfair, and West Sand Hole have expansions in their former reserve tank locations. The Dachora and Kraid refill rooms have blue stations.

Normal, charged, and Hyper Beam shots cost one round each. Mother Brain's scripted Hyper Beam and the escape sequence have unlimited beam ammo. Board the gunship to refill beam ammo with the rest of Samus's supplies. The gunship and blue stations show **Beam Ammo Refill Completed** when they restore rounds. Current ammo and capacity are stored in the normal save slot.

## Editor settings

- **Patches → Lo Beam** sets starting ammo and how much expansions and enemy pickups grant. Small pickups restore 2 rounds by default and big pickups restore 3. Capacity tops out at 999.
- **Patches → Bombs Don't Open Doors** makes blue and unlocked grey doors ignore regular Morph Ball bombs. Power bombs still open yellow doors, and regular bombs still break bombable blocks.
- **Enemy Drop Rates** has **Sm Ammo** and **Big Ammo** weight columns while Lo Beam is enabled. Their blue pickups use the small and big energy drop animations. Each species gets a separate 255-point roll for beam pickups when Samus is below capacity and outside the critical-energy drop state. Seven common enemies have starter weights of 96 and 48.
- **Tile Properties → Add Item** offers visible, Chozo, and hidden Beam Ammo Expansions. Each uses the missile canister with a glowing blue orb and plays the item fanfare on pickup.
- **Add Station / Gate** stamps the refill station's 3×3 footprint around the selected tile. Select the center two tile rows above flat ground with space on both sides. The game draws and animates the two center tiles.
- **Lo Beam HUD & Reserve Removal** is a separate patch. It removes reserve pickups and reserve controls and adds the beam counter left of missiles when Lo Beam is enabled. Placed beam expansions and stations require the gameplay patch to build.

Permanent ammo-capacity expansions as enemy rewards are planned. The two blue enemy pickups in this project replenish current ammo.
