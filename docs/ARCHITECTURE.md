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
| `robot` | Robot entities, their behavior, and the items that place them. |
| `containment` | Areas, and the rule for when a dinosaur counts as escaped. |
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

`SecurityRobot` holds everything ground robots share: standing order, battery, guard post, patrol
route, animation, saving, and the link to the facility. `BradEntity` adds only its numbers.
`BradXEntity` also replaces the mission goal and adds `ProtectGoal`. `RobotRenderer` draws both.

Behavior is a ranked list of goals. The highest one that applies runs, so a robot always falls back to
its standing order by itself:

1. `PowerOffGoal`: an empty battery stops everything.
2. The mission goal, when the security network has assigned an incident: `TrackDinosaurGoal` for the
   B.R.A.D., `EscortDinosaurGoal` for the B.R.A.D.-X. `ProtectGoal` has the same rank and
   fires `EmpPulseEntity`; `BradXEntity.shock` decides what a hit does.
3. `ChargeGoal`: battery below 25%, or ordered to charge.
4. The standing order: `StandbyGoal`, `FollowLeaderGoal`, `PatrolGoal` or `KeepPostGoal`.

All movement goes through `Travel`, which plans a path at most once a second, sidesteps when it makes
no progress, and reports `BLOCKED` after about nine seconds. Each goal decides what that means: a
patrol skips the waypoint, a tracker tells the network, and a charging robot frees its station.

Robots on `FOLLOW` or `STANDBY` are not operational, so the network leaves them alone.

`Stations` lists charging stations. Blocks add and remove themselves, and a unit claims one before
setting off, so nothing ever searches the world for a station.

**Driving dinosaurs.** `DinosaurGateway.drive` adds one goal to the dinosaur that outranks its own and
lapses about a second and a half after the last call. Nothing is removed or replaced, so natural
behavior returns by itself even if the robot is destroyed. Mind control in phase 4 builds on this.

**A new ground robot** extends `SecurityRobot`. **Anything else**, such as a drone, implements
`SecurityUnit`, calls `Facility.connect` when it joins the server level and `Facility.disconnect` when
it leaves. The `Incident` passed to `onAssigned` always holds the dinosaur's latest shared position and
the full crew.

## Models and animations

Robots are built by scripts in `tools/models`, not by hand. `kit.py` holds the shared tools: boxes on
bones, painted textures, GeckoLib files and a preview. `motion.py` solves legs. `brad.py` describes the B.R.A.D. Run
`python3 tools/models/brad.py <folder>` (or `brad_x.py`) to rebuild its files and draw previews; never edit the
generated files.

Leg animations are solved from where the feet should be. The script prints the ground speed at which
planted feet do not slide; `BradEntity.WALK_PACE` and `RUN_PACE` must equal it, and in-game tests
measure that the robot really moves that fast. Change a gait and you change all three.

Eyes are recolored and lit on their own bone while the robot is drawn, so glowing costs nothing extra.

## Testing

| Layer | Proves |
|---|---|
| Unit tests | Assignment rules, escape detection, tablet layout at every window size |
| In-game tests | The gateway against real dinosaurs, a full escape and return, every robot behavior, server load, saving |
| Dedicated server restart | A real server saves an open escape and resumes it |
| Client screenshots | The game renders, the tablet opens in play, and every page can be inspected |
