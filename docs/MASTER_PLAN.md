# MantahCorp — Master Development Plan

I want you to develop my dream Minecraft mod, MantahCorp, inspired by Mantah Corp from Jurassic World: Camp Cretaceous.

The goal is to create a complete, autonomous dinosaur research, containment, security and environmental control system.

## 1. Project Setup

We are starting completely from scratch in this GitHub repository:

https://github.com/SilenceDC/MantahCorp

This is a new project, not a continuation of MantahCorpTechnology or MantahCorpAdvancedSecurity.

Do not rely on code, models, textures or implementations from our previous projects.

Build a clean, modular and scalable foundation from the beginning. All systems should be designed to communicate with one another without requiring major architectural rewrites later.

### Technical Requirements

- Minecraft 1.21.1
- NeoForge 21.1.267
- Java 21
- GeckoLib 4.9.5
- Jurassic Reborn 1.4.2
- Citadel 2.7.1

**IMPORTANT: Jurassic Reborn provides all dinosaur entities. Do not develop our own dinosaurs. All tracking, mind control, containment, research and security systems must integrate with Jurassic Reborn dinosaurs.**

My testing computer has an RTX 3060, Intel i5-12400F and 16 GB DDR4 RAM.

Performance, reliability and visual quality are extremely important.

Establish GitHub Actions for automated builds, testing and asset validation from the beginning.

## 2. Normal B.R.A.D. Robots

- High-quality quadrupedal robot model inspired by the normal B.R.A.D.
- Cream-colored armor and dark mechanical components.
- Four fully articulated legs.
- Animated feet, neck, jaw, eyes and tail.
- Smooth walking, running, turning, sitting, idle and charging animations.
- Autonomous patrols and guard positions.
- Configurable patrol waypoints.
- Dinosaur detection and tracking.
- Follow, stay, patrol, return and standby commands.
- Intelligent pathfinding around obstacles.
- Automatic return to charging stations.
- Individual identification numbers and customizable names.
- Communication with other robots and drones.
- Ability to detect and report escaped Jurassic Reborn dinosaurs.
- Cooperation with other security units during containment operations.

Normal B.R.A.D.s and B.R.A.D.-Xs must be separate entities with different models, capabilities and behaviors.

## 3. B.R.A.D.-X Robots

- High-quality humanoid robot model.
- Detailed mechanical components.
- Smooth walking, running, idle and action animations.
- Autonomous facility security patrols.
- Configurable guard positions.
- Protection and escort of designated personnel.
- Response to containment breaches.
- Ability to escort escaped dinosaurs back into containment.
- Cooperation with normal B.R.A.D.s and containment drones.
- Individual and group commands.
- Battery, charging and maintenance systems.
- Intelligent pathfinding and obstacle avoidance.

## 4. Containment Drones

- High-quality flying drone models.
- Properly animated spinning rotors.
- Smooth flying and hovering animations.
- Autonomous patrols and manual tablet commands.
- Dinosaur tracking and pursuit.
- Tranquilizer gas that works with Jurassic Reborn dinosaurs.
- Four-drone containment formations.
- Animated, blinking orange energy barriers connecting the drones.
- Intelligent positioning around differently sized dinosaurs.
- Dynamic formation adjustments when dinosaurs move.
- Automatic charging and docking.
- Communication with B.R.A.D.s and B.R.A.D.-Xs.
- Coordinated dinosaur recovery operations.
- Ability to escort escaped dinosaurs back to their designated containment areas.
- Intelligent flight navigation around buildings, terrain and obstacles.
- Automatic recovery when individual drones become unavailable.

## 5. Dinosaur Mind Control System

All functionality must work with existing Jurassic Reborn dinosaurs.

- Implantable dinosaur control chips.
- Individual dinosaur selection.
- Remote movement commands.
- Destination selection.
- Follow, stay, sleep and release commands.
- Designated target selection.
- Emergency override.
- Chip activation, deactivation and removal.
- Ability to control multiple dinosaurs.
- Smooth transitions between controlled and natural dinosaur behavior.
- Prevent conflicts with Jurassic Reborn's natural dinosaur AI.
- Save control chip information across world and server restarts.
- Allow dinosaurs to return to their natural behavior when control is disabled.

## 6. Artificial Biome Domes

