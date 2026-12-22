package dev.snip;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Detailed minimap. Every block is coloured from its real texture (a 4x4 grid of the texture when zoomed in,
 * its average colour otherwise), tinted by biome, shaded by height, with water depth. A cave view shows what is
 * around you underground instead of the surface above. Chunks are cached as 16x16 tiles and rebuilt with a
 * small time budget, so it stays smooth.
 */
public final class Minimap {
    private Minimap() {}

    public static final int LEVELS = 7;
    /** GUI pixels per cell and blocks per cell for each zoom level (1 = closest). */
    private static final int[] CELL = {8, 4, 3, 2, 1, 1, 1};
    private static final int[] BPC = {1, 1, 1, 1, 1, 2, 4};
    public static final String[] LEVEL_NAMES = {"8 px per block", "4 px per block", "3 px per block", "2 px per block",
        "1 px per block", "1 px per 2 blocks", "1 px per 4 blocks"};
    public static final String[] MODES = {"Auto", "Surface", "Cave"};

    private static final int F_WATER = 1, F_VOID = 2;
    private static final int MAX_CELLS = 148;

    private static final class Tile {
        int cx, cz, slice, age;
        boolean cave;
        final int[] base = new int[256];
        final short[] pal = new short[256];
        final int[] tint = new int[256];
        final short[] y = new short[256];
        final byte[] flag = new byte[256];
    }

    private static final Map<Long, Tile> tiles = new HashMap<>();
    private static Object tilesLevel;
    private static boolean caveNow;
    private static int caveStable;
    private static boolean caveShown;

    // ---------- texture colours ----------

    private static final List<int[]> grids = new ArrayList<>();
    private static final Map<Block, Integer> palIndex = new HashMap<>();
    private static final Map<Block, Integer> avgByBlock = new HashMap<>();
    private static final String[] SUFFIXES = {"_slab", "_stairs", "_fence_gate", "_fence", "_wall", "_pressure_plate", "_button", "_carpet"};

    public static void clearCaches() {
        tiles.clear();
        grids.clear();
        palIndex.clear();
        avgByBlock.clear();
    }

    private static int palette(Minecraft mc, Block b) {
        Integer got = palIndex.get(b);
        if (got != null) return got;
        int idx = -1;
        try {
            Identifier key = BuiltInRegistries.BLOCK.getKey(b);
            String ns = key.getNamespace(), name = key.getPath();
            List<String> cands = new ArrayList<>();
            if (name.equals("water")) cands.add("water_still");
            else if (name.equals("lava")) cands.add("lava_still");
            cands.add(name + "_top");
            cands.add(name);
            cands.add(name + "_side");
            cands.add(name + "_front");
            for (String suf : SUFFIXES) {
                if (name.endsWith(suf)) {
                    String base = name.substring(0, name.length() - suf.length());
                    cands.add(base);
                    cands.add(base + "_planks");
                    cands.add(base + "s");
                    cands.add(base + "_top");
                }
            }
            for (String cand : cands) {
                int[] grid = readGrid(mc, Identifier.fromNamespaceAndPath(ns, "textures/block/" + cand + ".png"));
                if (grid != null) {
                    grids.add(grid);
                    idx = grids.size() - 1;
                    break;
                }
            }
        } catch (Throwable ignored) { }
        palIndex.put(b, idx);
        return idx;
    }

