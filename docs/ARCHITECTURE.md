# Architecture

MantahCorp is one facility per world. Everything in it, from a paddock to a drone, shares the same
state, the same security network and the same tablet.

```
Jurassic Reborn dinosaurs
        │  only through DinosaurGateway
        ▼
 LiveDinosaurs ──► DinosaurTracker ──► SecurityNetwork ◄──► SecurityUnit (robots, drones)
 (loaded now)      (samples once/s)     (incidents, crews)
                          │                   │
                          ▼                   ▼
                    Facility ── every change goes through here
                          │
             ┌────────────┴────────────┐
             ▼                         ▼
       FacilityData               TabletHub ──► TabletScreen
       (saved to disk)            (open tablets only)
```

## Packages

| Package | Responsibility |
|---|---|
| `facility` | `Facility` runs the show and is the only code that changes state. `FacilityData` is the save file. `DinosaurTracker` detects escapes and returns. |
| `dinosaur` | `DinosaurGateway` is the only door to Jurassic Reborn. `LiveDinosaurs` indexes loaded dinosaurs. |
| `security` | `SecurityNetwork`: units, incidents, assignments. Plain Java, no Minecraft classes except codecs. |
| `robot` | Robot and drone entities, their behavior, and the items that place them. |
| `control` | Control chips, the remote, and what a chip saves. `facility.MindControl` gives and carries out the orders. |
| `infrastructure` | Doors, elevators, panels and the builder's tool. The rules are in `facility.Doors`, `facility.Elevators` and `facility.Devices`. |
| `dome` | Shapes, climates and the builder of biome domes. The rules are in `facility.Domes`, the skies in `client.dome`. |
| `tracking` | Transmitters, and what clients are told: profiles, map, borders and holograms. The rules are in `facility.Tracking`, `facility.Areas` and `facility.Displays`. |
| `containment` | Areas, the boundary tool, and the rule for when a dinosaur counts as escaped. |
| `medical` | What a scan says, treatment bays, equipment, and what is saved about a case. The rules are in `facility.Medical` and `facility.Bays`. |
| `center` | The security command center: monitor blocks, console, cameras, and what is recorded for later. The rules are in `facility.CommandCenter`, `facility.Cameras`, `facility.CameraFeeds` and `facility.Archive`, the interface in `client.center`. |
| `access` | Who may do what. |
| `tablet`, `network` | Pages built on the server, and the packets that carry them. |
| `client` | Everything that draws. Never loaded on a dedicated server. |
| `command` | `/mantah` operator commands. |

## Rules worth knowing

**Jurassic Reborn stays behind the gateway.** Only `JurassicRebornGateway` may import its classes;
`tools/validate_assets.py` fails the build otherwise. Its public source is older than the 1.4.2
release, so we compile against the real 1.4.2 jar, and a test reads every species in it.

**No world scans.** Join and leave events keep `LiveDinosaurs` current. A registered dinosaur is
sampled once a second, on a tick picked by its number, so the load is spread out. Unloaded dinosaurs
and closed tablets cost nothing, and no chunks are force-loaded.

**Escapes are debounced.** A dinosaur must be outside for three samples in a row (about 3 seconds)
before the alarm, and inside for three before it counts as secured.

**Assignments are stable.** A unit has at most one incident. It keeps it until the incident closes,
an operator stands it down, its battery falls below 10%, or it becomes unavailable or reports the
dinosaur unreachable. New work needs 35% battery. A closer unit is never a reason to swap.

**Incidents have three states.** `AWAITING_AUTHORIZATION` (manual mode), `RESPONDING` and
`STOOD_DOWN`. An incident lasts until the dinosaur is secured, dead or unassigned, so standing down
never causes a second alarm.

**The server decides.** The tablet shows what the server sends and requests nothing on its own. Each
kind of data has a revision number, and an open page is resent only when that number changed, at most
twice a second. Access is checked on the server for every action.

**Saved data is never thrown away.** If the save file cannot be read, the original is kept inside it
under `unreadable_state` and the error is logged. Crews are not saved: units rejoin after a restart
and are assigned again.

