# Project status

Version 0.1.0. **Phase 1 (foundation) is complete. Phases 2 to 12 have not been started.**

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

## Works, but not verified in game

- Access levels with several players online. The rules are in place, but only an administrator has been tested.
- Search typing, list scrolling, and the approve and response-mode buttons.
- The tablet recipe (iron, glass pane, redstone, compass).
- Very large facilities. Nothing has been load tested yet; the plan's tests with 1 to 25 units need real robots.

## Not built yet

- No robots or drones exist. The security network is ready for them, and tests use stand-ins.
- Dinosaurs and areas are managed with `/mantah` commands. Collars, chips and the boundary tool come in later phases.
- The tablet shows only pages with real content. The other planned pages arrive with their features.
- No sounds, blocks, doors, domes, map, holograms or mind control.

## Known limits

- One facility per world.
- Containment areas are boxes.
- Jurassic Reborn 1.4.2 needs JEI on the client. Its metadata marks JEI optional in a way NeoForge ignores.
- CI renders in software, so its screenshots say nothing about FPS. That needs a real graphics card.