    /** 4x4 average colours (rgb) of a texture, or null if it can't be read. */
    private static int[] readGrid(Minecraft mc, Identifier id) {
        try {
            Optional<Resource> res = mc.getResourceManager().getResource(id);
            if (res.isEmpty()) return null;
            BufferedImage img;
            try (InputStream in = res.get().open()) {
                img = ImageIO.read(in);
            }
            if (img == null) return null;
            int w = img.getWidth(), h = Math.min(img.getHeight(), w);   // animated strips: first frame
            if (w < 4 || h < 4) return null;
            int[] out = new int[16];
            long tr = 0, tg = 0, tb = 0, tn = 0;
            long[] sr = new long[16], sg = new long[16], sb = new long[16], sn = new long[16];
            for (int yy = 0; yy < h; yy++) {
                for (int xx = 0; xx < w; xx++) {
                    int p = img.getRGB(xx, yy);
                    if ((p >>> 24) < 40) continue;
                    int cell = (yy * 4 / h) * 4 + (xx * 4 / w);
                    int r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
                    sr[cell] += r; sg[cell] += g; sb[cell] += b; sn[cell]++;
                    tr += r; tg += g; tb += b; tn++;
                }
            }
            if (tn == 0) return null;
            int avg = (int) (tr / tn) << 16 | (int) (tg / tn) << 8 | (int) (tb / tn);
            for (int i = 0; i < 16; i++) {
                out[i] = sn[i] == 0 ? avg : ((int) (sr[i] / sn[i]) << 16 | (int) (sg[i] / sn[i]) << 8 | (int) (sb[i] / sn[i]));
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private static int avgOf(int[] grid) {
        long r = 0, g = 0, b = 0;
        for (int c : grid) {
            r += (c >> 16) & 255;
            g += (c >> 8) & 255;
            b += c & 255;
        }
        return (int) (r / 16) << 16 | (int) (g / 16) << 8 | (int) (b / 16);
    }

    private static int mul(int c, int tint) {
        int r = ((c >> 16) & 255) * ((tint >> 16) & 255) / 255;
        int g = ((c >> 8) & 255) * ((tint >> 8) & 255) / 255;
        int b = (c & 255) * (tint & 255) / 255;
        return r << 16 | g << 8 | b;
    }

    private static int lerp(int a, int b, double t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | g << 8 | bl;
    }

    private static int shadeColor(int c, int s256) {
        int r = Math.min(255, ((c >> 16) & 255) * s256 >> 8);
        int g = Math.min(255, ((c >> 8) & 255) * s256 >> 8);
        int b = Math.min(255, (c & 255) * s256 >> 8);
        return r << 16 | g << 8 | b;
    }

    // ---------- layout ----------

    private static int level(SnipConfig cfg) {
        return Math.max(1, Math.min(LEVELS, cfg.mmLevel)) - 1;
    }

    public static int cellPx(SnipConfig cfg) {
        return Math.max(CELL[level(cfg)], (int) Math.ceil(cfg.mmSize / (double) MAX_CELLS));
    }

    public static int blocksPerCell(SnipConfig cfg) {
        return BPC[level(cfg)];
    }

    // ---------- tile building ----------

    private static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    private static boolean decideCave(Minecraft mc, SnipConfig cfg, ClientLevel level) {
        if (level.dimensionType().hasCeiling()) return true;
        if (cfg.mmMode == 2) return true;
        if (cfg.mmMode == 1) return false;
        BlockPos pp = mc.player.blockPosition();
        boolean under = !level.canSeeSky(pp) && level.getHeight(Heightmap.Types.WORLD_SURFACE, pp.getX(), pp.getZ()) > pp.getY() + 4;
        if (under != caveNow) {
            if (++caveStable >= 8) {
                caveNow = under;
                caveStable = 0;
            }
        } else {
            caveStable = 0;
        }
        return caveNow;
    }

    public static void tick(Minecraft mc, SnipConfig cfg) {
        if (!cfg.mmOn || mc.player == null || mc.level == null) return;
        ClientLevel level = mc.level;
        if (level != tilesLevel) {
            tiles.clear();
            tilesLevel = level;
            caveNow = false;
        }
        boolean cave = decideCave(mc, cfg, level);
        caveShown = cave;
        int py = (int) Math.floor(mc.player.getY());
        int slice = Math.min(level.getMaxY(), py + 2);

        int cell = cellPx(cfg), bpc = blocksPerCell(cfg);
        int n = Math.max(8, cfg.mmSize / cell);
        int half = n * bpc / 2 + bpc + 2;
        int range = (int) Math.ceil(half / 16.0) + 1;
        int pcx = (int) Math.floor(mc.player.getX()) >> 4, pcz = (int) Math.floor(mc.player.getZ()) >> 4;

        for (Tile t : tiles.values()) t.age++;
        tiles.values().removeIf(t -> Math.abs(t.cx - pcx) > range + 2 || Math.abs(t.cz - pcz) > range + 2);

        List<long[]> todo = new ArrayList<>();
        for (int dz = -range; dz <= range; dz++) {
            for (int dx = -range; dx <= range; dx++) {
                Tile t = tiles.get(key(pcx + dx, pcz + dz));
                boolean stale = t == null || t.cave != cave || t.age > 100
                    || (cave && t.slice != slice && t.age > 8);
                if (stale) todo.add(new long[]{dx * dx + dz * dz, pcx + dx, pcz + dz});
            }
        }
        if (todo.isEmpty()) return;
        todo.sort((a, b) -> Long.compare(a[0], b[0]));

        long end = System.nanoTime() + 2_500_000L;
        int built = 0;
        for (long[] c : todo) {
            if (built > 0 && System.nanoTime() > end) break;
            Tile t = tiles.get(key((int) c[1], (int) c[2]));
            if (t == null) {
                t = new Tile();
                t.cx = (int) c[1];
                t.cz = (int) c[2];
            }
            if (build(mc, level, t, cave, slice)) tiles.put(key(t.cx, t.cz), t);
            else if (tiles.get(key(t.cx, t.cz)) != null) tiles.get(key(t.cx, t.cz)).age = 0;   // chunk went away, keep old picture
            built++;
        }
    }

    private static boolean build(Minecraft mc, ClientLevel level, Tile t, boolean cave, int slice) {
        ChunkAccess chunk = level.getChunk(t.cx, t.cz, ChunkStatus.FULL, false);
        if (chunk == null) return false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minY = level.dimensionType().minY();
        int maxY = level.getMaxY();
        var colors = mc.getBlockColors();

        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int idx = lz * 16 + lx;
                int wx = t.cx * 16 + lx, wz = t.cz * 16 + lz;
                int top = cave ? Math.min(slice, maxY) : Math.min(maxY, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz) - 1 + 1);
                int limit = Math.max(minY, cave ? top - 56 : top - 80);
                int waterDepth = 0;
                int waterTint = 0xFFFFFF;
                Block foundBlock = null;
                BlockState foundState = null;
                int foundY = minY;
                for (int yy = top; yy >= limit; yy--) {
                    pos.set(wx, yy, wz);
                    BlockState st = chunk.getBlockState(pos);
                    if (st.isAir()) continue;
                    if (st.is(Blocks.WATER)) {
                        if (waterDepth == 0) {
                            int tc = colors.getColor(st, level, pos, 0);
                            waterTint = tc == -1 ? 0x3F76E4 : (tc & 0xFFFFFF);
                            foundY = yy;
                        }
                        waterDepth++;
                        continue;
                    }
                    if (st.getMapColor(level, pos) == MapColor.NONE) continue;
                    foundBlock = st.getBlock();
                    foundState = st;
                    if (waterDepth == 0) foundY = yy;
                    break;
                }

                int base, tintMul = 0xFFFFFF, palI = -1, fl = 0;
                if (foundBlock == null && waterDepth == 0) {
                    base = 0x0B0B12;
                    fl = F_VOID;
                } else {
                    int floorColor = 0x202028;
                    if (foundBlock != null) {
                        pos.set(wx, foundY, wz);
                        if (waterDepth > 0) {
                            // look at the real floor colour below the water
                            int p = palette(mc, foundBlock);
                            floorColor = p >= 0 ? avgCached(foundBlock, p) : foundState.getMapColor(level, pos).col;
                        } else {
                            palI = palette(mc, foundBlock);
                            int tc = colors.getColor(foundState, level, pos, 0);
                            tintMul = tc == -1 ? 0xFFFFFF : (tc & 0xFFFFFF);
                            int avg = palI >= 0 ? avgCached(foundBlock, palI) : foundState.getMapColor(level, pos).col;
                            floorColor = palI >= 0 ? mul(avg, tintMul) : avg;
                        }
                    }
                    if (waterDepth > 0) {
                        int wp = palette(mc, Blocks.WATER);
                        int wAvg = wp >= 0 ? avgCached(Blocks.WATER, wp) : 0x4060C0;
                        int waterRgb = mul(wAvg, waterTint);
                        base = lerp(floorColor, waterRgb, Math.min(0.92, 0.5 + waterDepth * 0.06));
                        fl = F_WATER;
                        palI = -1;
                    } else {
                        base = floorColor;
                    }
                }
                t.base[idx] = base;
                t.pal[idx] = (short) palI;
                t.tint[idx] = tintMul;
                t.y[idx] = (short) foundY;
                t.flag[idx] = (byte) fl;
            }
        }
        t.cave = cave;
        t.slice = slice;
        t.age = 0;
        return true;
    }

