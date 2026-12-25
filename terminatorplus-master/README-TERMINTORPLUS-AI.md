# TerminatorPlus AI (experimental fork)

This is an additive fork of HorseNuggets' TerminatorPlus 4.5.1-BETA source. The original API, legacy agent, neural-network implementation, existing `/bot`, `/ai`, and `/botenvironment` command classes, and NMS-backed fake-player implementation are retained.

## Compatibility

- Upstream source README documents Paper 1.21.1 and uses NMS classes; this fork changes the build target to Paper 1.21.11.
- This fork targets Java 21 and Paper 1.21.11. Java 17 and Paper 1.20.4 are **not supported by this build** because the upstream plugin uses NMS classes and Paper-specific mappings. The fork is pinned to the 1.21.11 dev bundle.
- Do not assume compatibility with arbitrary Paper 1.21.x releases; test each server build independently.
- Experimental software: back up and test on staging before production use.

## Added commands

All commands require `terminatorplus.manage` (default: OP).

- `/terminator help`
- `/terminator add <name>` — creates an original Terminator fake-player at the sender's location (in-game only).
- `/terminator remove <name>`
- `/terminator list`
- `/terminator follow <npc> <player>`
- `/terminator stop <npc>`
- `/terminator come <npc>` — follows the command sender (in-game only).
- `/terminator status`

Original commands remain: `/bot`, `/ai`, `/botenvironment`, `/terminatorplus` (also `/tplus`).

## AI behavior and limitations

The controller periodically applies movement through the original Terminator entity's `walk`, `jump`, `faceLocation`, and `attack` methods. It uses a bounded local A* search over walkable two-block-high cells and a short-distance fallback. It reacts when the followed player damages a Monster or is damaged by a Monster. Attacks have a per-NPC cooldown.

Automatic block placement is intentionally disabled: the plugin cannot safely infer region-protection ownership or whether a block belongs to a player build. It will not scaffold or place temporary blocks. Pathfinding is a bounded local heuristic, not a full Minecraft navigation engine; it can fail around complex terrain, liquids, unloaded chunks, doors, fences, or unusual elevations.

## Build and installation

Run `./gradlew clean build` with JDK 21 and network access to Gradle and Paper Maven repositories. Copy the distributable JAR from the root project's `build/libs/` into the Paper server's `plugins/` directory, then start Paper 1.21.11. Grant `terminatorplus.manage` only to trusted users.

## Test status

Source changes have been made, but compilation and live-server tests have **not** completed in the current environment. No runtime or compatibility test is claimed until a successful build and Paper test run are recorded.
