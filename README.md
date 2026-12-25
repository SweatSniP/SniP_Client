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

## 5.2

- **Sus Chunk Detector and Base Finder now use a deep zone** (default Y -60 to -30, adjustable in the Finder tab: "Deep zone only", "Zone bottom Y", "Zone top Y"). Blocks, tunnels, shafts and stairways outside the zone are never counted, and blocks inside it count double. Overworld only.
- **Skins** (Cosmetics > Skin): 10 built-in skins, your own 64x64 .png files from the `snip-skins` folder in your game folder, a live colour editor (hue, saturation, brightness, per body part tints), wide/slim arms, and skin layer toggles. Only you see your skin.
- **Invisible armor**: now blanks the armor in the render data (works per slot: helmet, chestplate, leggings, boots) in addition to the layer hook.
- 12 more logo styles (42 total), 10 more menu backgrounds (32 total), about 45 more sound choices, all new text translated.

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

## 5.3
- Glow and click effects no longer poke square corners out of round buttons; switches are always pills.
- New Hooks (status) list at the bottom of the Helpers tab shows which game hooks ran.
- Invisible armor is hooked in three places (layer, piece, render data).
- Sus chunk: more natural-structure filters (ancient city, trial chamber, stronghold, mineshaft, dungeon), "several kinds of evidence" rule, confidence tags, Sus sensitivity setting.
- New cosmetics: 10 hats, 7 face items, 6 pets, 5 auras, 3 capes.

## 5.4
- New "Auto" tab: Auto Miner (/rtp, dig down to a Y level, tunnel, follow Sus Chunk / Base Finder flags, safety stops), Trident helper (fixed delay, Riptide only), Chest Memory (look at a chest to see what you saw inside; `/snip chests <item>` searches), Safe-walk, Auto-sprint, Auto-eat, durability warning, Auto-tool, Hotbar refill, Player alert.
- Everything runs at plain fixed timing. Nothing tries to look human or hide from a server.

## 5.5
- Menu reworked: 6 categories on the top row (Home, Find, Auto, Visuals, HUD, Style), each with its own tabs.
- Auto Miner fixed: it now holds the real attack key on the block it is aiming at (the game cancelled the old method every tick). New 3x3 tunnel option.
- Trident helper fixed: waits for the dash to end before charging again.
- Hotbar refill rewritten: remembers each hotbar slot, refills the moment a stack runs out, optional early refill.
- Auto Builder: 10 new shapes (filled box, solid sphere, dome, cylinder, ring, cone, spiral stairs, tunnel arch, checker floor, hollow pyramid).
- 11 new HUD widgets (miner status, chest count, nearest waypoint, trident releases, block position, blocks per second, dimension, game mode, flagged chunks, free slots, offhand).

## 5.6
- Auto Miner digs straight down (vertical shaft) to the target Y, then tunnels. At low hearts it sends /home N (default 3) and stops. Hearts are shown as hearts.
- Menu: tabs are now a flat list on a dark strip, clearly different from the buttons in the content.
- Hotbar refill uses plain pick-up / put-down clicks. Trident helper and refill show a live status line in the Auto tab.

## 5.7
- Auto Miner: seals water out of the shaft (3 lower, block 3 above), /rtp again when falling with nothing solid below, Loop button, leaves the server when a real player comes near, fills one-block holes in the tunnel floor, many stuck cases now restart instead of stopping.
- Trident helper waits for the dash to really start and end before charging again.
- Sus Chunk Detector and Base Finder are more sensitive (one-time reset of the saved thresholds).

## 6.0
- Trident helper: while locked (from release until the dash ends) your right mouse button is ignored completely, including queued clicks.
- Auto Miner: only chases flags above a score you choose, less twitchy cave check, mines ores next to the tunnel, optional torches.
- Auto Builder: hollow, mix a second block, mirror, build order.
- Menu: 10 button styles, 10 tab styles, 10 category styles, 10 more themes, 12 more accent colours.

## 7.0
- ONE Base Finder: the Sus Chunk Detector is merged into it. It needs several kinds of player-made evidence together (storage plus beds/workstations/furnaces/redstone/building blocks) in the deep zone (default -60 to -30). Tunnels, shafts and holes no longer count. Fewer, surer flags with HIGH / medium / low confidence.
- Trident helper: right-click is now blocked by a mixin from release until the dash ends; the Auto tab shows a live debug line (heartbeat, using, ticks, water, dash).
- Hotbar refill: now one SWAP click (same as hover + number key). New "Test refill now" button and a tick counter.
- Auto Miner: no longer stops for a missing floor (it bridges or drops up to a set height), dives through water (digs lower, seals above, sinks faster), wanted-block mode (diamond, debris, chests, spawners...), direction, sprint, time limit, pickaxe limit, ore reach and more. Auto tab now has 4 pages.
- Menu: new Theme > Spacing page (row spacing, button height, tab gap, category gap, scroll speed, Compact/Normal/Roomy), tooltips, hover glow, left-aligned buttons, header lines.
- New: Auto-respawn (with optional /home N afterwards).
