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

## Building

| Command | What it does |
|---|---|
| `./gradlew build` | Compiles, runs unit tests, and writes the jar to `build/libs` |
| `./gradlew runClient` | Starts the game with the mod and its dependencies |
| `./gradlew runGameTestServer` | Runs the in-game tests |
| `python3 tools/server_restart_test.py` | Checks saving on a real dedicated server |
| `python3 tools/validate_assets.py` | Checks models, textures and translations |
