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

1. Fill an opening with Security Door or Containment Gate blocks, then use the Builder's Tool on two opposite corners.
2. For an airlock, use the tool on one finished door and then on the other.
3. For an elevator, build a floor of Elevator Platforms with any walls and roof you like, and use the tool on two opposite corners. Put Elevator Floor Markers into the floor beside the shaft, one for each stop.
4. A Control Panel connects itself to the nearest door or elevator. Use the tool to give it another one.

Sneak and use the tool to take something apart.

## Moving a sleeping dinosaur

1. Place a Transporter. It drives itself. To put a B.R.A.D. at the controls, tell one to follow you and use the truck.
2. Assign the dinosaur to a containment area in its profile on the tablet. If it sleeps outside that area, the truck fetches it by itself.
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

For **quarantine** open an area on the Paddocks page and press **Use** until it says quarantine or recovery. Doors of a
quarantine area only open for security staff and robots. A dinosaur leaves quarantine only when somebody says so; the
**Quarantine Panel** next to the area turns green when it may. A recovery area is used after critical cases.

Commands for operators: `/mantah medical help|quarantine|return|automatic|manual`, `/mantah area purpose`.

## Building

| Command | What it does |
|---|---|
| `./gradlew build` | Compiles, runs unit tests, and writes the jar to `build/libs` |
| `./gradlew runClient` | Starts the game with the mod and its dependencies |
| `node tools/sky_preview.js <folder>` | Draws the dome skies without starting the game |
| `./gradlew runGameTestServer` | Runs the in-game tests |
| `python3 tools/server_restart_test.py` | Checks saving on a real dedicated server |
| `python3 tools/validate_assets.py` | Checks models, textures and translations |
