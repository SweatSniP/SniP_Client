# SniP Client 4.0 (Minecraft 1.21.11, Fabric)

Press **Right Shift** to open the window. Everything is in tabs: Finders, Blocks, ESP, Camera, Crosshair,
Combat, Builder, Visuals, Extras, HUD, Hotkeys, Theme, Presets.

## New in 4.0
- Rounded windows with any radius (0-40 px), Round / Chamfer / Square corners, per-corner on/off (Theme > Corners).
- Sus Chunk Detector v2: scans underground, highlights the whole chunk column (visible from above) with a bright box
  on the suspicious part, colours by strength (yellow / orange / red), tunnel + shaft + stairway detection,
  and filters villages, strongholds, mineshafts, dungeons and igloos. "Underground only" switch.
- Refresh buttons and hotkeys for the sus chunks, the block finder and everything.
- Instant chat-command hotkeys: /rtp /ah /friends /home /sell (Extras tab).
- Crosshair: fixed centering for every size/thickness, and an inverted-color option.
- Blocks tab: blocks without an item icon get a colour swatch.
- Fullbright, Zoom (hold key), death position (chat, HUD, box and line), screenshots.
- HUD widgets (FPS, coordinates, health, armor, speed, direction, clock, ping) with a drag-and-drop editor, and a minimap
  (square/circle, size, zoom, shows finder results and players).
- Ten logo styles and three logo fonts.

## Also in 4.0
- Modules tab: card grid with category pills, big ON/OFF buttons and a gear that opens each module's settings.
- Spotify panel (Spotify tab, HUD widget, hotkeys). Put a token in config/snip-spotify.json. Controls need Premium.
- Emote wheel (hold G by default) with 8 emotes done through normal movements, so others see them.
- Particle cosmetics: halo, wings, orbs, trail, aura (you see them in third person or freecam).
- Textures tab: recolours the game's own block and entity textures into resourcepacks/SniP Custom.zip and turns it on.
- Route recorder: record, save (3 slots) and replay your path.

## Build
Run the GitHub Actions workflow, or `gradle build`. The jar is `build/libs/snip-client-4.0.0.jar`.
