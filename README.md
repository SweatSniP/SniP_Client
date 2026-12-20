# SniP Client 3.0 (standalone Fabric mod, Minecraft 1.21.11)

Needs Fabric Loader 0.18+ and Fabric API for 1.21.11.

## Hotkeys (rebindable in the Hotkeys tab)
- Right Shift: open the SniP window
- Right Alt: freecam

## Tabs
Finders, Blocks, ESP, Camera, Crosshair, Combat, Builder, Visuals, Hotkeys, Theme, Config.

## Auto Builder
Put .litematic, .schem or .nbt files in `.minecraft/snip-schematics`, or generate a built-in shape.
Blocks go down in their default state (stair direction, slab half etc. are not copied).

## Build
GitHub: upload everything (keep `.github`), Actions > build > Run workflow > Artifacts.
Local: JDK 21 + Gradle 9.2.1, then `gradle build`; jar is `build/libs/snip-client-3.0.0.jar`.