## Robots

`SecurityRobot` holds everything robots share, on the ground or in the air: standing order, battery, guard post, patrol
route, animation, saving, and the link to the facility. `BradEntity` adds only its numbers.
`BradXEntity` also replaces the mission goal and adds `ProtectGoal`. `RobotRenderer` draws both.

Behavior is a ranked list of goals. The highest one that applies runs, so a robot always falls back to
its standing order by itself:

1. `PowerOffGoal`: an empty battery stops everything.
2. The mission goal, when the security network has assigned an incident: `TrackDinosaurGoal` for the
   B.R.A.D., `EscortDinosaurGoal` for the B.R.A.D.-X, `FormationGoal` for the drone. `ProtectGoal` has the same rank and
   fires `EmpPulseEntity`; `BradXEntity.shock` decides what a hit does.
3. `ChargeGoal`: battery below 25%, or ordered to charge.
4. The standing order: `StandbyGoal`, `FollowLeaderGoal`, `PatrolGoal` or `KeepPostGoal`.

All movement goes through `Travel`: `GroundTravel` for robots with legs, `FlightTravel` for drones. `GroundTravel` plans a path at most once a second, sidesteps when it makes
no progress, and reports `BLOCKED` after about nine seconds. Each goal decides what that means: a
patrol skips the waypoint, a tracker tells the network, and a charging robot frees its station.

Robots on `FOLLOW` or `STANDBY` are not operational, so the network leaves them alone.

`Stations` lists charging stations. Blocks add and remove themselves, and a unit claims one before
setting off, so nothing ever searches the world for a station.

**Driving dinosaurs.** `DinosaurGateway.drive` adds one goal to the dinosaur that outranks its own and
lapses about a second and a half after the last call. Nothing is removed or replaced, so natural
behavior returns by itself even if the robot is destroyed.

**A new robot** extends `SecurityRobot`. **Anything else** implements `SecurityUnit`, calls `Facility.connect` when it joins the server level and `Facility.disconnect` when
it leaves. The `Incident` passed to `onAssigned` always holds the dinosaur's latest shared position and
the full crew.

`Rounds` knows the places worth a visit from the records of doors, devices, cameras and areas, and gives each unit
the one nobody has seen for the longest time. `Inspections` does the same for the
inside of one area, and keeps the reports of `InspectGoal` from repeating. `Storage` keeps robots as saved data in a `StorageBayBlockEntity`.
Its `DeviceRecord` lists who is inside, so the tablet knows without loading the chunk. A stored robot is removed as
unloaded, not as destroyed, which is why the facility keeps its record.

## Drones

`DroneEntity` is a `SecurityRobot` that flies, so orders, battery, stations, saving and the tablet work
unchanged. Goals keep giving places on the ground; `workingPlace` turns one into a place in the air.
`DroneMoveControl` sets the speed directly, with gradual acceleration, and brakes to a hover when nothing
steers it. `FlightTravel` flies straight if the drone's own outline fits along the line, and only
otherwise searches for a path.

**Formations have no commander.** Every drone on an incident works out the same ring from the same crew:
sorted by direction, spaced evenly, sized to the dinosaur, tightened where a wall is in the way. When
one is lost, the next calculation simply has fewer places. The barrier rises when every drone is in
place and there are at least three. The first of the crew also drives the dinosaur home, and gasses it
if it hunts a person or a robot and no B.R.A.D.-X takes care of that. If that one is lost, the next is first.

Each drone tells clients only which drone it is linked to. `DroneRenderer` draws the barrier from that.

### Walls

`Fences` lines up drones along any shape; `BarrierLine` has the geometry and no world, so unit tests cover it. Each drone
saves the whole shape, and the ones on duty share it anew whenever their number changes. Nothing is placed in the
world: after everything has moved, `Fences` compares where each loaded dinosaur was and is, and puts back whoever went
through. It costs nothing while no wall is up. Damage by a dinosaur through a wall is canceled.

## Mind control

