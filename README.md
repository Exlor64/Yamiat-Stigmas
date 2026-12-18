# Yamiat Stigmas

A Minecraft mod that gives selected players individualized supernatural powers called Stigmas.

## Project targets

- Minecraft 1.21.1
- NeoForge
- Java 21
- Author: Ex
- Initial development version: 0.1.0
- Mod ID: `yamiat_stigmas`

## Core design

- Stigmas are assigned to specific players by UUID and persist across deaths, server restarts, and username changes.
- A configurable activation keybind toggles the assigned Stigma on or off.
- When inactive, controls behave normally.
- When active, individual Stigmas can use existing attack, use, movement, jump, sneak, sprint, and other inputs, including combinations, holds, and release events. Additional contextual keys may be provided for powers that need them.
- Each Stigma defines its own behavior, abilities, costs, cooldowns, progression, drawbacks, and presentation. There is no mandatory shared energy system.
- The server is authoritative for ownership, activation, and ability effects. Clients handle input and presentation.
- Administrative commands will support assignment, removal, inspection, and testing.

## Development roadmap

1. Set up a Java 21 NeoForge 1.21.1 development project.
2. Implement the persistent ownership, activation, and input framework with multiplayer-safe networking.
3. Implement the first player-specific Stigma once its design is specified.
4. Test on both the client and dedicated server, then produce versioned builds.

## Status

Design and repository initialization. Gameplay implementation and build verification have not begun.
