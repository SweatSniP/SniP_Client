package dev.snip;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Finds every block the player selected (any block in the game) in loaded chunks, nearest first. */
public final class BlockSearch {
    private BlockSearch() {}

    public record Pos(int x, int y, int z, int rgb) {}

    private static final int MAX_PER_CHUNK = 3000;

    private static final Map<Long, List<Pos>> BY_CHUNK = new HashMap<>();
    private static final Set<Long> SCANNED = new HashSet<>();
    private static Map<Block, Integer> selected = Map.of();
    private static List<Pos> visible = List.of();

    private static Object lastLevel;
    private static int lastPcx = Integer.MIN_VALUE, lastPcz, lastRad, cursor, idle, counter;

    public static List<Pos> visible() { return visible; }
    public static int selectedCount() { return selected.size(); }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    public static void clear() {
        BY_CHUNK.clear();
        SCANNED.clear();
        visible = List.of();
        cursor = 0;
        lastPcx = Integer.MIN_VALUE;
    }

    /** Rebuild the selected-block set from the config. */
    public static void reload(SnipConfig cfg) {
        Set<String> ids = new HashSet<>(cfg.blocks);
        Map<Block, Integer> map = new HashMap<>();
        for (Block b : BuiltInRegistries.BLOCK) {
            String k = BuiltInRegistries.BLOCK.getKey(b).toString();
            if (ids.contains(k)) map.put(b, colorFor(k));
        }
        selected = map;
        clear();
    }

    private static int colorFor(String key) {
        float h = ((key.hashCode() & 0x7FFFFFFF) % 360) / 360f;
        float s = 0.75f, v = 1f;
        int i = (int) (h * 6);
        float f = h * 6 - i;
        float p = v * (1 - s), q = v * (1 - f * s), t = v * (1 - (1 - f) * s);
        float r, g, b;
        switch (i % 6) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return ((int) (r * 255) << 16) | ((int) (g * 255) << 8) | (int) (b * 255);
    }

    public static void tick(Minecraft mc, SnipConfig cfg, long budgetNanos) {
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null || !cfg.blockFinderEnabled || selected.isEmpty()) {
            if (!visible.isEmpty()) visible = List.of();
            return;
        }
        if (lastLevel != level) {
            clear();
            lastLevel = level;
        }

        int pcx = player.blockPosition().getX() >> 4;
        int pcz = player.blockPosition().getZ() >> 4;
        int rad = Math.max(2, Math.min(cfg.blockRange, mc.options.renderDistance().get()));
        if (pcx != lastPcx || pcz != lastPcz || rad != lastRad) {
            cursor = 0;
            lastPcx = pcx;
            lastPcz = pcz;
            lastRad = rad;
        }

        int[][] offs = Finder.offsets(rad);
        boolean changed = false;
        if (cursor >= offs.length) {
            if (++idle >= 20) {
                cursor = 0;
                idle = 0;
            }
        } else {
            long start = System.nanoTime();
            while (cursor < offs.length) {
                if (System.nanoTime() - start > budgetNanos) break;
                int[] o = offs[cursor++];
                int cx = pcx + o[0], cz = pcz + o[1];
                long k = key(cx, cz);
                if (SCANNED.contains(k)) continue;
                ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                SCANNED.add(k);
                scan(level, chunk, k, cx, cz);
                changed = true;
            }
        }

        if (changed || ++counter % 10 == 0) rebuild(player, cfg, pcx, pcz);
    }

    private static void scan(ClientLevel level, ChunkAccess chunk, long k, int cx, int cz) {
        LevelChunkSection[] sections = chunk.getSections();
        int bottom = level.dimensionType().minY() >> 4;
        List<Pos> out = null;

        outer:
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section == null || section.hasOnlyAir()) continue;
            if (!section.maybeHas(s -> selected.containsKey(s.getBlock()))) continue;
            int baseY = (bottom + i) << 4;
            for (int x = 0; x < 16; x++) {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        BlockState st = section.getBlockState(x, y, z);
                        Integer col = selected.get(st.getBlock());
                        if (col == null) continue;
                        if (out == null) out = new ArrayList<>();
                        out.add(new Pos((cx << 4) + x, baseY + y, (cz << 4) + z, col));
                        if (out.size() >= MAX_PER_CHUNK) break outer;
                    }
                }
            }
        }
        if (out != null) BY_CHUNK.put(k, out);
    }

    private record Cand(Pos p, double d) {}

    private static void rebuild(LocalPlayer p, SnipConfig cfg, int pcx, int pcz) {
        double px = p.getX(), py = p.getY(), pz = p.getZ();
        int rb = cfg.blockRange;
        List<Cand> cand = new ArrayList<>();
        for (Map.Entry<Long, List<Pos>> e : BY_CHUNK.entrySet()) {
            long k = e.getKey();
            int cx = (int) (k >> 32);
            int cz = (int) k;
            if (Math.abs(cx - pcx) > rb || Math.abs(cz - pcz) > rb) continue;
            for (Pos q : e.getValue()) {
                double dx = q.x() + 0.5 - px, dy = q.y() + 0.5 - py, dz = q.z() + 0.5 - pz;
                cand.add(new Cand(q, dx * dx + dy * dy + dz * dz));
            }
        }
        cand.sort(Comparator.comparingDouble(Cand::d));
        int n = Math.min(cand.size(), cfg.maxDraw);
        List<Pos> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) out.add(cand.get(i).p());
        visible = out;
    }
}
