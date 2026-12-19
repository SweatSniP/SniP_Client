package dev.snip;

import java.util.List;

public final class Finders {
    private Finders() {}

    public static final List<Finder> ALL = List.of(
        new Finder("base-finder", "Base Finder",
            "All-in-one: storage, beds, workstations, redstone, building blocks, portals, farms.",
            12, 255, 60, 60,
            id -> {
                if (Ids.storage(id)) return 3;
                if (Ids.bed(id)) return 3;
                if (Ids.portal(id)) return 5;
                if (Ids.workstation(id)) return 2;
                if (Ids.smelter(id)) return 2;
                if (Ids.sign(id)) return 2;
                if (Ids.redstone(id)) return 1;
                if (Ids.glass(id) || Ids.concrete(id) || Ids.wool(id) || Ids.building(id)) return 1;
                if (Ids.farm(id)) return 1;
                return 0;
            }, null),

        new Finder("sus-chunk-detector", "Sus Chunk Detector",
            "Flags chunks with a suspicious mix of player-made blocks. Fewer false positives.",
            15, 255, 120, 0,
            id -> {
                if (Ids.storage(id)) return 3;
                if (Ids.bed(id)) return 3;
                if (Ids.portal(id)) return 5;
                if (Ids.workstation(id)) return 2;
                if (Ids.smelter(id)) return 2;
                if (Ids.sign(id)) return 1;
                if (Ids.redstone(id)) return 1;
                if (Ids.glass(id) || Ids.concrete(id) || Ids.wool(id) || Ids.building(id)) return 1;
                return 0;
            },
            (total, counts) -> {
                boolean hasStorage = false, hasLiving = false;
                for (String id : counts.keySet()) {
                    if (Ids.storage(id)) hasStorage = true;
                    if (Ids.bed(id) || Ids.workstation(id) || Ids.smelter(id)) hasLiving = true;
                }
                int score = total;
                if (hasStorage && hasLiving) score += 10; // storage next to a bed/furnace/workstation
                if (counts.size() >= 5) score += 10;      // many different artificial block types
                return score;
            }),

        new Finder("storage-finder", "Storage Finder",
            "Chests, barrels, shulkers, hoppers and furnaces (stash finder).",
            4, 255, 170, 0,
            id -> Ids.storage(id) ? 3 : (Ids.smelter(id) ? 1 : 0), null),

        new Finder("build-finder", "Build Finder",
            "Glass, wool, concrete, bricks and other blocks players build with.",
            30, 80, 160, 255,
            id -> (Ids.glass(id) || Ids.concrete(id) || Ids.wool(id) || Ids.building(id)) ? 1 : 0, null),

        new Finder("redstone-finder", "Redstone Finder",
            "Redstone contraptions, pistons, observers and farms.",
            8, 255, 40, 40,
            id -> Ids.redstone(id) ? 1 : 0, null),

        new Finder("farm-finder", "Farm Finder",
            "Farmland, crops, composters, hay. Villages can false-positive.",
            25, 80, 220, 80,
            id -> Ids.farm(id) ? 1 : 0, null),

        new Finder("portal-finder", "Portal Finder",
            "Nether portals and large obsidian builds.",
            3, 170, 60, 255,
            id -> Ids.portal(id) ? 5 : (Ids.obsidian(id) ? 1 : 0), null),

        new Finder("light-finder", "Light Finder",
            "Torches, lanterns, glowstone. Mineshafts can false-positive.",
            12, 255, 255, 90,
            id -> Ids.light(id) ? 1 : 0, null)
    );

    public static void applyConfig(SnipConfig cfg) {
        for (Finder f : ALL) {
            SnipConfig.State s = cfg.finders.get(f.id);
            if (s != null) {
                f.enabled = s.enabled;
                f.threshold = Math.max(1, s.threshold);
            }
        }
    }
}
