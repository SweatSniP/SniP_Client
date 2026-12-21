package dev.snip;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.HashMap;
import java.util.Map;
import java.util.function.ToIntFunction;

/** The scoring logic for each finder. */
public final class Analyzers {
    private Analyzers() {}

    // ---------- weights ----------

    public static int baseWeight(String id) {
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
    }

    public static int susWeight(String id) {
        // markers: counted so natural structures can be recognised, but they add nothing to the score
        switch (id) {
            case "bell": case "end_portal_frame": case "cobweb": case "snow_block":
            case "hay_block": case "spawner": case "sculk_shrieker":
                return -1;
            default: break;
        }
        if (Ids.storage(id)) return 3;
        if (Ids.bed(id)) return 3;
        if (Ids.portal(id)) return 5;
        if (Ids.workstation(id)) return 2;
        if (Ids.smelter(id)) return 2;
        if (id.equals("tnt") || id.equals("cauldron")) return 2;
        if (Ids.sign(id)) return 1;
        if (Ids.redstone(id)) return 1;
        if (id.endsWith("rail") || id.equals("ladder") || id.equals("scaffolding")) return 1;
        if (id.equals("iron_door") || id.equals("iron_trapdoor") || id.equals("bookshelf") || id.equals("lectern")) return 1;
        if (Ids.glass(id) || Ids.concrete(id) || Ids.wool(id) || Ids.building(id)) return 1;
        return 0;
    }

    // ---------- helpers ----------

    /** Caches id + weight per block type so each distinct block is looked up only once. */
    private static final class BlockCache {
        record Info(int weight, String id) {}

        private final Map<Block, Info> map = new HashMap<>();
        private final ToIntFunction<String> weightFn;

        BlockCache(ToIntFunction<String> weightFn) {
            this.weightFn = weightFn;
        }

        Info get(BlockState state) {
            Block block = state.getBlock();
            Info info = map.get(block);
            if (info == null) {
                String id = BuiltInRegistries.BLOCK.getKey(block).getPath();
                info = new Info(weightFn.applyAsInt(id), id);
                map.put(block, info);
            }
            return info;
        }
    }

    private static final class Bounds {
        int x1 = Integer.MAX_VALUE, y1 = Integer.MAX_VALUE, z1 = Integer.MAX_VALUE;
        int x2 = Integer.MIN_VALUE, y2 = Integer.MIN_VALUE, z2 = Integer.MIN_VALUE;
        boolean any;

        void add(int x, int y, int z) {
            any = true;
            if (x < x1) x1 = x;
            if (x > x2) x2 = x;
            if (y < y1) y1 = y;
            if (y > y2) y2 = y;
            if (z < z1) z1 = z;
            if (z > z2) z2 = z;
        }

        Finder.Hit hit(int cx, int cz, int score) {
            if (!any || score <= 0) return null;
            return new Finder.Hit(cx, cz, score, x1, y1, z1, x2, y2, z2, x1, y1, z1, x2, y2, z2, "");
        }

        /** The whole chunk column is the drawn area; these bounds are the suspicious core. */
        Finder.Hit column(int cx, int cz, int score, int minY, int maxY, String info) {
            if (!any || score <= 0) return null;
            return new Finder.Hit(cx, cz, score, cx << 4, minY, cz << 4, (cx << 4) + 15, maxY, (cz << 4) + 15,
                x1, y1, z1, x2, y2, z2, info);
        }
    }

    private static int scanBlocks(ClientLevel level, ChunkAccess chunk, int cx, int cz,
                                  BlockCache cache, Map<String, Integer> counts, Bounds bounds,
                                  int[] surf, boolean deepOnly) {
        LevelChunkSection[] sections = chunk.getSections();
        int bottomSection = level.dimensionType().minY() >> 4;
        int startX = cx << 4;
        int startZ = cz << 4;
        int total = 0;

        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section == null || section.hasOnlyAir()) continue;
            if (!section.maybeHas(s -> !s.isAir() && cache.get(s).weight() != 0)) continue;

