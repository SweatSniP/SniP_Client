# SniP Client 1.1 (standalone Fabric mod, Minecraft 1.21.11)

No Meteor needed. Needs Fabric Loader 0.18+ and Fabric API for 1.21.11.

## What's new in 1.1
- One tabbed window (Finders, ESP, Tracers, Visuals, Settings, About) with a dark theme and 6 accent colors.
- Faster scanning: nearest chunks first, shared per-tick time budget, per-block caching, no rescan when you change a threshold.
- Tracer lines: half-transparent lines from your crosshair to the nearest finds, through walls.
- Cave Analyzer: scores underground air volume (overworld).
- Better Sus Chunk Detector: player-made block mix, straight 1x2 tunnels (strip mines/highways), variety bonuses, village down-weighting.
- ESP: exact outlines for chests, barrels, shulkers, ender chests, furnaces, hoppers/dispensers, spawners, beds, signs, enchant/brew/beacon.

## Use
1. Put the jar in `mods` with Fabric API.
2. Press Right Shift in game.
3. Finders tab: click a finder to turn it on. "Line" toggles its tracer. < > change the threshold (lower = more results).
4. Settings are saved automatically to `config/snip-client.json`. Commands: `/snip list`, `/snip clear`.

## Build
GitHub: upload this folder (keep `.github`), then Actions > latest run > Artifacts > snip-client-jar.
Local: JDK 21 + Gradle 9.2.1, then `gradle build`; jar is `build/libs/snip-client-1.1.0.jar`.
