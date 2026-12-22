# Project status

Version 0.2.0. **Phase 1 (foundation) is complete. Phase 2 (normal B.R.A.D.) is in progress. Phases 3 to 12 have not been started.**

"Verified" below means CI checked it in a running game or server, not just that it compiled.

## Works

| Feature | How it was verified |
|---|---|
| Build with every dependency at the planned version | CI build; versions read from the jars |
| Jurassic Reborn integration: species, position, health, growth, sleep, carcass, size | In-game test reads all 112 species in Jurassic Reborn 1.4.2 |
| Tranquilizing a dinosaur through the gateway | In-game test on a velociraptor |
| Dinosaur registry with numbers and names | In-game test |
| Containment areas, escape and return detection | In-game test, dedicated server test |
| Security network: assignment, battery limits, replacement, backup requests, approval, stand down | 15 unit tests; full escape and return in game with stand-in units |
| Saving and restoring the facility, including an escape in progress | Dedicated server restarted mid-escape |
| Command tablet: dashboard, dinosaurs, units, alerts, paddocks, activity, search | Inspected in game at three window sizes; layout tested at all sizes from 320x240 GUI pixels |
| Tablet actions reaching the server | A real click stands units down in game |
| B.R.A.D. model, texture and icon | Inspected in game from the front, side, back and three-quarter view |
| B.R.A.D. animations: idle, walk, run, sit, charge, open jaw | Inspected in game; tests confirm its walking and running speeds match the animations, so planted feet do not slide |
| B.R.A.D. unit number, name, renaming with a name tag, removal when destroyed | In-game test |

## Works, but not verified in game

- B.R.A.D. orders by hand: use it to make it follow or stay, sneak and use it to make it sit or stand.
- B.R.A.D. following (it walks, and runs when far behind), turning on the spot, and looking at players.
- B.R.A.D. alert state: red eyes and an open jaw within 32 blocks of an escaped dinosaur.
- Placing a B.R.A.D. from its item. It has no crafting recipe yet; take it from the creative tab.
- Access levels with several players online. The rules are in place, but only an administrator has been tested.
- Search typing, list scrolling, and the approve and response-mode buttons.
- The tablet recipe (iron, glass pane, redstone, compass).
- Very large facilities. Nothing has been load tested yet; the plan's tests with 1 to 25 units need real robots.

## Not built yet

- B.R.A.D.s do not patrol, guard, track dinosaurs or answer escapes yet, so the network lists them as on standby and does not assign them.
- The B.R.A.D. battery is saved and shown but never drains, and there are no charging stations. Its charging pose exists and waits for them.
- B.R.A.D. sounds are stand-ins from the base game.
- B.R.A.D.-Xs and drones do not exist. Tests use stand-ins.
- Dinosaurs and areas are managed with `/mantah` commands. Collars, chips and the boundary tool come in later phases.
- The tablet shows only pages with real content. The other planned pages arrive with their features.
- No sounds, blocks, doors, domes, map, holograms or mind control.

## Known limits

- One facility per world.
- Containment areas are boxes.
- Jurassic Reborn 1.4.2 needs JEI on the client. Its metadata marks JEI optional in a way NeoForge ignores.
- CI renders in software, so its screenshots say nothing about FPS. That needs a real graphics card.
