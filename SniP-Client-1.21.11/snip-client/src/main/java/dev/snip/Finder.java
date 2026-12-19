package dev.snip;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToIntFunction;

/** One detector: scores loaded chunks by the blocks inside them and remembers chunks over the threshold. */
public class Finder {
    public record Hit(int chunkX, int chunkZ, int score, int x1, int y1, int z1, int x2, int y2, int z2) {
        public double cx() { return (x1 + x2 + 1) / 2.0; }
        public double cy() { return (y1 + y2 + 1) / 2.0; }
        public double cz() { return (z1 + z2 + 1) / 2.0; }
    }

    public interface Bonus {
        int apply(int total, Map<String, Integer> counts);
    }

    public final String id;
    public final String title;
    public final String description;
    public final int r, g, b;
    public final int defaultThreshold;

    public boolean enabled = false;
    public int threshold;

    private final ToIntFunction<String> weight;
    private final Bonus bonus;

    public final Map<Long, Hit> hits = new ConcurrentHashMap<>();
    private final Set<Long> scanned = new HashSet<>();
    private Object lastLevel;

    public Finder(String id, String title, String description, int defaultThreshold,
                  int r, int g, int b, ToIntFunction<String> weight, Bonus bonus) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.defaultThreshold = defaultThreshold;
        this.threshold = defaultThreshold;
        this.r = r;
        this.g = g;
        this.b = b;
        this.weight = weight;
        this.bonus = bonus;
    }

    public void clear() {
        hits.clear();
        scanned.clear();
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    private static String idOf(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
    }

    public void tick(Minecraft mc, SnipConfig cfg) {
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null) return;

        if (lastLevel != level) {
            clear();
            lastLevel = level;
        }
        if (player.tickCount % 2 != 0) return;

        int pcx = player.blockPosition().getX() >> 4;
        int pcz = player.blockPosition().getZ() >> 4;
        int rad = Math.min(cfg.range, mc.options.renderDistance().get());
        int budget = 4;

        outer:
        for (int dx = -rad; dx <= rad; dx++) {
            for (int dz = -rad; dz <= rad; dz++) {
                if (budget <= 0) break outer;
                int cx = pcx + dx;
                int cz = pcz + dz;
                long k = key(cx, cz);
                if (scanned.contains(k)) continue;
                ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                scanned.add(k);
                budget--;
                scan(mc, level, chunk, cx, cz, cfg);
            }
        }
    }

    private void scan(Minecraft mc, ClientLevel level, ChunkAccess chunk, int cx, int cz, SnipConfig cfg) {
        LevelChunkSection[] sections = chunk.getSections();
        int bottomSection = level.dimensionType().minY() >> 4;
        int startX = cx << 4;
        int startZ = cz << 4;

        int total = 0;
        Map<String, Integer> counts = new HashMap<>();
        int x1 = Integer.MAX_VALUE, y1 = Integer.MAX_VALUE, z1 = Integer.MAX_VALUE;
        int x2 = Integer.MIN_VALUE, y2 = Integer.MIN_VALUE, z2 = Integer.MIN_VALUE;

        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section == null || section.hasOnlyAir()) continue;
            if (!section.maybeHas(s -> !s.isAir() && weight.applyAsInt(idOf(s)) > 0)) continue;

            int baseY = (bottomSection + i) << 4;
            for (int x = 0; x < 16; x++) {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        BlockState state = section.getBlockState(x, y, z);
                        if (state.isAir()) continue;
                        String bid = idOf(state);
                        int w = weight.applyAsInt(bid);
                        if (w <= 0) continue;

                        total += w;
                        counts.merge(bid, 1, Integer::sum);
                        int wx = startX + x, wy = baseY + y, wz = startZ + z;
                        if (wx < x1) x1 = wx;
                        if (wx > x2) x2 = wx;
                        if (wy < y1) y1 = wy;
                        if (wy > y2) y2 = wy;
                        if (wz < z1) z1 = wz;
                        if (wz > z2) z2 = wz;
                    }
                }
            }
        }

        if (counts.isEmpty()) return;
        int score = bonus == null ? total : bonus.apply(total, counts);
        if (score < threshold) return;

        Hit hit = new Hit(cx, cz, score, x1, y1, z1, x2, y2, z2);
        hits.put(key(cx, cz), hit);
        if (cfg.chatAlerts && mc.player != null) {
            mc.player.displayClientMessage(Component.literal(String.format(
                "[SniP] %s: score %d at %d, %d, %d (chunk %d, %d)",
                title, score, (int) hit.cx(), (int) hit.cy(), (int) hit.cz(), cx, cz)), false);
        }
    }
}
