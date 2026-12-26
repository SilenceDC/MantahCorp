# Project status

Version 1.7.0. **Phases 14 (laboratory, robot workshop, building costs), 15 (living dinosaurs), 16 (vehicles, with convoys) and 17 (air and sea) are complete.** Phase 18 (final testing) comes next. Hacking was taken out of the plan. So are **phases 1 (foundation), 2 (normal B.R.A.D.), 3 (B.R.A.D.-X), 4 (mind control), 5 (containment drones), 6 (facility infrastructure), 7 (autonomous security network), 8 (artificial biome domes), 9 (tracking and paddocks), 9.5 (dinosaur medical care), 10 (complete command tablet and security command center), 11 (quality improvements), 12 (final testing) and 13 (settings, feeding, supply plane, power, two more climates).**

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
| Eight vehicles: models, icons, windows to look through, wheels and tracks that turn as far as the car rolls, lamps at night | Inspected in game from both sides, from inside and at night |
| Driving by hand | A real client drives the Monarch and the snowmobile with the keys, and the server follows; speeds in unit tests |
| Placing, painting, seats, packing up, and saving vehicles | In-game test with all eight |
| Cars that drive by themselves: around walls, through gates, by elevator, over a bridge, up and down hills, through a corridor and an airlock into a dome, 430 blocks into land that is not loaded; the driver takes over; they give up when there is no way | In-game tests, elevator and hills repeated 15 times; "Drive to..." with real clicks on the tablet |
| Convoys of cars with B.R.A.D.s and drones beside them: around a wall, through a narrow passage and parked in a row, side by side, by elevator one after the other, and behind a car a person drives | In-game tests, row and elevator repeated 8 times; a convoy of eight inspected in game |
| Buoys: a wall that a swimmer cannot cross although it tries for 25 seconds, a gate, the area inside, saving | In-game test with a megapiranha, repeated 5 times; unit test; walls and chains inspected in game with a mosasaurus behind them |
| Water drones: two of them bring an escaped swimmer back through the closed wall; docking and charging under water, rounds and patrols without leaving the water | In-game tests, repeated 8 and 3 times |
| Patrol boat and submarine: placing on water, floating, keeping depth, air for people inside | In-game tests; a real client drives both with the keys, dives and comes up |
| Aviaries: a net that keeps a pteranodon and lets rain and light in | In-game test for 75 seconds of free flight; inspected in game |
| Shock collars: one shock at the border, back by itself, no other shock before it has healed, no alarm outside its area; also in the air | In-game tests with a velociraptor and a pteranodon, repeated 8 times; unit test that no number of shocks kills |
| Convoys wait at an elevator until everybody is through | In-game test with three cars, a B.R.A.D. and a goal far behind the elevator, repeated 6 times |
| Floors on the map, and sending a car to one of them | Inspected in game with two floors in a hill; in-game test of the order; unit test for the steps from floor to floor |
| Parking the way somebody chose, and dragging the map without choosing a place | In-game test; real clicks and drags on the tablet |
| Moods, climate preference, character tests, play, training, calling home, and outbreaks | Unit tests for what bothers them; in-game tests, with test, recall and outbreak repeated 12 times; Behavior page inspected |
| A B.R.A.D. that a person chose looks after a feeding station | In-game test with another one standing closer |
| Server load | Average tick with 0 robots 0.2 ms, with 25 patrolling robots 0.9 ms, of 50 ms available (CI machine, small room) |
| B.R.A.D. unit number, name, renaming with a name tag, removal when destroyed | In-game test |
| B.R.A.D.-X model, icon, charging station, and animations: idle, walk, gallop on all fours, sit, charge, open jaw, EMP blast | Inspected in game; tests confirm its speeds match the animations, and its script fails if a planted foot or hand slides |
| B.R.A.D.-X drives an escaped dinosaur back into its area, then lets it go | In-game test with a real velociraptor using its own AI, on open ground |
| B.R.A.D.-X protects the person it follows: fires an EMP pulse from its mouth that electrifies attackers, puts dinosaurs to sleep without hurting them, and passes through people | In-game tests with a simulated player |
| B.R.A.D.-X uses only its own type of station | In-game test |
| Control chip: goes only into a sleeping dinosaur, needs security access, registers the dinosaur, comes out again | In-game test with a simulated player |
| Controlled dinosaurs go where they are sent and stay there, against their own AI | In-game tests with a velociraptor, compsognathus, triceratops, tyrannosaurus, pteranodon (flying) and megapiranha (swimming) |
| Follow, sleep, wake and release; natural behavior returns a few seconds after release or switching the chip off | In-game tests |
| Orders and driving also work at the hour a dinosaur wants to sleep | In-game tests with a triceratops at night |
| Attacking one designated creature, leaving bystanders alone, then staying | In-game test with a velociraptor |
| Control remote: selecting several dinosaurs, sending the group without crossing each other's way, refusing people as targets | In-game test with a simulated player, repeated 200 times |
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
| Industrial elevator; an animal does not continue its old way over the edge of the new floor | In-game test with a triceratops on nine by nine blocks, repeated 80 times |
| B.R.A.D. and B.R.A.D.-X call an elevator, ride it to another floor and come back without being told to | In-game tests |
| Doors beside a shaft open only while the car is there | In-game test |
| Doors, elevators and a running lockdown survive a restart | In-game test, dedicated server test |
| Facility page on the tablet and the floor selection | Inspected in game |
| All units on one escape: B.R.A.D.s, a B.R.A.D.-X, four drones and a manned transporter bring an awake raptor home through a gate, then return to their posts | In-game test in a hall of forty by forty blocks |
| Transporter: model, turning wheels, lights, transport bay | Inspected in game |
| Robots go to the airlock of a dome from any side, in and out, and around domes that are in the way: B.R.A.D., B.R.A.D.-X and drone through the small one, transporter through the large one | In-game tests that start on the side without an entrance; unit test with thousands of ways around domes of six sizes |
| Dinosaurs that are driven or controlled find the large airlock too | In-game tests with a velociraptor from the side without an entrance |
| The transporter drives itself and takes jobs from the security network without a driver; a person can take the wheel at any time, and where they park it becomes its place | In-game tests; out of a dome, around it, and back with a sleeping velociraptor |
| Order by hand: bring a dinosaur to a place on the map or to oneself. Drones surround and lead it, a B.R.A.D.-X alone does it if there are not enough drones, and a transporter carries it if it sleeps. It does not count as escaped there | In-game tests with a velociraptor: four drones (repeated 5 times) and a transporter |
| Order by hand: put a dinosaur to sleep, with the EMP of a B.R.A.D.-X or the gas of one drone | In-game tests with a velociraptor, also for the access rights |
| A B.R.A.D. can be assigned as driver, climbs on, drives patrols, and leaves with its next order | In-game test |
| A person can drive the transporter | Driven with real key presses in the game client |
| Loading and unloading with the winch, without teleporting; the patient stays asleep and heals on the truck | In-game test with a triceratops |
| A dinosaur found asleep outside its area raises no alarm; a transporter fetches it, through a gate, and a free B.R.A.D. goes along | In-game test with a velociraptor; a tyrannosaur in the game client |
| A dinosaur that is to be carried home to another floor is put to sleep, loaded, and taken down by elevator | In-game test with a velociraptor and four drones |
| A dome whose airlock can only be reached through a corridor under it and an elevator: the truck drives through, calls the car, and goes straight in, also when it starts in the lobby. A B.R.A.D. goes along all the way | In-game tests with a sleeping velociraptor |
| A dinosaur that can walk is led there by drones, on foot through the corridor, up the elevator and through the airlock, without being put to sleep | In-game test with a parasaurolophus |
| Robots do not stand in the way of a car that wants to come, and get out of the pit of a shaft | In-game tests, among them fifty rides with a patient |
| Robots and led dinosaurs find the way through a whole facility: corridors, stairs, doors, airlocks and several elevators, also when a wrong way looks shorter | Unit tests on an island with a cellar, stairs, a corridor of 140 blocks and two elevators; the same search was run on the map of a real world; in-game test with a B.R.A.D. that starts beside stairs |
| A walk of two hundred blocks with nobody near, to land that is not loaded yet | In-game test |
| Area patrol: a B.R.A.D. walks around in a paddock by itself and reports dinosaurs that are hurt or do not belong there | In-game test with a triceratops and a parasaurolophus |
| A dinosaur near an open edge upstairs, which may jump down at any moment, is brought home either way | In-game test with a velociraptor and four drones, repeated 120 times |
| Units that are no longer needed are sent home early, and called again if the dinosaur wakes up | Unit test |
| Every containment area can have its own response: automatic, ask first, or like the rest of the facility | In-game test |
| Dome planner: outline in the world, radius, height, entrances, direction, build | Used by the game client the way a player does |
| Domes build themselves, a limited number of blocks per tick, and are closed all around | In-game test walks through every free block inside; unit test for many sizes; 0.6 ms per tick on average for a radius of 17 (CI machine) |
| Trees in the way of a dome are removed whole; anything people built stays | In-game test |
| Underground domes dig their own room and hold back water and sand | In-game test in solid stone; light and sky inspected in game |
| Airlocks of a dome, up to a transporter bringing a sleeping dinosaur in | In-game test with a velociraptor |
| Support bars of a dome, put in and taken out at any time; off unless asked for | In-game test |
| Hidden doors: nothing to see from a distance, a thin outline up close. They open at a touch from inside and with the wall panel from the tunnel, and by themselves for robots; the sky slides aside with the leaves | Inspected in game; the touch in an in-game test with a simulated player |
| Hexagons show only while the climate changes and around a hidden door | Inspected in game |
| Taking a dome down again | In-game test, dedicated server test |
| A dome is also a containment area with the same name | In-game test |
| Artificial sky with sun, moon, stars, clouds, and a landscape for each climate; panels light up and change one by one | Inspected in game in every climate |
| Rain, thunderstorm, snow, blizzard and sandstorm in a dome, with their own light and fog | Inspected in game |
| Real rain outside while it is dry and clear in the dome, and the other way around | Inspected in game |
| Climate screen: landscape, weather, temperature, humidity, light, time | Inspected at three window sizes; layout tested at all sizes; the weather button checked against the server |
| Domes page on the tablet | Inspected at three window sizes |
| Several domes with their own climates, saved and loaded | In-game test, dedicated server test |
| No monsters appear in domes at night | In-game test |
| Tracking implant: goes only into a sleeping dinosaur, needs staff access, comes out again; a control chip sends as well | In-game test with a simulated player |
| Trail of where a dinosaur has been, up to 120 points six blocks apart, saved | Unit test, in-game test; drawn in the profile |
| Alarm when a transmitter falls silent although everything around its last place is loaded, and a note when it sends again | In-game test: a dinosaur removed without a trace, then put back |
| Map on the tablet: the ground as far as the client has seen it, borders, domes, units, tracked dinosaurs, search, drag and zoom | Inspected in game at three window sizes; the arithmetic in a unit test |
| Dinosaur profile: turning figure, health, growth, area, sleep, tracker, chip, trail, rename, move to another area | Inspected at two window sizes; layout tested at all sizes; rights checked in game |
| Boundary Tool: mark two corners, choose name and height, see all borders nearby | Used by the game client the way a player does; rights, sizes and names in an in-game test |
| Paddock screen: residents, doors that belong to it, response, lockdown, rename, remove | Inspected at two window sizes; in-game test |
| Doors in the border of an area belong to it by themselves | In-game test |
| Lockdown of one area shuts only its own doors; security and robots still get through | In-game test with simulated players |
| Deceased dinosaurs are taken off the list, one or all, on the tablet, in their profile and in the command center; one that lives cannot be | In-game test with three velociraptors, also for the access rights |
| Transfer to another area: a transporter fetches the dinosaur, without an alarm | In-game test with a sleeping velociraptor |
| The area of a dome ends at its glass | In-game test |
| Holograms in domes: one panel for each dinosaur that lives there or is there, blue when present, grey with a red sign when not; they unfold one by one and can be switched off | Inspected in game, also in a thunderstorm; what they show in an in-game test |
| Trackers, area lockdowns and linked doors survive a restart | In-game test, dedicated server test |
| Veterinary scanner: health, food, water, age, growth, sleep, illnesses, tracker, chip, and what to do; a ring of light goes over the dinosaur | In-game test with a velociraptor and a triceratops against the real values; used by the game client the way a player does; result inspected at three window sizes, layout tested at all sizes |
| Medicine injector: heals over 20 seconds, ends poison, needs staff access and medicine, wastes none on healthy dinosaurs | In-game test with simulated players |
| Treatment bays of any size from 5 by 9 blocks, connected by marking two corners, turned around, and taken apart when the floor breaks | In-game test |
| A hurt dinosaur is noticed, examined by a B.R.A.D. and treated on the spot if the wound is light | In-game test with a velociraptor |
| A seriously hurt one is put to sleep, loaded, driven through a gate into the bay between platforms, treated slowly by the arms with medicine from the cabinet, and brought home; everybody goes back to their place | In-game tests with a velociraptor and a triceratops using their own AI; the whole way with a triceratops in the game client |
| The bay on another floor, with the truck in the elevator both ways | In-game test with a velociraptor |
| Several patients at once with one bay and one truck | In-game test with a velociraptor and a dilophosaurus |
| Manual approval, calling it off, and the access rights | In-game test with simulated players |
| Quarantine: transport into the area, doors only for security and robots, the panel, the note when it may leave, and the way home | In-game test with a velociraptor |
| Chips and escapes come before medical care | In-game test |
| Treatment arms that reach for the patient, the monitor with heartbeat, and the rest of the equipment | Inspected in game; the joints in a unit test |
| Medical page | Inspected at three window sizes |
| Cases, bays, history and the purpose of areas survive a restart | In-game test, dedicated server test |
| Command screens join by themselves: 1x1, 5x3, 10x6, 8x8 and 20x20, longer walls and other shapes divided, blocks taken out and put back | In-game test; unit test with every size up to 20x20 and 400 random shapes; those five sizes inspected in game |
| One picture per wall, whatever its size | Unit test of every size; 59 to 63 FPS in front of a 20x20 wall in software rendering |
| Console: opens the nearest or the connected screen, needs staff access, changes what the wall shows, ends with Shift or by walking away | In-game test with simulated players; used by the game client the way a player does |
| Seven pages: overview, live map, fleet, cameras, emergency, domes, dinosaurs | Inspected in game at three window sizes and on walls; layout tested at all sizes |
| Map: patrol points set by clicking, unit renamed by typing | Done with clicks and keys in the game client |
| Moving, patrolling and standing by as a group of B.R.A.D.s, a B.R.A.D.-X and a drone, spread out at the place | In-game test |
| Dispatching chosen units, calling one back, reinforcements, and approval by sending somebody | 3 unit tests and an in-game test, also for the access rights |
| Requesting a truck for a dinosaur that could walk: a drone or a B.R.A.D.-X puts it to sleep, and it is carried home | In-game tests with a velociraptor, repeated 20 times |
| Two drones without enough others to surround a dinosaur fetch it from a wall with the truck | In-game test |
| Cameras: only on walls and ceilings, turning, limits, names, range, alerts, no view through walls but through glass | In-game test |
| Camera pictures show what is really there, and cost nothing when nobody watches | In-game test that looks for a triceratops in the picture; inspected in game |
| Incident history, species database, robot service records, and access given on the tablet | In-game test; pages inspected at three window sizes |
| Cameras, screens and records survive a restart, and older save files can still be read | In-game test, dedicated server test |
| Security barriers: down in daily use, up for an escape or a lockdown, hold a loose raptor back, let robots through | In-game tests |
| Storage bays: robots keep name, number, battery and orders, also when saved; the tablet calls them out; nobody is lost if the bay is broken | In-game tests |
| Storage bays send help by themselves when an incident is short of units, and take it back afterwards | In-game test with a raptor |
| Walls of drones: any open or closed shape with up to 20 drones, stop dinosaurs and their bites, let robots and people through, close the gap when a drone is lost | Unit tests; in-game tests with a raptor pushed against it and one hunting inside it; inspected in game |
| Working the wall without a window: pointer from a console, crosshair, clicking and typing | Done in the game client; server checks in an in-game test; two real players at once |
| Live camera pictures | Inspected in game |
| Finished jar on a normal NeoForge server with two real players: access, tablets, two consoles, wall of drones, elevator, leaving and coming back, restart | `tools/multiplayer_test.py` in CI |
| All 112 species can be registered, put to sleep and chipped | In-game test |
| Four escapes at once with 25 robots, repeated 13 times | In-game test |
| Server load with 3 domes, 30 dinosaurs, 25 patrolling robots and 20 drones in a wall | About 2 ms of 50 ms per tick (CI machine) |
| Robots stop a loose dinosaur that hunts another one, if they can reach it | In-game test |
| Rounds: robots look after doors, cameras, consoles and paddocks by themselves and share the places | In-game test with two B.R.A.D.s |
| A sleeping pteranodon is fetched and brought home by truck | In-game test |
| More detailed robots with light strips, a look around while idle, and leaning into turns | Inspected in game |
| 39 original sounds in 53 files made by `tools/make_sounds.py` | Checked by script, not by ear |
| Hungry dinosaurs go to a station and a trough of their own area, eat only what their species eats, and use up portions by size | In-game tests with a raptor; diets of a triceratops and a tyrannosaurus read from Jurassic Reborn; unit test for portions |
| No gate opens for a dinosaur on its way to a meal, even with the station right beside it | In-game test, checked every tick |
| B.R.A.D.s fill stations, cabinets and generators from a depot, and nothing gets lost | In-game tests |
| Supply plane: finds water, flies in, lands, unloads, leaves, and refuses dry land, strangers and full depots | In-game tests; unit test for every tick of the way at 23 distances; inspected in game |
| Settings: who may change them, saved, and every value reachable | In-game test, unit test, dedicated server test |
| Power grids: cables cut and joined, fuel, batteries, blackouts | In-game tests, unit tests, dedicated server test |
| Solar panels: together without cable, by the height of the sun, not under a roof, not at night | In-game test, unit test |
| In a blackout doors open only by hand, barriers fall, chargers stop | In-game tests with a simulated player and a B.R.A.D. |
| Foggy swamp and redwood forest, fog as weather | Inspected in game |
| Laboratory: one sample a day from each dinosaur, analysis, points, projects, saving | In-game tests, unit tests, inspected in game |
| Workshop: all four kinds of robot are repaired at a bench, robots stock it, armor, servos and battery upgrades, wear, fast charging | In-game tests, unit tests, inspected in game |
| A B.R.A.D. on area patrol leaves to charge and goes on patrolling | In-game test |
| Domes paid with glass and parts from pockets and depots | In-game test |
| Barriers: drones come from stay, rounds, standby and chargers, to places 400 blocks away and back from unloaded land; up to 40 drones | In-game tests |
| Drones called out of storage bays for a barrier | Not tested yet |
| Charged robots go back to what they did before, and leave earlier if they get an order | In-game test |
| Drones fly over buildings | In-game test |
| Robots carry supplies from the depot at the beacon to depots up to 256 blocks away, and to a chosen depot on request | In-game tests: 81 blocks by itself, and 200 blocks through unloaded land on request |
| The plane brings more for such depots | Not tested yet |
| Barriers page: walls of drones and rings around dinosaurs can be switched off, and stay off | In-game test |
| Robots take a bridge instead of swimming, swim if there is none, and leave the water by themselves; trucks avoid deep water | In-game tests |

