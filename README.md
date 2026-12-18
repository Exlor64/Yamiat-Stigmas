# Yamiat Stigmas

Individual supernatural abilities for specific Minecraft players.

**Minecraft 1.21.1 · NeoForge · Java 21 · Author: Ex · MIT**

## 0.2.3 — Wisp disruption and reactivation cooldown

Skybound Architect automatically returns to normal form after any accepted health or absorption damage (including environmental damage). The hit is not prevented, and a pending building stroke is discarded. Every end of the form, including manually toggling off, energy exhaustion, or damage, starts a server-side five-second reactivation cooldown (100 game ticks at 20 TPS). Energy recovers normally during cooldown, but activating again is blocked until it expires. Damage while inactive does not extend the cooldown, and rapid reconnects cannot bypass it within the same running server. The action bar and status command show time remaining. Change its duration with `/stigma config skybound_architect cooldown 5` (0–300 seconds); the setting takes effect on the next deactivation.

## 0.2.2 — Physical wisp visuals and surface-following drawing

The wisp now has a small, solid, animated white-gold flame body with a faceted luminous surface and a fading trail of miniature sparks. The model and its sparks are rendered locally for every observer rather than broadcast as vanilla particles. In first person, the camera's own wisp body and all its sparks are hidden, including any trail already in flight; other players still see them. Third person shows the full form. Flight, collision and energy are unchanged.

Freehand now follows the actual block faces under the crosshair, including floor-to-wall and wall-to-ceiling transitions. Scroll extrudes every painted section along its own outward normal. Overlapping corner cells are deduplicated, and interpolated freehand cells need a real supporting block. A ray that misses terrain adds no freehand sample. Lines and geometric shapes retain their original fixed plane; Ctrl + scroll still switches modes during a drawing. Update both server and client (network protocol 3).

## 0.2.1 — Lower flight drain

Skybound Architect now defaults to 0.25 Stigma energy per second while active. Existing saved server configuration is preserved; use `/stigma config skybound_architect drain 0.25` to update an existing setting.

## 0.2.0 — Skybound Architect remote construction

While transformed, hold a placeable block in your main hand and look at a block face within **24 blocks** of the wisp (configurable and scaled). Hold your normal use/right-click binding to begin a drawing; look around to trace (geometrical modes use the starting plane; freehand follows surfaces as of 0.2.2). Scroll to adjust extrusion layers outward from the original face. Release use to commit the preview. Hold **Ctrl + scroll** to switch between modes, even while drawing:

- Freehand: draw continuously over block faces, then extrude each section along its own normal.
- Line: straight line between the starting and ending cells.
- Filled square / filled circle: a square or filled disc defined by the drag width, extruded solidly.
- Hollow cube / sphere / pyramid: drag sets the square footprint; scroll changes the outward depth/height (a cube or sphere can stretch into a cuboid or ellipsoid).

The preview is a gold per-block wireframe; blocked or out-of-reach cells appear red. The server validates the start, plane, limits, current range, ownership, held item, energy and inventory. Normal NeoForge placement events apply; only air cells are filled, and multi-position block items are not supported by this prototype. Materials with identical item components in the rest of the main inventory/hotbar are consumed first, then matching offhand blocks, and finally the held stack. Even creative testers must supply blocks. Only successful placements cost additional energy, **0.1 per block** by default; the normal flight drain also applies. Construction stops when energy or supplies run out. Changing the held item, opening a menu, or leaving wisp form cancels the preview.

Server configuration (all values can be viewed or set with the corresponding command):

| Setting | Default | Command suffix under /stigma config skybound_architect |
|---|---:|---|
| Base building reach | 24 blocks | build_reach |
| Energy per successfully placed block | 0.1 | build_cost |
| Maximum extrusion layers | 32 | build_max_depth |
| Maximum blocks per drawing | 1024 | build_max_blocks |

The effective reach is capped at 128 blocks and the server limits a single drawing to at most 4096 planned blocks, even with large config values. Square/circular shapes have a maximum footprint width of 128 blocks. Both client and server must update to 0.2.0 (the network protocol changed).

## 0.1.1 — Operator testing

