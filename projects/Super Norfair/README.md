# Super Norfair

Super Norfair is a temperature-driven Super Metroid remix. In new exports, use
the Options screen's `HEAT` selector to choose a preset for each save file. The
game saves the selection immediately and shows it beneath that slot's play time
on the title screen.
In the **Environmental Damage** patch, you can edit the options menu label, drag
the presets to change their order, and choose the starting difficulty. New saves
start on **HOT** by default.

## Temperature presets

| Preset | Effect |
| --- | --- |
| WARM | 50% of the authored HOT rates; all regions are heated. |
| WARMER | 75% of HOT; all regions are heated. |
| HOT | Authored Super Norfair rates shown below. |
| HOTTER | Tuned late-region heat; lava and acid remain 125% of HOT. |
| HOTTEST | Lower Norfair reaches vanilla heat; lava and acid are 150% of HOT. |
| HELL | Lower Norfair exceeds vanilla heat; lava and acid are 200% of HOT. |
| NO HEAT | No heat, lava, or acid damage. |
| VANILLA | Native Super Metroid rates and native heated-room scope. |

Crateria and Blue Brinstar are capped at their HOT values on hotter presets
unless they have an explicit override. Green, Pink, and Red Brinstar are
independent and default to 25%, 50%, and 75% of the distance from the current
Blue value to the current Kraid value. This creates a smooth
Blue → Green → Pink → Red → Kraid progression while keeping every row editable.
For example, Upper Norfair heat is 3 energy/second on HOT, 7.5 on HOTTEST, and
10 on HELL. Lower Norfair reaches the vanilla 15-energy heat rate on HOTTEST
and rises to 20 on HELL. Damage uses fixed-point accumulation, so a small
difference may take a few seconds to become obvious on the HUD.

`VANILLA` controls hazard rates and scope only; Super Norfair's other gameplay
patches still apply.

## Damage tables

Values are base energy drained per second before Varia Suit protection.
Fractional values are accumulated using the game's fixed-point damage system,
so their displayed rates are approximate rather than one-time rounded hits.
These are the project's current per-preset tables; SMEDIT can customize each
WARM-through-HELL region/hazard value directly.

### NO HEAT

| Region | Heat | Lava | Acid |
| --- | ---: | ---: | ---: |
| Crateria | 0 | 0 | 0 |
| Blue Brinstar | 0 | 0 | 0 |
| Green Brinstar | 0 | 0 | 0 |
| Pink Brinstar | 0 | 0 | 0 |
| Red Brinstar | 0 | 0 | 0 |
| Kraid's Lair | 0 | 0 | 0 |
| Upper Norfair | 0 | 0 | 0 |
| Lower Norfair | 0 | 0 | 0 |
| Wrecked Ship | 0 | 0 | 0 |
| Maridia | 0 | 0 | 0 |
| Tourian | 0 | 0 | 0 |
| Ceres | 0 | 0 | 0 |
| Debug / Unused | 0 | 0 | 0 |

### VANILLA

These are the native Super Metroid rates. The heat rate applies only in rooms
that are heated in the original game; VANILLA does not heat every region.

| Region | Heat | Lava | Acid |
| --- | ---: | ---: | ---: |
| Crateria | 15 | 30 | 90 |
| Blue Brinstar | 15 | 30 | 90 |
| Green Brinstar | 15 | 30 | 90 |
| Pink Brinstar | 15 | 30 | 90 |
| Red Brinstar | 15 | 30 | 90 |
| Kraid's Lair | 15 | 30 | 90 |
| Upper Norfair | 15 | 30 | 90 |
| Lower Norfair | 15 | 30 | 90 |
| Wrecked Ship | 15 | 30 | 90 |
| Maridia | 15 | 30 | 90 |
| Tourian | 15 | 30 | 90 |
| Ceres | 15 | 30 | 90 |
| Debug / Unused | 15 | 30 | 90 |

### WARM

| Region | Heat | Lava | Acid |
| --- | ---: | ---: | ---: |
| Crateria | 0.5 | 2.5 | 2.5 |
| Blue Brinstar | 0.5 | 2.5 | 2.5 |
| Green Brinstar | 0.63 | 2.63 | 2.63 |
| Pink Brinstar | 0.75 | 2.75 | 2.75 |
| Red Brinstar | 0.88 | 2.88 | 2.88 |
| Kraid's Lair | 1 | 3 | 3 |
| Upper Norfair | 1.5 | 7.5 | 7.5 |
| Lower Norfair | 3 | 30 | 30 |
| Wrecked Ship | 2 | 15 | 15 |
| Maridia | 2.5 | 7.5 | 7.5 |
| Tourian | 5 | 127.5 | 127.5 |
| Ceres | 0.5 | 2.5 | 2.5 |
| Debug / Unused | 0.5 | 2.5 | 2.5 |

### WARMER

| Region | Heat | Lava | Acid |
| --- | ---: | ---: | ---: |
| Crateria | 0.75 | 3.75 | 3.75 |
| Blue Brinstar | 0.75 | 3.75 | 3.75 |
| Green Brinstar | 0.94 | 3.94 | 3.94 |
| Pink Brinstar | 1.13 | 4.13 | 4.13 |
| Red Brinstar | 1.31 | 4.31 | 4.31 |
| Kraid's Lair | 1.5 | 4.5 | 4.5 |
| Upper Norfair | 2.25 | 11.25 | 11.25 |
| Lower Norfair | 4.5 | 45 | 45 |
| Wrecked Ship | 3 | 22.5 | 22.5 |
| Maridia | 3.75 | 11.25 | 11.25 |
| Tourian | 7.5 | 191.25 | 191.25 |
| Ceres | 0.75 | 3.75 | 3.75 |
| Debug / Unused | 0.75 | 3.75 | 3.75 |