- Support multiple independent domes simultaneously.
- Configurable dome radius and height.
- Automatic dome construction.
- High-quality glass panels and metallic structural supports.
- Functional entrances and airlocks.
- Artificial skies that are only visible inside each dome.
- Artificial sunlight and nighttime.
- Custom clouds beneath the dome ceiling.
- Smooth environmental transitions.
- Independent weather and climate for every dome.

### Climate Presets

- Tropical
- Rainforest
- Desert
- Arctic

### Environmental Features

- Adjustable temperature.
- Adjustable humidity.
- Adjustable lighting.
- Rain.
- Snow.
- Thunderstorms.
- Sandstorms.
- Blizzards.
- Smooth weather transitions.
- Local weather particles and visual effects.
- Natural Minecraft weather and skies must remain completely unaffected outside the domes.
- All climate systems must be optimized for performance.

The artificial sky should feel like an advanced artificial environment instead of simply applying a colored filter to the normal Minecraft sky.

## 7. Mantah Corp Command Tablet

The tablet should be the main control interface for the entire facility.

### Required Sections

- Central facility dashboard.
- Interactive tracking map.
- Dinosaur management.
- B.R.A.D. management.
- B.R.A.D.-X management.
- Drone management.
- Dome climate controls.
- Mind control management.
- Tracking management.
- Security alerts.
- Door and airlock controls.
- Unit battery levels and locations.
- Research database.
- Facility activity logs.
- Paddock management.
- Security network management.

### Interface Requirements

- Professional, futuristic appearance.
- Clear navigation.
- Search and filtering.
- No overlapping buttons or text.
- No background blur.
- Proper scaling across different screen resolutions.
- Multiplayer permissions.
- Responsive controls.
- Real-time updates without unnecessary constant server requests.

Do not implement the problematic monitor and keyboard systems from our previous projects or live 3D camera feeds.

The tablet should be the primary interface for controlling everything.

## 8. Jurassic Reborn Dinosaur Tracking

- Physical tracking collars or implants.
- Unique dinosaur identification numbers.
- Current location.
- Last known location.
- Species information.
- Health information.
- Age and growth information where available.
- Sleeping and unconscious status.
- Mind control chip status.
- Assigned containment area.
- Movement history.
- Automatic escape alerts.
- Missing tracking signal alerts.
- Search and filter dinosaurs through the tablet.
- Allow users to rename tracked dinosaurs.
- Properly support different Jurassic Reborn dinosaur species and sizes.

## 9. Holographic Observation Panels

- Floating holographic dinosaur information panels inside domes.
- Species and identification information.
- Health bars.
- Age and growth percentage.
- Sleeping status.
- Tracking status.
- Mind control chip status.
- Smooth holographic animations.
- Tablet-controlled activation and deactivation.
- Only display relevant nearby dinosaurs.
- Avoid excessive rendering and performance problems.

## 10. Facility Infrastructure

- Large automated security doors.
- Sliding dinosaur containment gates.
- Functional airlock systems.
- Configurable door access permissions.
- Automatic opening for authorized personnel and security robots.
- Door and gate controls through the tablet.
- Emergency lockdown.
- Warning lights.
- Security alarms.
- Keycards and access levels.
- Security barriers.
- B.R.A.D. charging stations.
- B.R.A.D.-X charging stations.
- Drone docking stations.
- Robot storage bays.
- Custom industrial building blocks.
- Laboratory equipment.
- Research equipment.
- Emergency control panels.

Doors must work reliably in multiplayer and should not allow dinosaurs to escape because of simple AI or redstone issues.

Airlocks must prevent both connected doors from opening simultaneously during normal operation.

### Elevators

Added by the owner in December 2026.

- Underground elevators for dinosaurs, and normal elevators for people.
- Personnel elevators with selectable floors.
- Large industrial elevators for transporting dinosaurs and robots.
- Animated elevator doors.
- Floor selection panels.
- Configurable elevator sizes.
- Keycard access permissions.
- Emergency lockdown integration.
- Smooth vertical movement without teleportation.
- Doors, airlocks and elevators are built by hand: place the blocks, mark them, and they connect.
- Blocks mark the floors of an elevator.
- B.R.A.D.s can use elevators too.

## 11. Autonomous Security Network

This is one of the most important parts of the mod.

All B.R.A.D.s, B.R.A.D.-Xs and drones must communicate through a shared security system.

When a Jurassic Reborn dinosaur escapes:

