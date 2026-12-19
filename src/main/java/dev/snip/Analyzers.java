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
        if (id.equals("bell")) return 1; // only used to recognise villages
        if (Ids.storage(id)) return 3;
        if (Ids.bed(id)) return 3;
        if (Ids.portal(id)) return 5;
        if (Ids.workstation(id)) return 2;
        if (Ids.smelter(id)) return 2;
        if (Ids.sign(id)) return 1;
        if (Ids.redstone(id)) return 1;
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
            return new Finder.Hit(cx, cz, score, x1, y1, z1, x2, y2, z2);
        }
    }

    private static int scanBlocks(ClientLevel level, ChunkAccess chunk, int cx, int cz,
                                  BlockCache cache, Map<String, Integer> counts, Bounds bounds) {
        LevelChunkSection[] sections = chunk.getSections();
        int bottomSection = level.dimensionType().minY() >> 4;
        int startX = cx << 4;
        int startZ = cz << 4;
        int total = 0;

        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section == null || section.hasOnlyAir()) continue;
            if (!section.maybeHas(s -> !s.isAir() && cache.get(s).weight() > 0)) continue;

            int baseY = (bottomSection + i) << 4;
            for (int x = 0; x < 16; x++) {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        BlockState state = section.getBlockState(x, y, z);
                        if (state.isAir()) continue;
                        BlockCache.Info info = cache.get(state);
                        if (info.weight() <= 0) continue;
                        total += info.weight();
                        counts.merge(info.id(), 1, Integer::sum);
                        bounds.add(startX + x, baseY + y, startZ + z);
                    }
                }
            }
        }
        return total;
    }

    private static boolean air(LevelChunkSection[] sections, int minY, int x, int y, int z) {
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
            int total = scanBlocks(level, chunk, cx, cz, cache, counts, bounds);
            if (counts.isEmpty()) return null;
            int score = bonus == null ? total : bonus.apply(total, counts);
            return bounds.hit(cx, cz, score);
        };
    }

    /**
     * Better sus-chunk detector: player-made block mix, variety bonuses, a bonus for perfectly
     * straight 1x2 tunnels (strip mines / highways), and a penalty for village-looking chunks.
     */
    public static Analyzer sus() {
        BlockCache cache = new BlockCache(Analyzers::susWeight);
        return (level, chunk, cx, cz) -> {
            Map<String, Integer> counts = new HashMap<>();
            Bounds bounds = new Bounds();
            int total = scanBlocks(level, chunk, cx, cz, cache, counts, bounds);
            int tunnels = tunnels(level, chunk, cx, cz, bounds);
            if (counts.isEmpty() && tunnels == 0) return null;

            int score = total + Math.min(tunnels, 3) * 15;
            boolean hasStorage = false, hasLiving = false;
            for (String id : counts.keySet()) {
                if (Ids.storage(id)) hasStorage = true;
                if (Ids.bed(id) || Ids.workstation(id) || Ids.smelter(id)) hasLiving = true;
            }
            if (hasStorage && hasLiving) score += 10;
            if (counts.size() >= 5) score += 10;
            if (counts.containsKey("bell")) score /= 3; // villages
            return bounds.hit(cx, cz, score);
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
