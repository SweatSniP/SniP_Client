# SniP Client 3.1 (standalone Fabric mod, Minecraft 1.21.11)

Needs Fabric Loader 0.18+ and Fabric API for 1.21.11.

## Keys (rebindable in the Hotkeys tab)
- Right Shift: open the SniP window
- Right Alt: freecam

## The window
- Drag the title bar to move it (even partly off screen). Drag the bottom-right corner to resize.
- Buttons in the title bar: minimise, maximise, close. Double-click the title bar to maximise.
- Mouse wheel scrolls the content; there is also a scrollbar.
- Theme > Layout: UI scale (Auto fits the menu to your screen), tab position, blur on/off.

## Tabs
Finders, Blocks, ESP, Camera, Crosshair, Combat, Builder, Visuals, Hotkeys, Theme, Presets.

## Presets
Four slots. Save stores everything in the menu (settings, hotkeys, selected blocks, crosshair, window layout).
Load brings it all back. Delete needs a second click. Hotkeys can load presets too.

## Auto Builder
Put .litematic, .schem or .nbt files in `.minecraft/snip-schematics`, or generate a built-in shape.
Blocks go down in their default state (stair direction, slab half etc. are not copied).

## Build
GitHub: upload everything, Actions > build > Run workflow > Artifacts.
Local: JDK 21 + Gradle 9.2.1, then `gradle build`; jar is `build/libs/snip-client-3.1.0.jar`.