1. The security system detects the escape.
2. An alert appears on the command tablet.
3. Nearby available security units are assigned.
4. B.R.A.D.s locate and track the dinosaur.
5. Drones establish an airborne containment formation.
6. B.R.A.D.-Xs provide ground support.
7. Units coordinate to return the dinosaur to its assigned containment area.
8. Authorized gates open and close when necessary.
9. The dinosaur is confirmed secured.
10. Security units return to their previous assignments.

### Additional Requirements

- Shared dinosaur locations.
- Shared task information.
- Prevention of duplicate and conflicting assignments.
- Automatic backup requests.
- Automatic replacement of unavailable units.
- Battery-aware task assignments.
- Configurable security zones.
- Manual override through the tablet.
- Units must not constantly interrupt their tasks unnecessarily.
- Units must intelligently recover from failed pathfinding.
- Units should know which other units are participating in an operation.
- Configure whether units automatically recover escaped dinosaurs or wait for permission.
- The system should operate without requiring constant player interaction.

## 12. Paddock and Containment Management

- Tool for defining dinosaur containment boundaries.
- Name individual containment areas.
- Assign Jurassic Reborn dinosaurs to paddocks.
- Detect when assigned dinosaurs leave their containment areas.
- Configurable automatic security responses.
- View containment boundaries on the tablet map.
- Display current dinosaur populations.
- Transfer dinosaurs between containment areas.
- Emergency containment lockdown.
- Save all containment information across restarts.
- Support both outdoor containment areas and artificial biome domes.
- Associate specific doors and gates with containment areas.

## 13. Dinosaur Research and Administration

- Jurassic Reborn dinosaur database.
- Individual dinosaur profiles.
- Research records.
- Dinosaur transfer management.
- Health and growth statistics where available.
- Facility activity logs.
- Containment incident history.
- Robot maintenance records.
- Personnel access management.
- Facility statistics.
- Research laboratories.

## 14. Models, Animations and Sound Design

Visual quality should be a major priority.

- Create detailed original models inspired by the supplied references.
- Use high-quality textures and consistent mechanical designs.
- Proper GeckoLib animations.
- No floating or disconnected geometry.
- Properly animated robot joints.
- Smooth animation transitions.
- Animated drone rotors.
- Original robotic sound effects.
- Mechanical footsteps.
- Drone rotor sounds.
- Security alarms.
- Door opening and closing sounds.
- Energy barrier effects.
- Animated warning lights.
- Consistent futuristic industrial visual style.

Do not extract copyrighted models, textures or audio from existing games or media.

Models must be visually inspected inside Minecraft, not just validated as files that GeckoLib can load.

## 15. Performance and Optimization

Performance is mandatory throughout development.

- Avoid unnecessary entity scans every tick.
- Use scheduled and staggered AI updates.
- Optimize dinosaur detection and tracking.
- Use distance-based AI and animation updates where appropriate.
- Avoid unnecessary network packets.
- Cache relevant information.
- Optimize dome rendering and weather particles.
- Optimize large groups of security robots.
- Do not force-load unnecessary chunks.
- Ensure all systems clean up correctly when entities are removed.
- Make all security AI server-authoritative.
- Test single-player and dedicated multiplayer servers.
- Avoid unnecessary rendering of entities outside the player's view.
- Limit expensive pathfinding calculations.
- Only refresh tablet information as frequently as needed.

Test performance with:

- 1 security unit.
- 5 security units.
- 10 security units.
- 25 security units.
- Multiple active domes.
- Multiple Jurassic Reborn dinosaurs.
- A complete containment breach response.

Spawning a few B.R.A.D.s must not cause massive FPS drops.

## 16. Saving and Multiplayer

The following must survive world and server restarts:

- Dinosaur tracking information.
- Mind control chips.
- Robot names and identification numbers.
- Robot assignments.
- Patrol waypoints.
- Dome locations and climate settings.
- Containment areas.
- Security permissions.
- Door configurations.
- Facility logs.
- Dinosaur assignments.
- Charging station assignments.
- Security network configurations.

All important systems must work properly on dedicated multiplayer servers, not only in single-player.

## 17. Development Rules