`MindControl` holds a `ChipRecord` per chipped dinosaur: on or off, the order, and its target or
destination. Twice a second it repeats the order to every loaded dinosaur through
`DinosaurGateway.control`. That adds one `ControlledGoal`, which claims every goal flag at the highest
rank, so all of the dinosaur's own goals wait while it runs. The goal clears the prey its instincts
pick and does the walking and biting itself.

Nothing in the dinosaur is removed or replaced. When the repeats stop, for whatever reason, the goal
holds the dinosaur calm for about two seconds and ends. Robots cannot drive a controlled dinosaur.

A finished `MOVE` or `ATTACK` becomes `STAY`. A dinosaur under orders is not checked against its
containment area; one without orders is, so releasing it outside raises the alarm.

`Steering` hides how a dinosaur moves. Walkers and swimmers use their own path finder. Flyers have none
in the air, so they climb above the target and glide down, without planning around tall obstacles.

Items used on dinosaurs implement `ControlTool`. `ControlEvents` asks them before the dinosaur, which
would otherwise answer the click itself.

## Doors

People place `DoorBlock`s and connect two marked corners. `Doors.connect` checks the shape and saves a
`DoorRecord`. The blocks stay real blocks with a phase, and the lowest corner holds a
`DoorBlockEntity` from which `DoorRenderer` draws the whole door, cut off where a leaf enters the wall.

`Doors` looks at each loaded door five times a second and asks one question: is it wanted open? It checks
people on the player list, robots on the unit list and dinosaurs in `LiveDinosaurs`, so it never searches
the world. A loose dinosaur nearby always wins, and the answer is no. The other half of an airlock, a
car that is not there, and a lockdown can say no as well.

A closed door tells path finding that it is an `UNPASSABLE_RAIL`, which every animal avoids and which
`SecurityRobot` is told to accept. A locked door is plainly solid. So robots plan through doors that will
open for them, and dinosaurs never try.

A barrier is a third `DoorKind` with one more rule: it is wanted open unless something is wrong. Its field is
drawn by `DoorRenderer`, and everything else, from panels to lockdowns, comes with being a door.

## Elevators

At a floor the car is ordinary blocks, so everything can walk in and out. To move, `Elevators.depart`
hands the blocks to an `ElevatorCarEntity`, which puts them back at the other end. Entity and blocks
overlap for three ticks at both ends, so nobody ever stands on nothing.

`Trip` calculates the height from the time, on the server and on every client alike. Minecraft lets
each client move its own player, so the car on a client carries that player and is solid for them,
while the car on the server carries everything else and is not solid at all. Clients then level
everybody else with the floor they see, because positions from the server are always a little old. An access transformer
resets the counter that would kick passengers for flying.

Stops are not stored with the elevator: every floor marker within three blocks of the shaft is one.
`ElevatorTravel` wraps the way a robot travels. When no path leads to the goal it walks to the
landing, calls the car, rides, and carries on, and no goal has to know. `ElevatorPlanner` picks the first ride of a
way that may need several, such as down into a corridor and up again elsewhere. An elevator that led nowhere is not
used again for the same goal. `Elevators.landing` keeps wide bodies clear of the shaft, because a car waits for
anybody below it, and `ClearShaftGoal` gets robots out of an empty shaft.

Dinosaurs cannot use elevators by themselves. `Elevators.lead` tells whoever leads one where it should walk next,
and meanwhile calls the car, holds it, and sends it off with the dinosaur in it.

## Finding the way

`RouteTravel` wraps the way every robot moves. Close by it simply walks. When Minecraft's own path does not get there, it asks
the `WayFinder` and follows the answer from step to step, elevators included. `Guide` does the same for dinosaurs that are
led, and tells whoever leads one where it should walk next.

`route.RouteSearch` is plain arithmetic over a `Terrain`, so it is unit-tested without a game. It searches block by block from
both ends at once, always at the end where it has seen less, and is done as soon as one end has seen everything. Shafts are
not walked through: an elevator is an edge between its floors. `WayFinder` shows it the world, spreads the work over ticks,
and loads chunks near the facility that it needs. Robots on a long way keep the land around them awake.

What follows below is older, and only used where the search cannot see enough.

