# Project status

Version 0.3.0. **Phases 1 (foundation) and 2 (normal B.R.A.D.) are complete. Phases 3 to 12 have not been started.**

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
| B.R.A.D. patrols: loops its route, walks around walls, skips a waypoint it cannot reach | In-game tests |
| B.R.A.D. guard post: comes back after being moved away | In-game test |
| Battery and charging: goes to a free station when low, docks, charges, is repaired, returns to work; two robots never share a station; gives up on one it cannot reach | In-game tests; a charging robot survives a server restart |
| Empty battery stops the robot, and it restarts once charged | In-game test |
| Tracking: sent by the security network, shadows the escaped dinosaur at a distance with red eyes and open jaw, then returns to its post | In-game test with a real velociraptor |
| Orders by hand: follow, guard, stand by, and an emergency charge with redstone; strangers are refused | In-game tests with a simulated player |
| Patrol Planner: marking, undoing, and giving a route to a robot | In-game test with a simulated player |
| Tablet orders for robots | In-game test with a simulated player |
| Placing robots and stations | In-game test with a simulated player |
| Reporting unregistered dinosaurs it sees, once each per day | In-game test |
| Charging station and patrol route display | Inspected in game |
| Server load | Average tick with 0 robots 0.2 ms, with 25 patrolling robots 0.9 ms, of 50 ms available (CI machine, small room) |
| B.R.A.D. unit number, name, renaming with a name tag, removal when destroyed | In-game test |

## Works, but not verified in game

- Turning on the spot, and looking at players.
- The crafting recipes load, but nobody has crafted them in game.
- Access levels with several players online. The rules are in place, but only an administrator has been tested.
- Search typing, list scrolling, and the approve and response-mode buttons.
- FPS with many robots on screen. That needs a real graphics card.

## Not built yet

- A B.R.A.D. tracks an escaped dinosaur but cannot bring it home. Herding needs the B.R.A.D.-X and the drones.
- Robots do not open doors yet; doors come in phase 6.
- B.R.A.D. sounds are stand-ins from the base game.
- B.R.A.D.-Xs and drones do not exist. Tests use stand-ins.
- Dinosaurs and areas are managed with `/mantah` commands. Collars, chips and the boundary tool come in later phases.
- The tablet shows only pages with real content. The other planned pages arrive with their features.
- No original sounds, building blocks, doors, domes, map, holograms or mind control.

## Known limits

- One facility per world.
- Containment areas are boxes.
- Jurassic Reborn 1.4.2 needs JEI on the client. Its metadata marks JEI optional in a way NeoForge ignores.
- CI renders in software, so its screenshots say nothing about FPS. That needs a real graphics card.