Use `/stigma test skybound_architect` to temporarily test a Stigma without transferring ownership. Test grants start with full independent energy, use the normal activation controls, and support `/stigma status` and `/stigma energy <player> <amount>`. Use `/stigma test clear` to deactivate and restore normal ownership. Test grants are self-only, require operator permission level 2, and are cleared on logout, loss of operator permissions, or server shutdown. Your genuine Stigma’s stored energy does not change during testing. All registered Stigmas will be listed under the test command.

## 0.1.0 — Skybound Architect

The initial Stigma belongs exclusively to the authenticated UUID of `1carus___`. The server records the binding persistently when that player joins. Subsequent username changes do not alter ownership. An offline-mode or UUID-changing authentication proxy may require an administrator to assign the actual server-side UUID using the command below.

Press **G** (configurable under Controls → Yamiat Stigmas) to transform into a wisp of light. Normal movement controls provide creative-style flight: WASD, jump to ascend, sneak to descend. The transformation is tethered to a fixed 3D sphere centered at the activation position. At the boundary, outward velocity is removed and the player is corrected within the sphere. Solid-block collision remains enabled, and the form ends if it cannot safely enforce the boundary.

In this initial prototype, the wisp cannot attack, mine, or use blocks/items, is not invulnerable, and retains its normal collision box. Toggle off, run out of energy, die, change dimension/game mode, or disconnect to end the form. It does not grant sustained flight after deactivation. The normal player model and first-person hands are hidden; see the 0.2.2 section for the current wisp visuals.

Both client and dedicated server require the mod. Ownership and energy are stored in the world's saved data; the active form is not intended to persist across logouts.

## Server balance

The server config controls balance, and the in-game commands below update the same config immediately and persist changes. Server-wide and individual scales multiply together. For Skybound Architect they scale the base radius, while energy settings remain separately configurable.

| Setting | Default |
|---|---:|
| Global scale | 1.0 |
| Skybound Architect scale | 1.0 |
| Base radius | 24 blocks |
| Maximum Stigma energy | 100 |
| Active drain | 0.25 energy/second |
| Reactivation cooldown | 5 seconds |
| Inactive recharge | 2.5 energy/second |

At default settings this permits up to 400 seconds (6 minutes 40 seconds) of continuous use without construction and a 40-second recharge at 20 ticks per second. Inactive energy regenerates while the owner is online, not while offline.

### Commands

| Command | Purpose |
|---|---|
| /stigma test skybound_architect | Temporarily give yourself a test-only Stigma |
| /stigma test clear | Remove your test grant and resume genuine ownership |
| /stigma status | Inspect your Stigma |
| /stigma inspect <player> | Inspect another player |
| /stigma owner skybound_architect | Show bound owner UUID |
| /stigma scale global [value] | Inspect/set every Stigma's global multiplier |
| /stigma scale skybound_architect [value] | Inspect/set this Stigma's multiplier |
| /stigma config skybound_architect | Inspect effective configuration |
| /stigma config skybound_architect radius [value] | Inspect/set the base radius |
| /stigma config skybound_architect capacity [value] | Inspect/set energy capacity |
| /stigma config skybound_architect drain [value] | Inspect/set energy drained per second |
| /stigma config skybound_architect regen [value] | Inspect/set energy regenerated per second |
| /stigma config skybound_architect cooldown [seconds] | Inspect/set reactivation delay in seconds |
| /stigma energy <player> <amount> | Set a player's current energy |
| /stigma assign skybound_architect <player> | Transfer exclusive Stigma ownership to an online player |
| /stigma revoke skybound_architect | Revoke the Stigma (disables its default automatic binding) |

Administrative commands require permission level 2. Multipliers accept 0.1–10; the base radius accepts 1–128 blocks. Scaling can be modified during gameplay; changing it also changes the effective radius of an existing transformation.

## Development

Build using JDK 21:

```sh
./gradlew build
```

On Windows use `gradlew.bat build`. The source includes a dependency-free balance rules regression test, also registered as `stigmaRulesTest` in Gradle.

## Verification status

The dependency-free balance, test-session, geometry and inventory selection rules passed 115 checks. GitHub Actions compiles the mod and runs the checks using Java 21; the workflow also publishes a JAR artifact on success. The first CI run compiled the Minecraft/NeoForge sources successfully. Live client/dedicated-server gameplay, including visuals and movement under latency, still requires testing.