## Finding the way into domes

Minecraft searches for a path block by block and gives up after a few hundred. Around a large dome that is
not enough to find an airlock on the far side, and the robot runs into the glass. `DomeRoute` knows where the
airlocks are and says only where to go next: along a circle around the dome, to the place in front of a door,
or through. It is plain arithmetic, and a unit test walks thousands of ways with it. `DomeRoutes` picks a
door that is not locked and wide enough. `DomeTravel` wraps the robot's way of moving, like `ElevatorTravel`,
so no goal knows about it. Under a roof nobody is sent around a dome: that is a corridor or a lobby, and the
circle would lead away from the airlock. Driven and controlled dinosaurs get the same directions.

## Transport

`Incident.required` answers how many units of a kind are needed right now. It is not the plan alone:
`DinosaurTracker` tells the network every second whether the dinosaur sleeps outside its area. If it does,
one transporter is needed, and once it is on the truck, only free B.R.A.D.s go along. A real escape calls those off. The network fills and empties the
crew to match. A dinosaur that is found asleep starts with a quiet incident, which has no alarm.

`TransporterEntity` is a `SecurityRobot` and drives itself. `ParkedGoal` holds it still only while a person is at the wheel. Driver and
dinosaur are ordinary Minecraft passengers, so they are saved and moved with it. A `BradEntity` that
drives is not operational for anything else. `TransportGoal` does the job itself.

`FormationGoal` and `EscortDinosaurGoal` drive a dinosaur on foot as long as that works. When it is too
weak, no elevator leads home, or it gets no closer, and a transporter is free, it is put to sleep. A B.R.A.D.-X does
that, and drones only if there is none. Nothing
else is needed to hand over: a sleeping dinosaur outside its area is what calls the truck.

## Biome domes

`DomeShape` is plain arithmetic: which blocks are glass, which are ribs, and where tunnels go. `DomeBuilder`
turns it into blocks, one layer per step and at most 160 changes per tick. Only the number of the step is
saved, because an interrupted layer can be done again. It stops at chunks that are not loaded and never loads
any. Doors come from `Doors`, so everything that opens doors works for airlocks too.

The server knows nothing about skies. It sends every `DomeRecord` to all clients whenever one changes, and
each client works out the rest from it: `DomeView` moves clock and climate gradually, `Look` turns a climate
and the height of the sun into colors, and lightning follows from the world's time, so everybody sees the
same bolt without a packet.

**The sky is a wall, not a sky.** `DomeSky` draws a mesh at the glass right after the real sky
and before the world, and it fills the depth buffer. So nothing
beyond is drawn at all. The shader looks from the camera through each point, which makes the landscape
endless; the hexagons belong to the wall itself. Without support bars the wall is drawn just inside the
glass, so it also hides the tunnels, which lie completely outside. The inner door stands in the
straight part of the wall, and the shader leaves out exactly what its leaves have uncovered. Somebody outside gets only `dome_glass`, a reflection.

Light and fog are global in Minecraft, but only one's own view matters: while the camera is in a dome,
`ClientDomes` replaces them. Two small mixins are needed, because NeoForge offers the hooks only to the owner
of a dimension: one for the light, one to hide natural rain from people inside.

## Tracking and paddocks

`Tracking` keeps a `TrackerRecord` per transmitter and is fed by `DinosaurTracker`, which looks at every
registered dinosaur once a second anyway. Silence alone means nothing, because dinosaurs unload with their
chunks. It is an alarm only if the entities of all chunks around the last position are loaded.

`Errands` turns an order by hand into an `Incident` with `errand()` set, and a destination unless it is about
putting the dinosaur to sleep. `Facility.homeOf` and `isAtHome` answer with that destination, so drones, robots
and transporters do what they always do. Afterwards `DinosaurRecord.away` says that being outside is fine.

`Areas` owns names, doors and lockdowns. `Areas.contains` is the only right question for "is it inside":
it knows the shape of domes. A transfer is an `Incident` like any other, so all units and rules apply, but
`alarming()` is false.

