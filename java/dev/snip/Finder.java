package dev.snip;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One detector. Scans loaded chunks nearest-first within a time budget, remembers every scored chunk,
 * and exposes the ones at or above the current threshold (so changing the threshold needs no rescan).
 */
public class Finder {
    /**
     * area = the box that is drawn; core = the suspicious part (tracers aim at it).
     * For most finders they are identical. The sus detector draws the whole chunk column as the area.
     */
    public record Hit(int chunkX, int chunkZ, int score,
                      int x1, int y1, int z1, int x2, int y2, int z2,
                      int cx1, int cy1, int cz1, int cx2, int cy2, int cz2, String info) {
        public double cx() { return (cx1 + cx2 + 1) / 2.0; }
        public double cy() { return (cy1 + cy2 + 1) / 2.0; }
        public double cz() { return (cz1 + cz2 + 1) / 2.0; }
        public boolean column() { return x1 != cx1 || y1 != cy1 || z1 != cz1 || x2 != cx2 || y2 != cy2 || z2 != cz2; }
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
    public boolean tracer = true;
    public int threshold;
    public int range = 32; // max distance in chunks (also capped by render distance)

    private final Analyzer analyzer;
    private final Map<Long, Hit> all = new HashMap<>();
    private final Set<Long> scanned = new HashSet<>();
    private List<Hit> shown = List.of();

    private Object lastLevel;
    private int lastPcx = Integer.MIN_VALUE, lastPcz, lastRad;
    private int cursor, idle;

    private static final Map<Integer, int[][]> OFFSETS = new HashMap<>();

    public Finder(String id, String title, String description, int defaultThreshold,
                  int r, int g, int b, Analyzer analyzer) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.defaultThreshold = defaultThreshold;
        this.threshold = defaultThreshold;
        this.r = r;
        this.g = g;
        this.b = b;
        this.analyzer = analyzer;
    }

    public List<Hit> shown() { return shown; }
    public int found() { return shown.size(); }

    /** RRGGBB colour for a hit. The sus detector colours by how far above the threshold it is. */
    public int colorFor(Hit h) {
        if (id.equals("sus-chunk-detector")) {
            float ratio = h.score() / (float) Math.max(1, threshold);
            if (ratio < 1.6f) return 0xFFDC3C;
            if (ratio < 2.6f) return 0xFF8C1E;
            return 0xFF3232;
        }
        return (r << 16) | (g << 8) | b;
    }

    /** Forget everything and scan again (bind this to a key). */
    public void rescan() {
        clear();
    }

    public void refresh() {
        shown = all.values().stream().filter(h -> h.score() >= threshold).toList();
    }

    public void clear() {
        all.clear();
        scanned.clear();
        shown = List.of();
        cursor = 0;
        lastPcx = Integer.MIN_VALUE;
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    /** All chunk offsets within a radius, sorted nearest-first. */
    static int[][] offsets(int rad) {
        return OFFSETS.computeIfAbsent(rad, rr -> {
            int[][] list = new int[(2 * rr + 1) * (2 * rr + 1)][];
            int n = 0;
            for (int dx = -rr; dx <= rr; dx++) {
                for (int dz = -rr; dz <= rr; dz++) {
                    if (dx * dx + dz * dz <= rr * rr + rr) list[n++] = new int[]{dx, dz};
                }
            }
            int[][] out = Arrays.copyOf(list, n);
            Arrays.sort(out, Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1]));
            return out;
        });
    }

    public void tick(Minecraft mc, SnipConfig cfg, long budgetNanos) {
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null) return;

        if (lastLevel != level) {
            clear();
            lastLevel = level;
        }

        int pcx = player.blockPosition().getX() >> 4;
        int pcz = player.blockPosition().getZ() >> 4;
        int rad = Math.max(2, Math.min(range, mc.options.renderDistance().get()));
        if (pcx != lastPcx || pcz != lastPcz || rad != lastRad) {
            cursor = 0;
            lastPcx = pcx;
            lastPcz = pcz;
            lastRad = rad;
        }

        int[][] offs = offsets(rad);
        if (cursor >= offs.length) {
            // Everything nearby is done; retry skipped (not yet loaded) chunks once a second.
            if (++idle >= 20) {
                cursor = 0;
                idle = 0;
            }
            return;
        }

        long start = System.nanoTime();
        boolean changed = false;
        while (cursor < offs.length) {
            if (System.nanoTime() - start > budgetNanos) break;
            int[] o = offs[cursor++];
            int cx = pcx + o[0];
            int cz = pcz + o[1];
            long k = key(cx, cz);
            if (scanned.contains(k)) continue;

            ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.FULL, false);
            if (chunk == null) continue;
            scanned.add(k);

            Hit hit = analyzer.analyze(level, chunk, cx, cz);
            if (hit == null) continue;
            all.put(k, hit);
            changed = true;

            if (hit.score() >= threshold && cfg.chatAlerts) {
                player.displayClientMessage(Component.literal(String.format(
                    "[SniP] %s: score %d at %d, %d, %d (chunk %d, %d)%s",
                    title, hit.score(), (int) hit.cx(), (int) hit.cy(), (int) hit.cz(), cx, cz,
                    hit.info() == null || hit.info().isEmpty() ? "" : "  [" + hit.info() + "]")), false);
            }
        }
        if (changed) refresh();
    }
}
