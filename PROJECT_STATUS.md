# Project status

Version 0.6.0. **Phases 1 (foundation), 2 (normal B.R.A.D.), 3 (B.R.A.D.-X), 4 (mind control) and 5 (containment drones) are complete. Phases 6 to 12 have not been started.**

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
| B.R.A.D.-X model, icon, charging station, and animations: idle, walk, gallop on all fours, sit, charge, open jaw, EMP blast | Inspected in game; tests confirm its speeds match the animations, and its script fails if a planted foot or hand slides |
| B.R.A.D.-X drives an escaped dinosaur back into its area, then lets it go | In-game test with a real velociraptor using its own AI, on open ground |
| B.R.A.D.-X protects the person it follows: fires an EMP pulse from its mouth that electrifies attackers, puts dinosaurs to sleep without hurting them, and passes through people | In-game tests with a simulated player |
| B.R.A.D.-X uses only its own type of station | In-game test |
| Control chip: goes only into a sleeping dinosaur, needs security access, registers the dinosaur, comes out again | In-game test with a simulated player |
| Controlled dinosaurs go where they are sent and stay there, against their own AI | In-game tests with a velociraptor, compsognathus, triceratops, tyrannosaurus, pteranodon (flying) and megapiranha (swimming) |
| Follow, sleep, wake and release; natural behavior returns a few seconds after release or switching the chip off | In-game tests |
| Attacking one designated creature, leaving bystanders alone, then staying | In-game test with a velociraptor |
| Control remote: selecting several dinosaurs, sending the group, refusing people as targets | In-game test with a simulated player |
| Emergency stop: every chipped dinosaur sleeps, even with its chip off | In-game test |
| Controlled dinosaurs raise no escape alarm; taking control ends one; releasing outside the paddock starts one; "Go home" | In-game test |
| Chips and orders survive a restart | In-game test, dedicated server test |
| Mind control page | Inspected in game at three window sizes |
| Drone model, icon, dock, and animations: hover, spinning rotors, landed, barrier emitters, leaning forward in flight | Inspected in game |
| Drones take off, hover without drifting, land to stand by, sink gently when out of power, follow a person, patrol, and find the opening in a wall | In-game tests |
| Drone docking and charging, and the return to its post | In-game test |
| Four drones surround an escaped dinosaur, close the barrier, and move home with it inside; the ring then breaks up | In-game tests with a velociraptor and a triceratops using their own AI |
| A ring closes the gap by itself when a drone is lost | In-game test, going from four drones to three |
| Tranquilizer gas on a dinosaur that hunts a person or a robot | In-game test with a velociraptor and a simulated player; the gas on a tyrannosaur inspected in game |
| Blinking orange barriers, and rings that fit the size of the dinosaur | Inspected in game around a tyrannosaur |

## Works, but not verified in game

- Driving species other than the velociraptor. Very large ones may struggle in tight spaces.
- Several B.R.A.D.-Xs driving one dinosaur together.
- Mind control of species other than those six, over long distances, and in rough terrain. A dinosaur that makes no progress for 30 seconds gives up, stays, and is logged.
- Mind control attacks by flying and swimming dinosaurs.
- Drone rings among trees and buildings, and around species other than those three.
- Drones, B.R.A.D.s and B.R.A.D.-Xs together on one real escape. Each kind was tested alone.
- Turning on the spot, and looking at players.
- The crafting recipes load, but nobody has crafted them in game.
- Access levels with several players online. The rules are in place, but only an administrator has been tested.
- Search typing, list scrolling, and the approve and response-mode buttons.
- FPS with many robots on screen. That needs a real graphics card.

## Not built yet

- Escaped dinosaurs are driven home only if there is an open way in. Automatic gates come in phases 6 and 7; until then the log says when a robot is stuck.
- Swimming, flying and sleeping dinosaurs cannot be driven. Robots stay with them, and drones put fliers and swimmers to sleep inside the ring.
- Robots do not open doors yet; doors come in phase 6.
- Robot sounds are stand-ins from the base game.
- Areas are managed with `/mantah` commands. The boundary tool comes in a later phase.
- The tablet shows only pages with real content. The other planned pages arrive with their features.
- No original sounds, building blocks, doors, domes, map or holograms.

## Known limits

- Sending a group with the control remote failed once in CI: one raptor stopped short of its place. About twenty repeats passed, and the cause is not known.
- The barrier works on the dinosaur's mind, not as a wall: the dinosaur inside goes where the drones drive it. People and other animals can walk through it.
- Drones are two blocks wide with their rotors and need openings of that size.
- A ring needs at least three drones.
- A controlled dinosaur stops where its chunk unloads and continues when it loads again. No chunks are force-loaded.
- The remote cannot order an attack on a chipped dinosaur, because using it on one selects it.
- Chips need a dinosaur that is asleep: naturally, or from a tranquilizer or an EMP blast. In creative mode they always work.
- One facility per world.
- Containment areas are boxes.
- The B.R.A.D.-X is 2.4 blocks tall and needs passages three blocks high.
- Jurassic Reborn 1.4.2 needs JEI on the client. Its metadata marks JEI optional in a way NeoForge ignores.
- CI renders in software, so its screenshots say nothing about FPS. That needs a real graphics card.