### HOT

| Region | Heat | Lava | Acid |
| --- | ---: | ---: | ---: |
| Crateria | 1 | 5 | 5 |
| Blue Brinstar | 1 | 5 | 5 |
| Green Brinstar | 1.25 | 5.25 | 5.25 |
| Pink Brinstar | 1.5 | 5.5 | 5.5 |
| Red Brinstar | 1.75 | 5.75 | 5.75 |
| Kraid's Lair | 2 | 6 | 6 |
| Upper Norfair | 3 | 15 | 15 |
| Lower Norfair | 6 | 60 | 60 |
| Wrecked Ship | 4 | 30 | 30 |
| Maridia | 5 | 15 | 15 |
| Tourian | 10 | 255 | 255 |
| Ceres | 1 | 5 | 5 |
| Debug / Unused | 1 | 5 | 5 |

### HOTTER

| Region | Heat | Lava | Acid |
| --- | ---: | ---: | ---: |
| Crateria | 1.1 | 5 | 5 |
| Blue Brinstar | 1.1 | 5 | 5 |
| Green Brinstar | 1.58 | 5.63 | 5.63 |
| Pink Brinstar | 2.05 | 6.25 | 6.25 |
| Red Brinstar | 2.53 | 6.88 | 6.88 |
| Kraid's Lair | 3 | 7.5 | 7.5 |
| Upper Norfair | 5 | 18.75 | 18.75 |
| Lower Norfair | 10 | 75 | 75 |
| Wrecked Ship | 6 | 37.5 | 37.5 |
| Maridia | 7.5 | 18.75 | 18.75 |
| Tourian | 12.5 | 318.75 | 318.75 |
| Ceres | 1.25 | 6.25 | 6.25 |
| Debug / Unused | 1.25 | 6.25 | 6.25 |

### HOTTEST

| Region | Heat | Lava | Acid |
| --- | ---: | ---: | ---: |
| Crateria | 1.2 | 5 | 5 |
| Blue Brinstar | 1.2 | 5 | 5 |
| Green Brinstar | 1.9 | 6 | 6 |
| Pink Brinstar | 2.6 | 7 | 7 |
| Red Brinstar | 3.3 | 8 | 8 |
| Kraid's Lair | 4 | 9 | 9 |
| Upper Norfair | 7.5 | 22.5 | 22.5 |
| Lower Norfair | 15 | 90 | 90 |
| Wrecked Ship | 8 | 45 | 45 |
| Maridia | 10 | 22.5 | 22.5 |
| Tourian | 15 | 382.5 | 382.5 |
| Ceres | 1.5 | 7.5 | 7.5 |
| Debug / Unused | 1.5 | 7.5 | 7.5 |

### HELL

| Region | Heat | Lava | Acid |
| --- | ---: | ---: | ---: |
| Crateria | 1.3 | 5 | 5 |
| Blue Brinstar | 1.3 | 5 | 5 |
| Green Brinstar | 2.48 | 6.75 | 6.75 |
| Pink Brinstar | 3.65 | 8.5 | 8.5 |
| Red Brinstar | 4.83 | 10.25 | 10.25 |
| Kraid's Lair | 6 | 12 | 12 |
| Upper Norfair | 10 | 30 | 30 |
| Lower Norfair | 20 | 120 | 120 |
| Wrecked Ship | 12 | 60 | 60 |
| Maridia | 15 | 30 | 30 |
| Tourian | 20 | 510 | 510 |
| Ceres | 2 | 10 | 10 |
| Debug / Unused | 2 | 10 | 10 |

## Damage-region room mapping

The mapping was audited against all 263 named room headers in the base ROM.
Crateria (34 rooms), Wrecked Ship (16), Maridia (56), Tourian (19), Ceres (6),
and Debug / Unused (1) use their native area directly. The shared Brinstar and
Norfair area indexes are divided as follows:

- **Blue Brinstar (6):** room indexes `$0E-$10`, `$18`, and `$1C-$1D`.
- **Green Brinstar (14):** `$00`, `$02-$07`, `$0D`, `$11-$14`, and `$1E-$1F`.
- **Pink Brinstar (12):** `$01`, `$08-$0C`, `$15-$17`, and `$19-$1B`.
- **Red Brinstar (12):** `$20-$29`, Sloaters Refill `$31`, and Red Brinstar
  Save `$37`.
- **Kraid's Lair (10):** Warehouse/Kraid `$2A-$2F`, Kraid Recharge `$32`, and
  Warehouse Entrance/Varia/Save `$34-$36`.
- **Upper Norfair (51):** `$00-$25` and `$27-$33`. Lava Dive `$25` stays Upper.
- **Lower Norfair (26):** Lower Norfair Elevator `$26` and `$34-$4C`.

This accounts for every named room: there are no unclassified Brinstar or
Norfair rooms. Crateria's statue rooms remain Crateria rather than being folded
into Kraid's Lair.

The Varia Suit still protects against heated rooms and halves lava/acid damage.
In this project, the Gravity Suit keeps its movement benefits but does not grant
heat protection, lava immunity, or environmental damage reduction.

## Other useful notes

- Spazer and Plasma can be equipped together.
- Shinesparks do not consume energy.
- Moonwalk is available.
- Reloading after death is faster.
- Loading a save in a heated room does not drain energy during Samus's
  appearance sequence; normal heat damage resumes when gameplay begins.
- The late-game Baby Metroid encounter is intentionally different. Go in curious.

Custom credits are included after completing the game.
