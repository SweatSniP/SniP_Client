# SniP Client (standalone Fabric mod, Minecraft 1.21.11)

No Meteor needed. Needs Fabric Loader 0.18+ and Fabric API for 1.21.11.

## Use
1. Put the jar in your `mods` folder (with Fabric API).
2. In game press **Right Shift** (rebindable in Controls > "SniP Client").
3. Click a finder to turn it ON. Start with **Base Finder** and **Sus Chunk Detector**.
4. Walk around. Boxes show through walls, the HUD shows the nearest find, coordinates go to chat.
5. The number next to each finder is its threshold: lower finds more (more false positives).
   Settings save automatically. Commands: `/snip list`, `/snip clear`.

## Getting the single .jar (pick one)

### A) No setup: GitHub builds it for you
1. Create a new GitHub repo and upload everything in this folder (keep the `.github` folder).
2. Open the repo's **Actions** tab, open the latest "build" run, and download the **snip-client-jar** artifact.
3. Unzip it: that is your one `snip-client-1.0.0.jar`.

### B) Build locally
1. Install JDK 21 and Gradle 9.2.1 (https://gradle.org/install/). No wrapper is needed.
2. In this folder run: `gradle build`
3. Your jar is `build/libs/snip-client-1.0.0.jar`.

If a dependency version fails to resolve, update the numbers in `gradle.properties`
from https://fabricmc.net/develop.

## Notes
- Written against the 1.21.11 Fabric docs (Mojang mappings). I could not compile it where I wrote it,
  so if the build prints errors, send them back and they are quick to fix.
- Detection only reads chunk data your game already received, so it sees what is loaded (your render distance).
