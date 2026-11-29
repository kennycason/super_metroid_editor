# Super Norfair

Super Norfair is a temperature-driven Super Metroid remix. Choose a
`TEMPERATURE` for each save file from the Options screen; the selected preset is
saved immediately and appears beneath that slot's play time on the title screen.

## Temperature presets

| Preset | Effect |
| --- | --- |
| ZERO | No heat, lava, or acid damage. |
| VANILLA | Native Super Metroid rates and native heated-room scope. |
| WARM | 50% of the authored HOT rates; all regions are heated. |
| WARMER | 75% of HOT; all regions are heated. |
| HOT | Authored Super Norfair rates shown below. |
| HOTTER | 125% of HOT. |
| HOTTEST | 150% of HOT. |
| HELL | 200% of HOT. |

Crateria and ordinary Brinstar are capped at their HOT values on the hotter
presets to protect the early game. Kraid's Lair has its own row and scales like
the later regions. For example, Upper Norfair heat is 3 energy/second on HOT,
about 4.5 on HOTTEST, and 6 on HELL. Damage uses fixed-point accumulation, so a
small difference may take a few seconds to become obvious on the HUD.

`VANILLA` controls hazard rates and scope only; Super Norfair's other gameplay
patches still apply.

## Damage tables

Values are base energy drained per second before Varia Suit protection.
Fractional values are accumulated using the game's fixed-point damage system,
so their displayed rates are approximate rather than one-time rounded hits.
These are the project's current per-preset tables; SMEDIT can customize each
WARM-through-HELL region/hazard value directly.

### ZERO

| Region | Heat | Lava | Acid |
| --- | ---: | ---: | ---: |
| Crateria | 0 | 0 | 0 |
| Brinstar | 0 | 0 | 0 |
| Kraid's Lair | 0 | 0 | 0 |
| Upper Norfair | 0 | 0 | 0 |
| Lower Norfair | 0 | 0 | 0 |
| Wrecked Ship | 0 | 0 | 0 |
| Maridia | 0 | 0 | 0 |
| Tourian | 0 | 0 | 0 |
| Ceres | 0 | 0 | 0 |

### VANILLA

These are the native Super Metroid rates. The heat rate applies only in rooms
that are heated in the original game; VANILLA does not heat every region.

| Region | Heat | Lava | Acid |
| --- | ---: | ---: | ---: |
| Crateria | 15 | 30 | 90 |
| Brinstar | 15 | 30 | 90 |
| Kraid's Lair | 15 | 30 | 90 |
| Upper Norfair | 15 | 30 | 90 |
| Lower Norfair | 15 | 30 | 90 |
| Wrecked Ship | 15 | 30 | 90 |
| Maridia | 15 | 30 | 90 |
| Tourian | 15 | 30 | 90 |
| Ceres | 15 | 30 | 90 |

### WARM

| Region | Heat | Lava | Acid |
| --- | ---: | ---: | ---: |
| Crateria | 0.5 | 2.5 | 2.5 |
| Brinstar | 0.5 | 2.5 | 2.5 |
| Kraid's Lair | 1 | 3 | 3 |
| Upper Norfair | 1.5 | 7.5 | 7.5 |
| Lower Norfair | 3 | 30 | 30 |
| Wrecked Ship | 2 | 15 | 15 |
| Maridia | 2.5 | 7.5 | 7.5 |
| Tourian | 5 | 127.5 | 127.5 |
| Ceres | 0.5 | 2.5 | 2.5 |

### WARMER

| Region | Heat | Lava | Acid |
| --- | ---: | ---: | ---: |
| Crateria | 0.75 | 3.75 | 3.75 |
| Brinstar | 0.75 | 3.75 | 3.75 |
| Kraid's Lair | 1.5 | 4.5 | 4.5 |
| Upper Norfair | 2.25 | 11.25 | 11.25 |
| Lower Norfair | 4.5 | 45 | 45 |
| Wrecked Ship | 3 | 22.5 | 22.5 |
| Maridia | 3.75 | 11.25 | 11.25 |
| Tourian | 7.5 | 191.25 | 191.25 |
| Ceres | 0.75 | 3.75 | 3.75 |

### HOT

| Region | Heat | Lava | Acid |
| --- | ---: | ---: | ---: |
| Crateria | 1 | 5 | 5 |
| Brinstar | 1 | 5 | 5 |
| Kraid's Lair | 2 | 6 | 6 |
| Upper Norfair | 3 | 15 | 15 |
| Lower Norfair | 6 | 60 | 60 |
| Wrecked Ship | 4 | 30 | 30 |
| Maridia | 5 | 15 | 15 |
| Tourian | 10 | 255 | 255 |
| Ceres | 1 | 5 | 5 |

### HOTTER

| Region | Heat | Lava | Acid |
| --- | ---: | ---: | ---: |
| Crateria | 1 | 5 | 5 |
| Brinstar | 1 | 5 | 5 |
| Kraid's Lair | 2.5 | 7.5 | 7.5 |
| Upper Norfair | 3.75 | 18.75 | 18.75 |
| Lower Norfair | 7.5 | 75 | 75 |
| Wrecked Ship | 5 | 37.5 | 37.5 |
| Maridia | 6.25 | 18.75 | 18.75 |
| Tourian | 12.5 | 318.75 | 318.75 |
| Ceres | 1.25 | 6.25 | 6.25 |

### HOTTEST

| Region | Heat | Lava | Acid |
| --- | ---: | ---: | ---: |
| Crateria | 1 | 5 | 5 |
| Brinstar | 1 | 5 | 5 |
| Kraid's Lair | 3 | 9 | 9 |
| Upper Norfair | 4.5 | 22.5 | 22.5 |
| Lower Norfair | 9 | 90 | 90 |
| Wrecked Ship | 6 | 45 | 45 |
| Maridia | 7.5 | 22.5 | 22.5 |
| Tourian | 15 | 382.5 | 382.5 |
| Ceres | 1.5 | 7.5 | 7.5 |

### HELL

| Region | Heat | Lava | Acid |
| --- | ---: | ---: | ---: |
| Crateria | 1 | 5 | 5 |
| Brinstar | 1 | 5 | 5 |
| Kraid's Lair | 4 | 12 | 12 |
| Upper Norfair | 6 | 30 | 30 |
| Lower Norfair | 12 | 120 | 120 |
| Wrecked Ship | 8 | 60 | 60 |
| Maridia | 10 | 30 | 30 |
| Tourian | 20 | 510 | 510 |
| Ceres | 2 | 10 | 10 |

The Varia Suit still protects against heated rooms and halves lava/acid damage.
In this project, the Gravity Suit keeps its movement benefits but does not grant
heat protection, lava immunity, or environmental damage reduction.

## Other useful notes

- Spazer and Plasma can be equipped together.
- Shinesparks do not consume energy.
- Moonwalk is available.
- Reloading after death is faster.
- The late-game Baby Metroid encounter is intentionally different. Go in curious.

Custom credits are included after completing the game.
