# SniP Client 5.0 (Minecraft 1.21.11, Fabric)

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
- Emote wheel (hold G by default) with 8 emotes done through normal movements, so others see them.
- Particle cosmetics: halo, wings, orbs, trail, aura (you see them in third person or freecam).
- Textures tab: recolours the game's own block and entity textures into resourcepacks/SniP Custom.zip and turns it on.
- Route recorder: record, save (3 slots) and replay your path.

## Build
Run the GitHub Actions workflow, or `gradle build`. The jar is `build/libs/snip-client-5.0.0.jar`.

## New in 5.0
- Spotify removed.
- Zoom: hold the zoom key (C by default) and scroll the mouse wheel to zoom in or out. The hotbar does not scroll. Zoom goes past Minecraft's FOV 30 limit.
- Crosshair: per-arm lengths, separate X/Y gaps, separate horizontal/vertical thickness, rotation, scale, ring, round or colored dot, outline color, shadow, pulse, chevron and star shapes.
- Minimap: every block is colored from its real texture (4x4 texture grid when zoomed in), biome tints, relief shading, water depth, and an automatic cave view when you are underground.
- Smooth window corners and resize handle (drawn at real screen-pixel resolution).
- Logo: 8 fonts, 20 styles.
- Invisible armor (Extras tab): Off, Only mine, Everyone. Uses two small mixins; if the game's method is not found they are skipped.

## 5.1

- 9 menu languages (English, Deutsch, Français, Español, Português, Italiano, Polski, Русский, Magyar). Change it live in Theme > Language, no restart. Only menu text is translated; some live HUD text stays English.
- Sounds tab (menu click, toggle, hit, kill, low health, pickup) with sound choice, pitch and volume. Menu click ripples and a glow that follows your mouse.
- Combat feedback: hit marker, hit/kill sounds, low-health warning, damage tint. TNT timer above lit TNT. Pickup display.
- Block outline with full style, colour, opacity, thickness, rainbow and pulse.
- Portal screens, hotbar scroll stop, low fire, much stronger zoom (hold key + wheel, up to 1000x), smoother emotes.
- Inventory search (Ctrl+F), shulker peek, enchantment descriptions.
- New HUD widgets: watermark logo, CPU, GPU, VRAM (NVIDIA only, via nvidia-smi), fall damage, ender pearl cooldown, stopwatch, saturation bar, pickups.
- 3D cosmetics (hats, face items, shoulder pets, capes, auras). Built in, only you see them. Skins and capes from skin websites are not possible.
- Minimap rewritten as one smooth texture, 9 zoom levels, rotation, mobs/items/players, waypoints, chunk lines. Turn on "Fix map colours" if colours look swapped.
- New mixins (all optional, skipped silently if a target is missing): portal, hotbar scroll, fire, FOV.

## 5.0.1
- Fast rounded corners (sprites), cheaper animated backgrounds (22), 30 logo styles
- Tab bar can sit Left / Top / Right / Bottom
- Block finder shows the real texture for blocks without an item
- 20 new HUD widgets (keystrokes, CPS, potions, biome, Nether coords, light level, RAM, session time, target block, item counts, durability, hunger, XP, chunk, inventory slots, world time, players, server, armor %, yaw/pitch); the HUD editor pages through them
- Waypoints (box + line, per dimension) and a "copy my coordinates" hotkey in the Extras tab