## Works, but not verified in game

- Buoys and water drones with large swimmers such as a mosasaurus, in the open sea, and with waves of real terrain. The walls were only looked at there; the tests use a megapiranha.
- Several people in one boat or submarine.
- Shock collars on swimming and very large dinosaurs, and with borders in mountains or thick forest.
- Outbreaks that happen by themselves. The tests start them with a command.
- A person who drives the first car of a convoy through an elevator. The same code brings the others up as for a convoy that drives by itself.
- Convoys in thick forest or mountains, with trucks, with more than eight members, and with real network delay.
- Two real players in one car, and cars that drive themselves through thick forest or mountains.

- The effects of advanced medicine, stronger sedatives and long-range sensors. They change one number each.
- Drones carrying supplies. They use the same code as the B.R.A.D.s.
- Feeding of swimmers and flyers, which get their food thrown within 20 blocks, and of very large dinosaurs in tight pens.
- In a blackout: elevators, treatment arms, holograms and dome skies.
- The supply plane on waves of real terrain, between cliffs, and with real network delay.
- Repair parts.

- In the command center: right-click and right-drag on the map, scrolling, search, the buttons for climate, lockdown, sealing, bringing and sedating, and turning a camera by its page. They send orders whose server side is tested.
- The command center on a server with real network delay. Two people at two consoles were tested on one machine.
- The research terminal. It opens a tablet page that is inspected.