The tablet asks for a page, or for one subject of a page, and `TabletHub` sends that again when it changes.
The server sends only markers and borders of the map. `TerrainMap` draws the ground from the chunks the
client has, a few per tick, while a map is open.

**Holograms.** `Displays` sends a list to whoever is in a dome, when it changes. `PanelRow` places the panels
with plain arithmetic, so a test proves for every size of dome that they hang inside the sky. For the figure,
`HologramFigures` asks the real renderer of the species once to draw into a recorder that keeps only the
shape. After that it is a mesh drawn twice, first its depth and then its color, so nothing shines through.

## Medical care

`DinosaurTracker` looks at every registered dinosaur once a second anyway, and shows `Medical.observe` the same
one. Two bad looks in a row open a `MedicalCase`. There is at most one per dinosaur, and it goes from stage to stage once a second:

```
WAITING ─► EXAMINING ─► FIRST_AID ─► (well)
              │             │ gets worse
              ▼             ▼
          TRANSPORT ─► TREATMENT ─► MOVING ─► (home)
                                      ├─► RECOVERING ─► (home)
                                      └─► QUARANTINED ─► READY ─► a person lets it go
```

Units come from the security network. An `Incident` with `care()` set is an order like any other, without an alarm:
`EXAMINE` wants one B.R.A.D., `CARRY` one transporter. Sedation is the ordinary errand. While there is an escape, or the
dinosaur follows its chip, the case waits and says why in `hold`.

**The bay is a place, not a machine.** `BayRecord` is a floor and an entry. `TransportGoal` lines the truck up in
front of it, rolls in, and stays; the dinosaur never leaves the deck, so nothing has to be moved. Arms, monitors and
cabinets are found among the `DeviceRecord`s near the floor. With a bay in the facility, the truck only keeps a patient
above half of its health.

`Facility.areaOf` answers where a dinosaur has to be: its own area, or the one where it stays for now. So recovery and
quarantine need no rules of their own for escapes, drives and transfers.

`ArmPose` solves the two joints of a treatment arm. The server only says where the patient is. Clients move the arm.

## Supplies

`Supplies` knows the depots and who runs short: stations, medical cabinets and generators. `SupplyGoal` asks it for a job
when a robot has nothing better to do, and claims keep two robots from bringing the same thing. What a robot carries is saved
with it, so an incident only interrupts the errand. `Feeding` leads a hungry dinosaur with `DinosaurGateway.drive`, like a robot
would. Gates open for driven dinosaurs, so `Doors.isGuided` leaves out everybody `Feeding.isEating` names.

**The plane flies by the clock.** `FlightPath` gives its place for every tick, on the server and on every client, like `Trip` does
for elevators. `LandingSite` looks for water with the height map of loaded chunks. The plane is never saved: the next flight
counts from the last delivery, so one that got lost is sent again.

## Power

Without the setting `Power.isOn` is always true and nothing is calculated. With it, `Power` follows the cables whenever one was laid or cut,
and every ten seconds, because chunks come and go. Parts it cannot see stay as they were. Each grid is a saved `GridRecord`;
`PowerBalance` works out one second of it and has no world, so unit tests cover it. Everything that needs power asks `isOn`
where it already decides something: doors, elevators, cameras, screens, chargers, arms, holograms. Clients simply get domes with their sky switched off.

`FacilitySettings` is what a world wants. Anything that can cause trouble has to be off by default.

## Laboratory and workshop

`LabRecord` and `MachineRecord` are plain data with all the rules about points, order and repairs, so unit tests cover them. `Laboratory` runs them:
one second of work at a time for the samples in loaded analyzers, and for the current project wherever the analyzers are. Everything that a project
improves asks `Laboratory.knows` where it already decides something; without the research setting the answer is always yes.

`Workshop` gives a robot a free bench that has the parts, and `WorkshopGoal` brings it there. Wear lives in the robot, upgrades in the facility:
`SecurityRobot.refit` turns them into attributes once a second, so they survive the storage bay and a restart.

## Security command center