            int baseY = (bottomSection + i) << 4;
            for (int x = 0; x < 16; x++) {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        BlockState state = section.getBlockState(x, y, z);
                        if (state.isAir()) continue;
                        BlockCache.Info info = cache.get(state);
                        int w = info.weight();
                        if (w == 0) continue;
                        int wy = baseY + y;
                        if (w > 0 && surf != null) {
                            int depth = surf[x * 16 + z] - wy;
                            if (depth < 6) {
                                if (deepOnly) continue;   // surface build: ignored in underground mode
                            } else {
                                w *= 2;                   // underground counts double
                            }
                        }
                        counts.merge(info.id(), 1, Integer::sum);
                        if (w > 0) {
                            total += w;
                            bounds.add(startX + x, wy, startZ + z);
                        }
                    }
                }
            }
        }
        return total;
    }

    private static boolean air(LevelChunkSection[] sections, int minY, int x, int y, int z) {
        if (x < 0 || x > 15 || z < 0 || z > 15) return false; // outside this chunk counts as solid
        int idx = (y - minY) >> 4;
        if (idx < 0 || idx >= sections.length) return false;
        LevelChunkSection s = sections[idx];
        if (s == null || s.hasOnlyAir()) return true;
        return s.getBlockState(x, y & 15, z).isAir();
    }

    /** True if a perfectly straight, perfectly walled 1x2 tunnel runs the full 16 blocks of the chunk. */
    private static boolean straight(LevelChunkSection[] sections, int minY, int y, int i, boolean alongZ) {
        int ax = alongZ ? 1 : 0;
        int az = alongZ ? 0 : 1;
        for (int k = 0; k < 16; k++) {
            int x = alongZ ? i : k;
            int z = alongZ ? k : i;
            if (!air(sections, minY, x, y, z) || !air(sections, minY, x, y + 1, z)) return false;
            if (air(sections, minY, x, y - 1, z) || air(sections, minY, x, y + 2, z)) return false;
            if (air(sections, minY, x - ax, y, z - az) || air(sections, minY, x + ax, y, z + az)) return false;
            if (air(sections, minY, x - ax, y + 1, z - az) || air(sections, minY, x + ax, y + 1, z + az)) return false;
        }
        return true;
    }

    private static int tunnels(ClientLevel level, ChunkAccess chunk, int cx, int cz, Bounds bounds) {
        LevelChunkSection[] sections = chunk.getSections();
        int minY = level.dimensionType().minY();
        int maxY = Math.min(minY + level.dimensionType().height() - 3, 80);
        int startX = cx << 4;
        int startZ = cz << 4;
        int found = 0;

        for (int y = minY + 1; y < maxY; y++) {
            for (int i = 1; i <= 14; i++) {
                if (straight(sections, minY, y, i, true)) {
                    found++;
                    bounds.add(startX + i, y, startZ);
                    bounds.add(startX + i, y + 1, startZ + 15);
                }
                if (found >= 6) return found;
                if (straight(sections, minY, y, i, false)) {
                    found++;
                    bounds.add(startX, y, startZ + i);
                    bounds.add(startX + 15, y + 1, startZ + i);
                }
                if (found >= 6) return found;
            }
        }
        return found;
    }

    // ---------- analyzers ----------

    /** Weighted count of matching blocks. */
    public static Analyzer blocks(ToIntFunction<String> weight, Finder.Bonus bonus) {
        BlockCache cache = new BlockCache(weight);
        return (level, chunk, cx, cz) -> {
            Map<String, Integer> counts = new HashMap<>();
            Bounds bounds = new Bounds();
            int total = scanBlocks(level, chunk, cx, cz, cache, counts, bounds, null, false);
            if (counts.isEmpty()) return null;
            int score = bonus == null ? total : bonus.apply(total, counts);
            return bounds.hit(cx, cz, score);
        };
    }

    private static int shafts(ClientLevel level, ChunkAccess chunk, int cx, int cz, Bounds bounds) {
        LevelChunkSection[] sections = chunk.getSections();
        int minY = level.dimensionType().minY();
        int maxY = Math.min(minY + level.dimensionType().height() - 2, 120);
        int startX = cx << 4, startZ = cz << 4;
        int found = 0;
        for (int x = 1; x <= 14; x++) {
            for (int z = 1; z <= 14; z++) {
                int run = 0;
                for (int y = minY + 1; y <= maxY; y++) {
                    boolean shaft = y < maxY && air(sections, minY, x, y, z)
                        && !air(sections, minY, x - 1, y, z) && !air(sections, minY, x + 1, y, z)
                        && !air(sections, minY, x, y, z - 1) && !air(sections, minY, x, y, z + 1);
                    if (shaft) {
                        run++;
                    } else {
                        if (run >= 10) {
                            found++;
                            bounds.add(startX + x, y - run, startZ + z);
                            bounds.add(startX + x, y - 1, startZ + z);
                        }
                        run = 0;
                    }
                    if (found >= 4) return found;
                }
            }
        }
        return found;
    }

    private static boolean stepOk(LevelChunkSection[] s, int minY, int x, int y, int z, int dx) {
        if (!air(s, minY, x, y, z) || !air(s, minY, x, y + 1, z)) return false;
        if (air(s, minY, x, y - 1, z) || air(s, minY, x, y + 2, z)) return false;
        if (dx != 0) return !air(s, minY, x, y, z - 1) && !air(s, minY, x, y, z + 1);
        return !air(s, minY, x - 1, y, z) && !air(s, minY, x + 1, y, z);
    }

    /** Player-dug staircases: six or more perfectly stepped 1x2 passages in a row. */
    private static int stairs(ClientLevel level, ChunkAccess chunk, int cx, int cz, Bounds bounds) {
        LevelChunkSection[] sections = chunk.getSections();
        int minY = level.dimensionType().minY();
        int maxY = Math.min(minY + level.dimensionType().height() - 3, 90);
        int startX = cx << 4, startZ = cz << 4;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        int found = 0;

        for (int y = minY + 8; y < maxY; y++) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    if (!air(sections, minY, x, y, z)) continue;
                    for (int[] d : dirs) {
                        int steps = 0;
                        while (steps < 7 && stepOk(sections, minY, x + d[0] * steps, y - steps, z + d[1] * steps, d[0])) steps++;
                        if (steps >= 6) {
                            found++;
                            for (int i = 0; i < steps; i++) bounds.add(startX + x + d[0] * i, y - i, startZ + z + d[1] * i);
                            if (found >= 2) return found;
                            break;
                        }
                    }
                }
            }
        }
        return found;
    }

    private static String add(String why, String what) {
        return why.isEmpty() ? what : why + ", " + what;
    }

    /**
     * Sus-chunk detector v2. Scans underground (where bases are): player-made blocks count double down
     * there, and surface builds can be ignored (setting). It also scores straight 1x2 tunnels, vertical
     * 1x1 shafts and stairways, and recognises villages, strongholds, mineshafts, dungeons and igloos
     * so they do not flag. The whole chunk column is highlighted; the suspicious part is the core.
     */
    public static Analyzer sus() {
        BlockCache cache = new BlockCache(Analyzers::susWeight);
        return (level, chunk, cx, cz) -> {
            SnipConfig cfg = SnipClient.config;
            int[] surf = null;
            if (level.dimension() == Level.OVERWORLD) {
                surf = new int[256];
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) surf[x * 16 + z] = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                }
            }
            Map<String, Integer> counts = new HashMap<>();
            Bounds bounds = new Bounds();
            int total = scanBlocks(level, chunk, cx, cz, cache, counts, bounds, surf, cfg != null && cfg.susDeepOnly);
            int tunnels = tunnels(level, chunk, cx, cz, bounds);
            int shafts = shafts(level, chunk, cx, cz, bounds);
            int stairs = stairs(level, chunk, cx, cz, bounds);
            if (total <= 0 && tunnels == 0 && shafts == 0 && stairs == 0) return null;

            int score = total;
            String why = "";
            boolean hasStorage = false, hasLiving = false, hasBed = false;
            int distinct = 0;
            for (String id : counts.keySet()) {
                if (susWeight(id) > 0) distinct++;
                if (Ids.storage(id)) hasStorage = true;
                if (Ids.bed(id)) hasBed = true;
                if (Ids.bed(id) || Ids.workstation(id) || Ids.smelter(id)) hasLiving = true;
            }
            if (hasStorage) why = add(why, "storage");
            if (hasLiving) why = add(why, "living area");
            if (hasStorage && hasLiving) score += 10;
            if (distinct >= 5) { score += 10; why = add(why, "variety"); }
            if (tunnels > 0) { score += Math.min(tunnels, 3) * 15; why = add(why, tunnels + (tunnels == 1 ? " tunnel" : " tunnels")); }
            if (shafts > 0) { score += Math.min(shafts, 3) * 12; why = add(why, shafts + (shafts == 1 ? " shaft" : " shafts")); }
            if (stairs > 0) { score += Math.min(stairs, 2) * 15; why = add(why, "stairway"); }

            // natural structures that look lived-in
            int rails = counts.getOrDefault("rail", 0) + counts.getOrDefault("powered_rail", 0)
                + counts.getOrDefault("detector_rail", 0) + counts.getOrDefault("activator_rail", 0);
            int chests = counts.getOrDefault("chest", 0);
            if (counts.containsKey("bell")) { score /= 3; why = add(why, "village?"); }
            else if (counts.getOrDefault("hay_block", 0) >= 6) { score /= 2; why = add(why, "village farm?"); }
            if (counts.containsKey("end_portal_frame")) { score /= 6; why = add(why, "stronghold?"); }
            if (counts.containsKey("cobweb")) { score -= rails * 2; why = add(why, "mineshaft?"); }
            if (counts.containsKey("spawner")) { score -= chests * 3; why = add(why, "dungeon?"); }
            if (counts.getOrDefault("snow_block", 0) >= 10 && hasBed) { score /= 4; why = add(why, "igloo?"); }

            int minY = level.dimensionType().minY();
            int maxY = minY + level.dimensionType().height() - 1;
            return bounds.column(cx, cz, score, minY, maxY, why);
        };
    }

    /** Cave analyzer: score is roughly the underground air volume (one point per 64 blocks). Overworld only. */
    public static Analyzer caves() {
        return (level, chunk, cx, cz) -> {
            if (level.dimension() != Level.OVERWORLD) return null;

            LevelChunkSection[] sections = chunk.getSections();
            int minY = level.dimensionType().minY();
            int startX = cx << 4;
            int startZ = cz << 4;

            int[] limit = new int[256];
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    limit[x * 16 + z] = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 6;
                }
            }

            Bounds bounds = new Bounds();
            int air = 0;
            for (int i = 0; i < sections.length; i++) {
                LevelChunkSection section = sections[i];
                if (section == null) continue;
                int baseY = minY + (i << 4);

                if (section.hasOnlyAir()) {
                    for (int x = 0; x < 16; x++) {
                        for (int z = 0; z < 16; z++) {
                            int n = Math.min(16, limit[x * 16 + z] - baseY);
                            if (n > 0) {
                                air += n;
                                bounds.add(startX + x, baseY, startZ + z);
                                bounds.add(startX + x, baseY + n - 1, startZ + z);
                            }
                        }
                    }
                    continue;
                }

                for (int x = 0; x < 16; x++) {
                    for (int y = 0; y < 16; y++) {
                        for (int z = 0; z < 16; z++) {
                            int wy = baseY + y;
                            if (wy >= limit[x * 16 + z]) continue;
                            if (section.getBlockState(x, y, z).isAir()) {
                                air++;
                                bounds.add(startX + x, wy, startZ + z);
                            }
                        }
                    }
                }
            }
            return bounds.hit(cx, cz, air / 64);
        };
    }
}