- Treating very large dinosaurs such as a tyrannosaurus in a bay. It rides the same truck, but its head and tail reach over the platforms.
- Recovery areas. They use the same code as quarantine, which is tested.
- A swimming or flying patient. It cannot be transported, see below.

- Driving species other than the velociraptor. Very large ones may struggle in tight spaces.
- Several B.R.A.D.-Xs driving one dinosaur together.
- Mind control of species other than those six, over long distances, and in rough terrain. A dinosaur that makes no progress for 30 seconds gives up, stays, and is logged.
- Mind control attacks by flying and swimming dinosaurs.
- Drone rings among trees and buildings, and around species other than those three.
- Riding an elevator with real network delay. Two players rode one together on a dedicated server on the same machine.
- Two domes that are only connected underground, in the game: down one elevator and up another. The way itself is covered by unit tests.
- Leading a dinosaur that is much larger than a parasaurolophus through an elevator.
- An area patrol inside a dome, and with several robots at once.
- The buttons for area patrols in the command center.
- The transporter with other large dinosaurs, on slopes, and in narrow buildings.
- A B.R.A.D.-X putting a dinosaur to sleep for transport. The test used drones.
- Bringing a dinosaur with a B.R.A.D.-X alone, into another dome, or very far. It uses the same way as bringing one home.
- Using the tablet on a dinosaur in the world. The profile it opens is tested.
- Transferring a dinosaur that is awake. It uses the same units and rules as an escape.
- Holograms of most species. The three in the pictures work; one that cannot be drawn leaves its panel without a figure.
- The map in mountains, in the Nether and with hundreds of dinosaurs.
- Domes larger than a radius of 24, and domes on hills and in forests. The rules are tested with one tree and on flat ground.
- All sounds. CI has no sound, so nobody has listened to them in the game yet. A script checks that every file has the right length, does not clip, and loops without a gap.
- Weather sounds, which come from the base game.
- The climate panel block, the sliders and the temperature bar. They send the same message as the buttons.
- Several players in one dome. Everything needed is the same for all, and thunder follows the world's clock.
- Shader packs. They replace how the game draws light and sky, so domes may look wrong with them.
- Turning on the spot, and looking at players.
- The crafting recipes load, but nobody has crafted them in game.
- Search typing, list scrolling, and the approve and response-mode buttons.
- FPS on a real graphics card. On the CI machine, which has none, 25 B.R.A.D.s in view halve the frame rate, and 5 cost about a tenth.