- Build everything from scratch in the MantahCorp repository.
- Establish clean project architecture before implementing complex features.
- Create a shared system for robot communication, security tasks, dinosaur integration and facility management.
- Maintain compatibility with Jurassic Reborn.
- Verify dependency compatibility before development.
- Do not develop separate dinosaur entities.
- Do not introduce placeholder functionality and claim it is finished.
- Maintain a PROJECT_STATUS.md file.
- Clearly document completed, incomplete and broken features.
- Maintain an architecture document explaining how systems communicate.
- Use GitHub branches and meaningful commits.
- Build and run automated tests after each major development phase.
- Test actual gameplay and visual behavior inside Minecraft whenever possible.
- A successful Gradle build does not prove a feature works correctly in-game.
- Be honest about anything that has not been tested.
- Fix regressions before moving on to unrelated features.
- Prioritize quality, reliability and performance.
- Do not rush through development simply to mark features as completed.

## 18. Development Order

### Phase 1 — Foundation

- Set up the NeoForge project.
- Configure dependencies.
- Establish GitHub Actions.
- Create networking and persistence systems.
- Create the Jurassic Reborn integration layer.
- Establish the shared security network architecture.
- Establish the tablet interface foundation.

### Phase 2 — Normal B.R.A.D.s

- Models and textures.
- Animations.
- AI and pathfinding.
- Patrols.
- Charging stations.
- Tablet integration.

### Phase 3 — B.R.A.D.-Xs

- Models and textures.
- Animations.
- Security AI.
- Charging.
- Tablet integration.

### Phase 4 — Mind Control

- Jurassic Reborn dinosaur control chips.
- Control commands.
- AI compatibility.
- Tablet integration.

### Phase 5 — Containment Drones

- Models and animations.
- Flight AI.
- Tranquilizer gas.
- Containment formations.
- Energy barriers.
- Docking and charging.

### Phase 6 — Facility Infrastructure

- Security gates.
- Automated doors.
- Airlocks.
- Access permissions.
- Emergency controls.

### Phase 7 — Autonomous Security Network

- Shared assignments.
- Escape responses.
- Unit communication.
- Coordinated containment and recovery.
- Automatic gate operation.

### Phase 8 — Artificial Biome Domes

- Multiple independent domes.
- Dome construction.
- Artificial skies.
- Artificial weather.
- Climate controls.

### Phase 9 — Dinosaur Tracking and Paddocks

- Tracking devices.
- Tracking map.
- Dinosaur profiles.
- Containment boundaries.
- Escape detection.
- Holographic observation panels.

### Phase 10 — Complete Command Tablet

- All control interfaces.
- Facility dashboard.
- Security management.
- Climate management.
- Dinosaur management.
- Research and administration.

### Phase 11 — Quality Improvements

- Improve models.
- Improve textures.
- Improve animations.
- Improve AI.
- Add original sound effects.
- Polish interfaces.
- Fix outstanding bugs.

### Phase 12 — Final Testing

- Full multiplayer compatibility testing.
- Performance testing.
- World restart and persistence testing.
- Complete containment breach simulations.
- Jurassic Reborn compatibility testing.
- Visual inspection of all major features.
- Produce a complete, stable JAR.

### After version 1.0

Added by the owner on 23 December 2026. Whatever can cause trouble can be switched off and set as wished.

- Phase 13 — Supplies and power: settings per world, automatic feeding, a supply plane that lands on water with feed, medicine and parts, facility power that can be switched on and off, and two more dome climates, foggy swamp and redwood forest.
- Phase 14 — Laboratory and workshop: samples, analysis, research that unlocks upgrades, robot repairs and upgrades with parts, optional building costs.
- Phase 15 — Living dinosaurs: preferred climates, stress, behavior experiments.
- Phase 16 — Vehicles, in place of hacking and malfunctions, which the owner took out on 25 December 2026 to think about again: off-roaders, large and expensive cars also with electric motors, snow machines, driven by hand or by themselves to a place on the map.
- Phase 17 — Air and sea: aviary domes, underwater barriers, a water drone.
- Phase 18 — Final testing.

## 19. Final Goal

I want to be able to construct an entire Mantah Corp-inspired research island in Minecraft using Jurassic Reborn dinosaurs.

Once the facility is operational, its security robots, drones, artificial environments, tracking systems and containment infrastructure should work together autonomously.

I should be able to manage the entire facility from the command tablet, while the security network handles routine patrols, dinosaur escapes, containment operations and charging without constant manual intervention.

Everything should feel connected. I do not want a collection of separate experimental features.

I want this to feel like a complete, professional Minecraft technology mod with high-quality visuals, intelligent automation, smooth performance and reliable functionality.

Build the mod in structured development phases. Start with the foundation and continue according to the master development plan. Do not sacrifice quality simply to complete the project faster.