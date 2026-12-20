# SniP Client 2.0 (standalone Fabric mod, Minecraft 1.21.11)

No Meteor needed. Needs Fabric Loader 0.18+ and Fabric API for 1.21.11.

## Hotkeys (all rebindable in the Hotkeys tab)
- Right Shift: open the SniP window
- Right Alt: freecam (camera flies through walls, your character stays put)

## The window
Drag it by the title bar. Tabs: Finders, Blocks, ESP, Camera, Visuals, Hotkeys, Theme, Config.
- Finders: click a card to turn it on/off; right click (or the = button) opens its own settings window
  (max distance, threshold, tracer, hotkey).
- Blocks: pick any block in the game; every one that is loaded nearby gets a box and a line.
- Theme: themes, accent color, opacity, corner roundness, window size.
- Config: save, load, update and delete named configs.

## Build
GitHub: upload everything (keep `.github`), then Actions > build > Run workflow > Artifacts.
Local: JDK 21 + Gradle 9.2.1, then `gradle build`; jar is `build/libs/snip-client-2.0.0.jar`.