## Not built yet

- Flying dinosaurs cannot be driven by robots. Drones put them to sleep inside the ring, and a transporter can then fetch them. The same goes for swimmers where there are no water drones.
- From the infrastructure list: laboratory equipment other than the research terminal.

## Known limits

- Boats and submarines do not drive by themselves.
- Somebody in a submarine sees the water around as if it were inside as well.

- A shock collar cannot be seen on the dinosaur, only on the tablet and as a circle on the map.

- The supply plane needs loaded chunks around the beacon. It appears where the loaded world ends, at most 150 blocks away.
- What a robot carries cannot be seen on its body, only on the tablet.
- Generators far from all players go on as they were last seen, without using fuel.
- Without power a robot plans its way through a door that will not open, and gives up after some seconds.

- Live camera pictures need the camera within the render distance of the player who watches. Farther away the picture is simple, 144 by 81 dots, about two a second. The same goes for games with Sodium, Embeddium, Iris or Oculus.
- Every live camera costs about as much as drawing the world 20 times a second more. That was not measured on a real graphics card.
- A loose predator can kill another dinosaur before any robot gets there.
- Cameras, and orders to units, need loaded chunks. A camera elsewhere shows "No signal".
- The live map shows only ground the client has seen, one dimension at a time. Floors below the ground are drawn only as far as the view distance, and not in the command center.
- Sleeping dinosaurs of Jurassic Reborn heal quickly by themselves, so a patient may no longer need the bay when help arrives.

