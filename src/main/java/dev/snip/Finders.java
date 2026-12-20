package dev.snip;

import java.util.List;

public final class Finders {
    private Finders() {}

    public static final List<Finder> ALL = List.of(
        new Finder("base-finder", "Base Finder",
            "All-in-one: storage, beds, workstations, redstone, building blocks, portals, farms.",
            12, 255, 60, 60, Analyzers.blocks(Analyzers::baseWeight, null)),

        new Finder("sus-chunk-detector", "Sus Chunk Detector",
            "Mix of player-made blocks plus straight 1x2 tunnels. Villages are down-weighted.",
            15, 255, 120, 0, Analyzers.sus()),

        new Finder("cave-analyzer", "Cave Analyzer",
            "Scores underground air volume (about 1 point per 64 blocks). Overworld only.",
            60, 60, 200, 255, Analyzers.caves()),

        new Finder("storage-finder", "Storage Finder",
            "Chests, barrels, shulkers, hoppers and furnaces (stash finder).",
            4, 255, 170, 0,
            Analyzers.blocks(id -> Ids.storage(id) ? 3 : (Ids.smelter(id) ? 1 : 0), null)),

        new Finder("build-finder", "Build Finder",
            "Glass, wool, concrete, bricks and other blocks players build with.",
            30, 80, 160, 255,
            Analyzers.blocks(id -> (Ids.glass(id) || Ids.concrete(id) || Ids.wool(id) || Ids.building(id)) ? 1 : 0, null)),

        new Finder("redstone-finder", "Redstone Finder",
            "Redstone contraptions, pistons, observers and farms.",
            8, 255, 40, 40,
            Analyzers.blocks(id -> Ids.redstone(id) ? 1 : 0, null)),

        new Finder("farm-finder", "Farm Finder",
            "Farmland, crops, composters, hay. Villages can false-positive.",
            25, 80, 220, 80,
            Analyzers.blocks(id -> Ids.farm(id) ? 1 : 0, null)),

        new Finder("portal-finder", "Portal Finder",
            "Nether portals and large obsidian builds.",
            3, 170, 60, 255,
            Analyzers.blocks(id -> Ids.portal(id) ? 5 : (Ids.obsidian(id) ? 1 : 0), null)),

        new Finder("light-finder", "Light Finder",
            "Torches, lanterns, glowstone. Mineshafts can false-positive.",
            12, 255, 255, 90,
            Analyzers.blocks(id -> Ids.light(id) ? 1 : 0, null))
    );

    public static void applyConfig(SnipConfig cfg) {
        for (Finder f : ALL) {
            SnipConfig.State s = cfg.finders.get(f.id);
            if (s != null) {
                f.enabled = s.enabled;
                f.threshold = Math.max(1, s.threshold);
                f.tracer = s.tracer;
                f.range = Math.max(2, s.range);
            }
        }
    }

    public static void resetAll() {
        for (Finder f : ALL) {
            f.enabled = false;
            f.tracer = true;
            f.range = 32;
            f.threshold = f.defaultThreshold;
            f.refresh();
        }
    }
}
