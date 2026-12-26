# MantahCorp

A Minecraft 1.21.1 NeoForge mod: autonomous research, containment and security for
[Jurassic Reborn](https://www.curseforge.com/minecraft/mc-mods/jurassic-reborn) dinosaurs.
An unofficial fan project inspired by Mantah Corp from *Jurassic World: Camp Cretaceous*.

- [What works today](PROJECT_STATUS.md)
- [How the systems fit together](docs/ARCHITECTURE.md)
- [Visual direction](docs/DESIGN.md)
- [Master development plan](docs/MASTER_PLAN.md)

## Requirements

Minecraft 1.21.1, NeoForge 21.1.267, Java 21, GeckoLib 4.9.5, Jurassic Reborn 1.4.2 and Citadel 2.7.1.
Clients also need JEI (tested with 19.25.0.323), because Jurassic Reborn 1.4.2 will not start without it.

## Building doors and elevators in the game

1. Fill an opening with Security Door, Containment Gate or Security Barrier blocks, then use the Builder's Tool on two opposite corners.
2. For an airlock, use the tool on one finished door and then on the other.
3. For an elevator, build a floor of Elevator Platforms with any walls and roof you like, and use the tool on two opposite corners. Put Elevator Floor Markers into the floor beside the shaft, one for each stop.
4. A Control Panel connects itself to the nearest door or elevator. Use the tool to give it another one.

Sneak and use the tool to take something apart.

A **Security Barrier** is an energy field between two posts. It is down in daily use and rises by itself when a
dinosaur escapes within 96 blocks or during a lockdown. Lock it on the tablet to keep it up.

## A wall of drones

Up to 40 drones form a barrier in any shape. People and robots walk through it, dinosaurs do not.

- **In the command center**: choose drones on the live map (or none, or too few: free ones come from anywhere, also from standby, rounds and chargers), press **Barrier**, click the points of the shape, and press **Raise**. End where you started to close it.
- **In the world**: mark the points with the Patrol Planner, then sneak and use it on a drone. Free drones nearby come as well.

Drones may be up to 16 blocks apart. If one has to charge, the others close the gap. Any other order takes a drone out of it.
To remove a barrier, open **Barriers** on the tablet, choose it, and press **Disable**, or press **Disable all**. **Barriers off** in the command center does the same for the chosen drones, or for all. This also calls off drones around a loose dinosaur, which are replaced otherwise.

## Robots that work by themselves

- **Area patrol**: open a dome or paddock on the tablet (**Details**) and press **+ Patrol**. The closest free B.R.A.D. walks around in there by itself, without waypoints, and reports dinosaurs that are hurt or do not belong there. Press it again for one more, and **- Patrol** to send one back. In the command center you can choose which robots go, on the **Domes** page.
- **Rounds** on the tablet or in the command center: the robot looks after doors, cameras, consoles and paddocks within 80 blocks. Several robots share the work.
- **Robot Storage Bay**: use it to put the nearest robot in, sneak and use it to let all out. An order from the tablet calls a stored robot out. If an incident is short of units, the bay sends help and takes it back afterwards.

## Moving a sleeping dinosaur

1. Place a Transporter. It drives itself. To put a B.R.A.D. at the controls, tell one to follow you and use the truck.
2. Assign the dinosaur to a containment area in its profile on the tablet. If it can walk, drones lead it there, on elevators too. If it sleeps or is badly hurt, the truck fetches it, and a B.R.A.D. goes along.
3. To do it by hand, use the truck to drive it, and it stays where you leave it. Sneak and use it to load the nearest sleeping dinosaur or to put it down.

## Biome domes

1. Use the **Dome Planner** on the ground where the middle should be. Choose size, entrances and direction.
2. **Look** closes the screen but keeps the outline, so you can step back. Use the planner in the air to continue.
3. **Build**. Stay near until it is ready. For a dome in rock, switch on "Dig out the ground".
4. Change the climate with the planner inside the dome, a **Climate Panel** on a wall, or the Domes page on the tablet.

The support bars can be switched on and off in the planner and on the climate screen. Doors are hidden from inside:
come close to see their outline, and right-click to open them. From the tunnel, use the blue panel on the wall. Robots just walk through.

Each dome is also a containment area with the same name. Dinosaurs that live in it, or are in it, get a panel in
the sky: blue when they are there, grey with a red sign when they are not. The **Holograms** button on the Domes
page or the climate screen switches the panels on and off.
Operators can use `/mantah dome build|climate|supports|remove`.

There are six climates: tropical, rainforest, desert, arctic, foggy swamp and redwood forest. Fog is also a kind of
weather, so any dome can have it.

### Aviaries

In the plan of a dome, the button for the roof goes from glass to glass with bars to a **steel net**. A net has the real sky and weather, and nothing flies out.
Dinosaurs that fly can also live in a dome of glass with the artificial sky.

### Shock collars

Put a **Shock Collar** on a sleeping dinosaur, and it may leave its area. Use the collar on it again, or **Shock collar...** on the Behavior page, to choose how far it
may go (16 to 512 blocks) and where its home is. Close to the border the collar beeps. At the border there is one shock, and the dinosaur turns back by itself.
There is no other shock until it has healed; until then it is turned back earlier. A collar never takes more than a tenth of its health, and never below 60%.
If it does not come back within two minutes, the robots fetch it. Sneak and use the collar to take it off.

## In the water

### Buoys

Place **Barrier Buoys** on the water one after the other, up to 32 blocks apart. Between them stands an energy wall from the surface down to the bottom. Dinosaurs
that swim cannot cross it; people, boats and robots can. Click on the first buoy with a buoy in your hand to close the ring: the water inside becomes an area called
*Lagoon*, and dinosaurs that live there are missed if they get out. Two **Gate Buoys** beside each other hold a gate. Click on one of them, or use **Water gate** on the
Barriers page, to open and close it. Click on a buoy with an empty hand to start the next wall there.

### Water drones

A **Water Drone** needs a **Water Drone Dock** on the ground of the water to charge. It follows, guards, patrols between points of a Patrol Planner, and goes on rounds up
to 40 blocks around its post, always under water. If a swimming dinosaur gets out of its area, up to two of them swim behind it with an energy wall and lead it back.
Without water drones the flying drones put it to sleep, as before.

### Boat and submarine

Look at the water and use the **Patrol Boat** or the **Submarine** (four seats each). The submarine goes where you look: look down and press forward to dive. Jump lifts it,
and the sprint key lowers it. Inside you can breathe and see far. Both are always driven by a person: "Drive to..." and convoys are for vehicles on land.

## Feeding and supplies

1. Put a **Feeding Station** and a **Water Trough** into a paddock or dome. Hungry and thirsty dinosaurs of that area go there by themselves. No gate opens for them on the way.
2. Place a **Supply Depot** within 96 blocks. B.R.A.D.s and drones that stay, patrol or make rounds bring feed from it to the stations, medicine to the cabinets, and coal to generators. They bring only what the dinosaurs there eat.
   To choose one B.R.A.D. for a Feeding Station, select the station on the **Supplies** page and press **Feeder: next B.R.A.D.** until the right name shows. It then
   fills that station first, and others only help if the station is empty. After the last B.R.A.D. comes nobody, which means everybody nearby does it.
3. Place a **Landing Beacon** beside open water, with a depot within 64 blocks. The **supply plane** needs a straight stretch about 42 blocks long and 7 wide, and free air behind it. It brings feed, medicine, repair parts, and coal if power is on.
   Depots farther away, up to 256 blocks from one at the beacon, are filled by robots on stay or rounds. The plane brings more for them. To have a depot
   filled at once, from any other depot within 256 blocks, select it on the **Supplies** page and press **Bring supplies**.
4. It comes by itself when it is due. Use the beacon, or **Call the supply plane** on the Supplies page, to call it at once.

**Repair Parts** used on a robot repair it.

## Vehicles

| Vehicle | Seats | Good at |
|---|---|---|
| **Ranger**, **Trail Runner**, **Safari Tourer** | 4, 2, 6 | Off-roaders for any ground: closed, open, and a tour car |
| **Monarch**, **Monarch Electric** | 6 | Large luxury cars. The electric one is quiet and speeds up faster |
| **Sovereign** | 4 | A long limousine, fast on roads |
| **Patrol Boat**, **Submarine** | 4 | On and under the water, see [In the water](#in-the-water) |
| **Polar Crawler**, **Snowmobile** | 4, 2 | Fast on snow and ice. The snowmobile is slow anywhere else |

1. **Drive**: right-click it. Forward, back and the sides steer, jump is the horn, and sneak gets you out. It climbs steps of one block and goes slower on ground it is not made for.
2. **Let it drive you**: use the Command Tablet in the car, or open its **Vehicles** page and select one. Press **Drive to...**, click on the map, and press **Drive there**. Dragging moves the map. With **Looks** or a right-click on the map you choose which way it looks when it is parked. It uses gates, corridors, elevators and airlocks, goes around water, and also drives up to 3000 blocks through the wild. Press forward or back to take over.
3. **Come to me** brings an empty car to you, and **Stop** stops it.
4. Use a **dye** on it to paint it, and a **name tag** to name it. Sneak and hit it to pack it up.

A car needs ways 3 blocks wide and 3 high, and an elevator at least 6 blocks long. The snowmobile needs 2 by 2.

### Corridors on the map

**Down** and **Up** on the map go from floor to floor of your facility: every height with a door, an elevator stop or a dome. Shift and the mouse wheel moves
two blocks at a time. Corridors are bright, walls are lines, and rock is dark. **Find me** also finds your floor. Cars, convoys and dinosaurs can be sent to a place on any floor.

### Convoys

Press **Convoy...** on the Vehicles page. Click cars and robots on the left to add them, and move them forward or back on the right: the top one is in front.
Cars and trucks form the line, and the first car leads. B.R.A.D.s, B.R.A.D.-Xs and drones escort them left and right, each beside the car above it in the list.
In narrow places they go between the cars until there is room again. A convoy has at least one car and at most 24 members.

- **Drive to...** sends all of them to a place on the map. Choose which way they look, and whether they park in a row or side by side.
- **Follow front car**: get into the first car and drive. The others follow until you get out.
- They line up in front of an elevator and take it one after the other. The first car waits behind it until all are through, and then they go on together.
  If you drive the first car yourself, make some room behind the elevator and wait for the message that everybody is there.
- B.R.A.D.s keep up to about 10 blocks per second. If you drive faster yourself, they fall behind and catch up later.
- When it is over, the robots guard the spot where they are.

## Living dinosaurs

Registered dinosaurs have moods: calm, uneasy, stressed or distressed. The **Behavior** page shows how each one feels and what bothers it: the climate, hunger,
thirst, wounds, too little room, no company, a predator nearby, people too close, or boredom. Every species has a climate it likes, and **Suit its dome** sets the dome to it.

A **Behavior Post** in its area, within 48 blocks, makes experiments possible:

- **Test character** finds out whether it is curious, bold, shy or easygoing.
- **Play** gives it something to do.
- **Train** takes three lessons, each with a treat from a feeding station or depot close to the post. After that **Call home** works.

Under **Settings** you can switch moods off, and choose how often a distressed dinosaur tries to break a gate open. That is **never** unless you change it.

## Facility power (off unless you want it)

Switch it on under **Settings**. Then connect **Power Generators** and **Battery Banks** with **Power Cable** to a **Power Distributor**.
A distributor supplies everything within 32 blocks: doors, elevators, cameras, screens, chargers, treatment arms and domes. Any furnace fuel works.
**Solar Panels** need no fuel. They connect to each other and to cable, and need the open sky: 10 of them equal one generator around
noon, a third of that in rain, and nothing at night. With panels in a grid, generators fill the batteries only halfway and leave the rest to the sun.

In a blackout doors stay shut until somebody with access opens them by hand, energy barriers fall, elevators wait, and screens and dome
skies go dark. The **Power** page can switch a grid off for a minute to try that.

## Laboratory

1. Use a **Sample Kit** on a dinosaur. Each one gives a blood sample once a day.
2. Put the sample into a **Sample Analyzer**. New species teach the most.
3. Open **Research** on the tablet, or use a Research Terminal, and spend the points on a project. One runs at a time, and it goes on as long as an analyzer has power.

There are projects for better analysis, fast charging, advanced medicine and stronger sedatives, and four upgrades for robots.

## Robot workshop

Place a **Robot Workbench** with two free blocks beside it. Robots bring it **Repair Parts** from a depot. A robot below 60% health goes there by itself and
then back to what it was doing. On the **Workshop** page you can send one at once, or order an upgrade: battery, armor, servos or sensors.

## Settings

The last page of the tablet belongs to this world: feeding, how much food is used, supply flights, the days between them, power, research and its
speed, whether robots wear out (off at first), and whether new domes cost glass and repair parts (off at first, and never in creative mode).
Administrators can change it, and in creative mode anybody on the staff. Operators can use `/mantah setting <name> next|previous`.

## Tracking and paddocks

1. Mark two opposite corners with the **Boundary Tool**, then choose a name and a height. While you hold it, all borders nearby are visible.
2. Use a **Tracking Implant** on a sleeping dinosaur. It is then on the **Map** page of the tablet and leaves a trail. Control chips do the same.
3. On the Dinosaurs page choose one and open its **Profile**: rename it there, or press **Move to...** to give it an area. The units bring it there.
4. On the Paddocks page press **Manage**, or sneak and use the Boundary Tool inside an area: link doors, set the response, or start a lockdown of that area alone.
5. **Bring to me**, or **Bring here...** on the map followed by a click, has a dinosaur brought anywhere: drones lead it, and a transporter carries it if it sleeps. **Put to sleep** sends a B.R.A.D.-X or a drone.
6. Use the tablet on a dinosaur in front of you to open its profile right away.

Commands for operators: `/mantah tracker implant|remove`, `/mantah dinosaur transfer`, `/mantah area seal|unseal`.

## Medical care

1. **Look**: hold the **Veterinary Scanner** on a dinosaur, up to 16 blocks away, until the ring of light has gone over it.
2. **Help by hand**: the **Medicine Injector** gives one **Dinosaur Medicine** from your inventory. It heals slowly and ends poison and hunger.
3. **Build a treatment bay**: lay a **Medical Floor** of at least 5 by 9 blocks and use the Builder's Tool on two opposite corners. The transporter drives onto it, and its deck is the operating table. Use the tool on two blocks of the finished bay to make trucks come from the other end, or sneak to take it apart.
4. Put one or more **Treatment Arms** within five blocks of the floor, a **Medical Supply Cabinet** with Dinosaur Medicine, and a **Medical Monitor** on a wall. Right-click the monitor to change its size: 3, 6 or 9 blocks wide. More arms heal faster, up to four. Without medicine it takes three times as long.
5. Leave about eight free blocks in front of the bay, so the truck can line up. Platforms, **Service Stairs**, **Service Railings**, **Medical Curtains** and **Surgical Lights** are yours to place.

The rest happens by itself: a B.R.A.D. goes to a hurt or ill dinosaur and scans it. Light cases get medicine on the spot.
Serious ones are put to sleep, driven to the next free bay, treated, and brought home. On the **Medical** page of the tablet
you can switch to **Help: ask first**, send help, choose another bay, bring a patient home, or call it all off.

For **quarantine** mark an area with the Boundary Tool, hang a **Quarantine Panel** beside it and right-click the panel. In the window that opens, press **Use** until it says quarantine. That needs administrator access. It also works on the Command Tablet: Paddocks, Manage, Use. A recovery area is made the same way. Doors of a
quarantine area only open for security staff and robots. A dinosaur leaves quarantine only when somebody says so; the
**Quarantine Panel** next to the area turns green when it may. A recovery area is used after critical cases.

Commands for operators: `/mantah medical help|quarantine|return|automatic|manual`, `/mantah area purpose`.

## Security command center

1. Hang **Command Screens** on a wall, side by side. They join by themselves to one large screen, from 1 by 1 up to 20 by 20 blocks, in any rectangle. Other shapes are divided into the largest rectangles.
2. Put a **Command Console** within 32 blocks. It works the nearest screen. To choose another one, use the Builder's Tool on the console and then on the screen.
3. **Work right on the wall**: look at it from up to 24 blocks away and the crosshair is your mouse. Left-click, drag, scroll and type, without a window. Sneak, or hold the Builder's Tool or a screen, to build instead.
   Or right-click the console: the screen comes close, the mouse moves a pointer on it and the keyboard types there, until **Shift**. Sneak and right-click the console for the same in a window of its own.
   Everybody in the room sees the same page.
4. **Live map**: drag to move, scroll to zoom. Click a unit to choose it, hold Ctrl or drag with the right button to choose several. **Move**, **Patrol** and **Dispatch** wait for a click on the map, and a right-click sends whoever is chosen. Units, dinosaurs, cameras and gates can be hidden.
5. **Fleet**: choose units, send them, call them back, charge or rename them. **Emergency**: approve an incident, send chosen units, ask for one more of a kind or for a truck, start a lockdown, and clear finished incidents.

**Security Cameras** hang on walls or under ceilings. Right-click turns one, sneak and right-click tilts it, and a name tag names it. All of
that also works on the **Cameras** page, together with range and alerts: for no dinosaur, for those outside their area, or for all.
Within your render distance the picture is live: the game really looks through the camera, up to 20 times a second. Farther
away, or with Sodium, Embeddium, Iris or Oculus, you see a simple picture that the server draws from the real blocks and creatures.

A **Research Terminal** in a laboratory opens the research database, which is also a page of the tablet. **Records** lists finished
incidents and the service of every robot, and on **Personnel** administrators give and take access.

Orders need security access. Everybody with staff access may look.

## Building

| Command | What it does |
|---|---|
| `./gradlew build` | Compiles, runs unit tests, and writes the jar to `build/libs` |
| `./gradlew runClient` | Starts the game with the mod and its dependencies |
| `node tools/sky_preview.js <folder>` | Draws the dome skies without starting the game |
| `./gradlew runGameTestServer` | Runs the in-game tests |
| `python3 tools/server_restart_test.py` | Checks saving on a real dedicated server |
| `python3 tools/make_sounds.py` | Makes all sounds again (needs numpy and ffmpeg) |
| `python3 tools/validate_assets.py` | Checks models, textures and translations |