- Jurassic Reborn has no illnesses of its own. "Ill" means poison and other harmful effects, hunger and thirst.
- Only registered dinosaurs get help by themselves.
- A treatment bay needs an arm to be used, about eight free blocks in front of it, and its floor on one level.
- Two transporters in front of one bay can be in each other's way. The security network sends one per patient.

- Only the middle of the transporter collides with the world, because Minecraft gives entities square outlines. It needs passages at least four blocks wide, and its ends can brush through corners.
- For the transporter an elevator has to be at least 4 by 8 blocks, with room above for the dinosaur.
- Every stop of an elevator needs a floor marker within three blocks of the shaft, or nobody but people can use that stop.
- A search for a long way takes a second or two, and up to about ten if it has to look at a whole island. Robots stand still until then.
- Ways are searched on foot, also for drones, and never over ledges deeper than one block.
- A gate stays shut while an awake dinosaur is close to it, so a transporter may have to wait there.
- Home has to be in loaded chunks. Otherwise the units wait with the dinosaur.
- Doors are at most 8 by 6 blocks, gates 24 by 16, and elevator cars 16 by 16 by 12.
- A door slides into the blocks beside it, so it needs a wall there to look right.
- Blocks with contents, such as chests, cannot ride in an elevator. Neither can connected doors.
- An elevator car keeps its passengers inside its outline, and does not know inner walls.
- Once released, or while nobody drives it, a dinosaur sleeps at its usual hours.
- A raptor that jumped down from an upper floor counted as home, but was not there or not alive a moment later. Seen twice on 26 December 2026, not explained; 262 repeats after that passed, and the test now reports more.
- Two more failures were seen once each in CI and are not explained: a raptor that jumped down from an upper floor and was not brought home within five minutes (120 repeats passed), and a controlled raptor that did not reach the cow it was told to attack (200 repeats passed).
- The winch reaches dinosaurs up to eight blocks above the truck, for example on a wall, and three below.
- A security barrier rises for an escape within 96 blocks. That takes a moment, so a fast dinosaur right beside it can slip through. It goes down for staff and robots unless a loose dinosaur is close.
- A wall of drones is about four blocks high for fliers, which can pass above it, and an open one can be walked around. Its drones ignore incidents until they get another order. A dinosaur on a truck passes, but one that drones or people lead does not.
- A storage bay holds four robots and no trucks. It needs loaded chunks to send them out.
- A robot on its rounds stays within 80 blocks of the place where it got the order.
- The barrier between drones works on the dinosaur's mind, not as a wall: the dinosaur inside goes where the drones drive it. People and other animals can walk through it.
- Drones are two blocks wide with their rotors and need openings of that size.
- A ring needs at least three drones.
- A controlled dinosaur stops where its chunk unloads and continues when it loads again. No chunks are force-loaded.
- The remote cannot order an attack on a chipped dinosaur, because using it on one selects it.
- Chips need a dinosaur that is asleep: naturally, or from a tranquilizer or an EMP blast. In creative mode they always work.
- One facility per world.
- A transporter fits only through the large entrance of a dome. A dome with the small one alone is out of reach for it, and for dinosaurs that are driven or controlled.
- Robots plan around domes, but not around other very large buildings.
- Containment areas are boxes, except those of domes. The size of an area cannot be changed later; make a new one instead.
- A dinosaur that was brought out of its area is not watched until it has been back in it. "Move to..." sends it home. Nothing keeps it at the new place, unless it sleeps or has a chip.
- Only the B.R.A.D.-X and the drones can put a dinosaur to sleep. The normal B.R.A.D. has nothing to do it with.
- Registered dinosaurs without an implant or a chip are watched in their area, but not on the map.
- A dome shows at most eight holograms. They belong to the screens, so they go dark with the sky.
- The figures in holograms stand still while they turn, and always show an adult.
- A climate changes what one sees and hears, not the blocks: grass stays grass in a desert, and nothing freezes or catches fire. Dinosaurs sleep by the clock of the world, not that of the dome.
- Domes have a radius of 8 to 128 blocks and a height of 8 to 128, underground up to 48. Large entrances need a radius of 16 and a height of 16.
- A dome is built only while its chunks are loaded. Large ones need a player near the middle and enough view distance.
- Where the wall of a dome meets a hill, the hill becomes part of the wall and can be seen through the glass.
- Building a dome costs no materials.
- The B.R.A.D.-X is 2.4 blocks tall and needs passages three blocks high.
- Jurassic Reborn 1.4.2 needs JEI on the client. Its metadata marks JEI optional in a way NeoForge ignores.
- CI renders in software, so its screenshots say nothing about FPS. That needs a real graphics card.