**A wall is one screen.** `ScreenShape` divides any shape of monitor blocks into the largest full rectangles, at most
20 by 20. Placing or breaking a block schedules one look at the connected pieces. Only the lowest corner of a rectangle
has a block entity. It knows the size and the `ScreenState`: page, map position, camera.

**One picture per wall.** `WallScreens` paints the interface off screen into one texture of at most 1920 pixels and
only when something on it changed: at most four times a second for a wall, and at most one wall per frame. In between, a wall of 400 blocks costs one
rectangle. `CenterView` draws both that picture and the window of whoever sits at the console, so both always agree.

**The wall is worked where it hangs.** `WallPointer` turns the crosshair into a place on the wall, or at a console the
movement of the mouse, and hands clicks, scrolling and letters to the wall's own `CenterView`. Two small mixins keep the
mouse from turning the head at a console, and letters from walking while somebody types. What changed goes to the server
as `Touch` or `Working`. Until it comes back, the player who changed it sees his own version.

**One overview for everybody.** `OverviewBuilder` makes a snapshot per dimension, at most once a second, only for people at
a console or within 64 blocks of a screen, and only if a `Topic` changed. Orders go back as `CenterOrder`, or as the
same `TabletAction`s the tablet uses. The server checks access every time. A map has no height, so the server looks up the ground.

**Orders join the network, they do not bypass it.** `SecurityNetwork.dispatch` puts chosen units on an incident and
keeps them there when surplus units are sent home. `recall` takes one off and leaves it alone for 30 seconds.
`reinforce` raises how many are wanted, or asks for a truck, and then the existing drive puts the dinosaur to sleep first.

**Cameras do not film.** `Cameras` checks once a second which of the known dinosaurs, units and players are in the cone
of a camera, in range, and not behind a wall. For a picture, `CameraFeeds` follows 144 by 81 lines of sight through the
loaded blocks and notes the map color each one meets, plus simple boxes for creatures. All watched cameras share 900 lines per
tick; cameras nobody watches cost nothing. A camera in an unloaded chunk is offline.

**Live pictures.** `LiveFeeds` lets the game draw the world once more from the lens, before the main view, and copies
the result into a texture. One camera per frame at most, each at most 20 times a second, only while a screen shows it. Every
camera has its own `SectionOcclusionGraph` and list of visible sections, swapped in for that moment, or the main view would
lose its place. A camera beyond the render distance has no blocks on this client, so there the server's picture stays.

**Saving.** The save file's first part is full at 16 fields, so `CenterRecord` stands beside it, and `OperationsRecord` for what came with 1.1. Older files simply lack them.

## Models and animations

Robots are built by scripts in `tools/models`, not by hand. `kit.py` holds the shared tools: boxes on
bones, painted textures, GeckoLib files and a preview. `motion.py` solves legs. `brad.py` describes the B.R.A.D. Run
`python3 tools/models/brad.py <folder>` (or `brad_x.py`) to rebuild its files and draw previews; never edit the
generated files.

Leg animations are solved from where the feet should be. The script prints the ground speed at which
planted feet do not slide; `BradEntity.WALK_PACE` and `RUN_PACE` must equal it, and in-game tests
measure that the robot really moves that fast. Change a gait and you change all three.

Eyes are recolored and lit on their own bone while the robot is drawn, so glowing costs nothing extra.

## Sounds

`tools/make_sounds.py` computes every sound from waves and noise, so nothing is recorded or borrowed. It writes the
ogg files and `sounds.json`. The server plays single sounds. `MachineSounds` on the client lets motors, rotors,
barriers, chargers and elevators hum, for the nearest five of each kind.

## Testing

| Layer | Proves |
|---|---|
| Unit tests | Assignment rules, escape detection, tablet layout at every window size |
| In-game tests | The gateway against real dinosaurs, a full escape and return, every robot behavior, server load, saving |
| Repeated in-game tests | Operations with animals that walk freely, several times each, because animals never do the same thing twice. `RepeatedGameTests` has the numbers; raise them to hunt a rare failure |
| Dedicated server restart | A real server saves an open escape and resumes it |
| Client screenshots | The game renders, the tablet opens in play, and every page can be inspected |
