# Project status

Version 0.7.0. **Phases 1 (foundation), 2 (normal B.R.A.D.), 3 (B.R.A.D.-X), 4 (mind control), 5 (containment drones) and 6 (facility infrastructure) are complete. Phases 7 to 12 have not been started.**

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
| Doors and gates built by placing blocks and marking two corners; wrong shapes are refused with a reason; breaking one block takes the door apart | In-game tests with a simulated player |
| Doors open for people with access and for passing robots, never close on anyone, and stay shut while a loose dinosaur is within about five blocks | In-game tests |
| Robots plan their way through doors but not through locked ones | In-game test |
| Gates open for a dinosaur that is under control or being driven, and close behind it | In-game test with a controlled velociraptor |
| Airlocks never have both doors open | In-game test, checked every tick |
| Keycards, access levels, control panels, lockdown, warning lights and the emergency button | In-game tests with simulated players |
| Elevators built from any blocks: the car takes its blocks and passengers along and puts everything back; it turns around if a block is in the way | In-game tests with a cow |
| The ride itself: no teleporting, feet stay on the floor | Measured every tick in the game client, on a ride of twelve blocks |
| Industrial elevator | In-game test with a triceratops on nine by nine blocks |
| B.R.A.D. and B.R.A.D.-X call an elevator, ride it to another floor and come back without being told to | In-game tests |
| Doors beside a shaft open only while the car is there | In-game test |
| Doors, elevators and a running lockdown survive a restart | In-game test, dedicated server test |
| Facility page on the tablet and the floor selection | Inspected in game |

## Works, but not verified in game

- Driving species other than the velociraptor. Very large ones may struggle in tight spaces.
- Several B.R.A.D.-Xs driving one dinosaur together.
- Mind control of species other than those six, over long distances, and in rough terrain. A dinosaur that makes no progress for 30 seconds gives up, stays, and is logged.
- Mind control attacks by flying and swimming dinosaurs.
- Drone rings among trees and buildings, and around species other than those three.
- Drones, B.R.A.D.s and B.R.A.D.-Xs together on one real escape. Each kind was tested alone.
- Riding an elevator on a dedicated server with real network delay. The ride was measured in single player.
- Several people in one elevator.
- Drones taking an elevator. They use the same code as the B.R.A.D.s.
- Robots driving an escaped dinosaur home through a gate. Gates open for it, but the test used mind control.
- Turning on the spot, and looking at players.
- The crafting recipes load, but nobody has crafted them in game.
- Access levels with several players online. The rules are in place, but only an administrator has been tested.
- Search typing, list scrolling, and the approve and response-mode buttons.
- FPS with many robots on screen. That needs a real graphics card.

## Not built yet

- Dinosaurs are not taken into elevators by robots. That belongs to the coordinated recovery of phase 7.
- Swimming, flying and sleeping dinosaurs cannot be driven. Robots stay with them, and drones put fliers and swimmers to sleep inside the ring.
- Robot sounds are stand-ins from the base game.
- Areas are managed with `/mantah` commands. The boundary tool comes in a later phase.
- The tablet shows only pages with real content. The other planned pages arrive with their features.
- No original sounds, domes, map or holograms.
- From the infrastructure list: security barriers, robot storage bays, laboratory and research equipment. The transport truck from the reference pictures does not exist either.
- Doors are not yet tied to containment areas; that comes with paddock management in phase 9.

## Known limits

- Doors are at most 8 by 6 blocks, gates 24 by 16, and elevator cars 16 by 16 by 12.
- A door slides into the blocks beside it, so it needs a wall there to look right.
- Blocks with contents, such as chests, cannot ride in an elevator. Neither can connected doors.
- An elevator car keeps its passengers inside its outline, and does not know inner walls.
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