    private static int avgCached(Block b, int pal) {
        Integer v = avgByBlock.get(b);
        if (v == null) {
            v = avgOf(grids.get(pal));
            avgByBlock.put(b, v);
        }
        return v;
    }

    // ---------- drawing ----------

    private static Tile tileAt(int wx, int wz) {
        return tiles.get(key(wx >> 4, wz >> 4));
    }

    private static int heightAt(int wx, int wz, int fallback) {
        Tile t = tileAt(wx, wz);
        return t == null ? fallback : t.y[(wz & 15) * 16 + (wx & 15)];
    }

    public static void draw(GuiGraphics g, Minecraft mc, SnipConfig cfg, boolean preview) {
        int x = Hud.mapX(g, cfg), y = cfg.mmY;
        int size = cfg.mmSize;
        int alpha = Math.max(20, cfg.mmAlpha * 255 / 100);
        boolean circle = cfg.mmShape == 1;
        int radius = circle ? size / 2 : Math.max(0, Math.min(cfg.mmRound, size / 2));
        int accent = cfg.accentRgb();

        Shapes.rect(g, x, y, size, size, radius, 0, Shapes.ALL, (alpha / 2 << 24) | 0x000000);

        int cell = cellPx(cfg), bpc = blocksPerCell(cfg);
        int n = Math.max(1, size / cell);
        boolean useSub = cell >= 4 && n * n * 16 <= 20000;
        int sub = useSub ? 4 : 1;
        int sp = cell / sub;
        int ox = (size - n * cell) / 2, oy = ox;
        boolean haveData = mc.player != null && mc.level != null && tilesLevel == mc.level && !tiles.isEmpty();
        boolean cave = caveShown;
        int py = mc.player == null ? 0 : (int) Math.floor(mc.player.getY());
        int slice = py + 2;

        if (haveData) {
            int px = (int) Math.floor(mc.player.getX()), pz = (int) Math.floor(mc.player.getZ());
            int bx = px - (n / 2) * bpc, bz = pz - (n / 2) * bpc;
            int rows = n * sub, cols = n * sub;
            int[] line = new int[cols];
            for (int sj = 0; sj < rows; sj++) {
                int j = sj / sub, sy = sj % sub;
                for (int i = 0; i < n; i++) {
                    int wx = bx + i * bpc, wz = bz + j * bpc;
                    Tile t = tileAt(wx, wz);
                    if (t == null) {
                        for (int sx = 0; sx < sub; sx++) line[i * sub + sx] = -1;
                        continue;
                    }
                    int idx = (wz & 15) * 16 + (wx & 15);
                    int h = t.y[idx];
                    int hN = heightAt(wx, wz - bpc, h), hW = heightAt(wx - bpc, wz, h);
                    boolean water = (t.flag[idx] & F_WATER) != 0;
                    double s;
                    double relief = water ? 0 : ((h - hN) * 0.06 + (h - hW) * 0.03);
                    if (t.cave) {
                        s = Math.max(0.38, 1.0 - Math.max(0, slice - h) * 0.028) * (1 + relief * 0.6);
                    } else {
                        s = 1.0 + relief;
                    }
                    int s256 = (int) (Math.max(0.55, Math.min(1.35, s)) * 256);
                    int pal = t.pal[idx];
                    if (useSub && pal >= 0 && pal < grids.size() && (t.flag[idx] & F_WATER) == 0) {
                        int[] grid = grids.get(pal);
                        for (int sx = 0; sx < 4; sx++) {
                            line[i * sub + sx] = shadeColor(mul(grid[sy * 4 + sx], t.tint[idx]), s256);
                        }
                    } else {
                        int c = shadeColor(t.base[idx], s256);
                        for (int sx = 0; sx < sub; sx++) line[i * sub + sx] = c;
                    }
                }
                int py0 = oy + sj * sp, py1 = py0 + sp;
                int lo = Math.max(inset(py0, size, radius), inset(py1 - 1, size, radius));
                int hi = size - lo;
                int a = 0;
                while (a < cols) {
                    int c = line[a];
                    int b = a + 1;
                    while (b < cols && line[b] == c) b++;
                    if (c != -1) {
                        int x0 = Math.max(lo, ox + a * sp), x1 = Math.min(hi, ox + b * sp);
                        if (x1 > x0) g.fill(x + x0, y + py0, x + x1, y + py1, (alpha << 24) | c);
                    }
                    a = b;
                }
            }
        }

        double scale = cell / (double) bpc;
        if (mc.player != null && !preview) {
            int cx = x + size / 2, cy = y + size / 2;
            double pxx = mc.player.getX(), pzz = mc.player.getZ();
            if (cfg.mmFinds) {
                for (Finder f : Finders.ALL) {
                    if (!f.enabled) continue;
                    for (Finder.Hit h : f.shown()) {
                        dot(g, cx, cy, size, circle, (h.cx() - pxx) * scale, (h.cz() - pzz) * scale, 0xFF000000 | f.colorFor(h), 3);
                    }
                }
            }
            if (cfg.mmPlayers && mc.level != null) {
                for (Player p : mc.level.players()) {
                    if (p == mc.player) continue;
                    dot(g, cx, cy, size, circle, (p.getX() - pxx) * scale, (p.getZ() - pzz) * scale, 0xFFFF4444, 3);
                }
            }
            if (cfg.hasDeath && Modules.deathHere(mc, cfg)) {
                dot(g, cx, cy, size, circle, (cfg.deathX - pxx) * scale, (cfg.deathZ - pzz) * scale, 0xFFFFFFFF, 3);
            }
        }

        // you: an arrow that turns with your view
        int cx = x + size / 2, cy = y + size / 2;
        g.pose().pushMatrix();
        g.pose().translate((float) cx, (float) cy);
        if (mc.player != null) g.pose().rotate((float) Math.toRadians(mc.player.getYRot() - 180f));
        for (int r = 0; r < 6; r++) {
            int hw = r / 2;
            g.fill(-hw - 1, -4 + r, hw + 2, -3 + r, 0xFF000000);
        }
        for (int r = 0; r < 5; r++) {
            int hw = r / 2;
            g.fill(-hw, -4 + r + 1, hw + 1, -3 + r + 1, 0xFFFFFFFF);
        }
        g.pose().popMatrix();

        // frame
        if (cfg.mmBorder) {
            if (circle) Shapes.ring(g, x + size / 2.0, y + size / 2.0, size / 2.0, 2, 0xFF000000 | accent);
            else Shapes.outline(g, x, y, size, size, radius, 0, Shapes.ALL, 2, 0xFF000000 | accent);
        }
        g.drawString(mc.font, "N", x + size / 2 - 2, y + 3, 0xFFFFFFFF, true);
        if (cave) g.drawString(mc.font, "CAVE", x + 4, y + size - 12, 0xFFFFD27A, true);
        if (cfg.mmCoords && mc.player != null) {
            String s = (int) mc.player.getX() + ", " + (int) mc.player.getY() + ", " + (int) mc.player.getZ();
            g.drawString(mc.font, s, x + size / 2 - mc.font.width(s) / 2, y + size + 3, 0xFFFFFFFF, true);
        }
    }

    /** Pixels cut off the left/right of row py of a size x size shape with corner radius r. */
    private static int inset(int py, int size, int r) {
        if (r <= 0) return 0;
        int i = Math.min(py, size - 1 - py);
        return i >= r ? 0 : Shapes.inset(Math.max(0, i), r, 0);
    }

    private static void dot(GuiGraphics g, int cx, int cy, int size, boolean circle, double dx, double dz, int col, int s) {
        double half = size / 2.0 - 3;
        if (circle) {
            double d = Math.hypot(dx, dz);
            if (d > half) {
                dx = dx / d * half;
                dz = dz / d * half;
            }
        } else {
            dx = Math.max(-half, Math.min(half, dx));
            dz = Math.max(-half, Math.min(half, dz));
        }
        int x = (int) Math.round(cx + dx), y = (int) Math.round(cz(cy, dz));
        g.fill(x - 2, y - 2, x - 2 + s + 2, y - 2 + s + 2, 0xFF000000);
        g.fill(x - 1, y - 1, x - 1 + s, y - 1 + s, col);
    }

    private static double cz(int cy, double dz) {
        return cy + dz;
    }
}
