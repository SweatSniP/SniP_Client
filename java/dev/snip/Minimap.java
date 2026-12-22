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

    public static final int LEVELS = 9;
    /** Screen pixels per block for each zoom level (1 = closest). At 16 every texture pixel is 2 screen pixels. */
    private static final double[] PPB = {16, 8, 6, 4, 3, 2, 1, 0.5, 0.25};
    public static final String[] LEVEL_NAMES = {"16 px per block (texture detail)", "8 px per block", "6 px per block", "4 px per block",
        "3 px per block", "2 px per block", "1 px per block", "1 px per 2 blocks", "1 px per 4 blocks"};
    public static final String[] MODES = {"Auto", "Surface", "Cave"};

    private static final int F_WATER = 1, F_VOID = 2;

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
        icons.clear();
    }

    private static List<String> candidates(String name) {
        List<String> cands = new ArrayList<>();
        if (name.equals("water")) cands.add("water_still");
        else if (name.equals("lava")) cands.add("lava_still");
        else if (name.equals("redstone_wire")) cands.add("redstone_dust_dot");
        else if (name.equals("bamboo_sapling")) cands.add("bamboo_stage0");
        else if (name.equals("piston_head")) cands.add("piston_top");
        else if (name.equals("moving_piston")) cands.add("piston_side");
        else if (name.equals("kelp_plant")) cands.add("kelp_plant");
        else if (name.equals("tall_seagrass")) cands.add("tall_seagrass_top");
        else if (name.equals("bubble_column")) cands.add("water_still");
        else if (name.equals("frosted_ice")) cands.add("frosted_ice_0");
        String n = name;
        if (n.startsWith("potted_")) n = n.substring(7);
        if (n.startsWith("wall_")) n = n.substring(5);
        if (n.startsWith("attached_")) n = n.substring(9);
        if (n.endsWith("_wall_sign") || n.endsWith("_wall_hanging_sign") || n.endsWith("_sign") || n.endsWith("_hanging_sign")) {
            cands.add(n.replaceAll("_(wall_)?(hanging_)?sign$", "") + "_planks");
        }
        if (n.endsWith("_wall_banner") || n.endsWith("_banner")) {
            cands.add(n.replaceAll("_(wall_)?banner$", "") + "_wool");
        }
        if (n.endsWith("_wall_head") || n.endsWith("_head") || n.endsWith("_wall_skull") || n.endsWith("_skull")) {
            cands.add("soul_sand");
        }
        String[] forms = {name, n};
        for (String f : forms) {
            cands.add(f + "_top");
            cands.add(f);
            cands.add(f + "_side");
            cands.add(f + "_front");
            cands.add(f + "_0");
            cands.add(f + "_stage0");
            cands.add(f + "_bottom");
            cands.add(f + "_still");
            cands.add(f + "_on");
            cands.add(f + "_inside");
            cands.add(f + "_stem");
            cands.add(f + "_leaves");
        }
        for (String suf : SUFFIXES) {
            if (n.endsWith(suf)) {
                String base = n.substring(0, n.length() - suf.length());
                cands.add(base);
                cands.add(base + "_planks");
                cands.add(base + "s");
                cands.add(base + "_top");
                cands.add(base + "_block");
                cands.add(base + "_bricks");
                cands.add(base + "_wool");
            }
        }
        return cands;
    }

    private static int[] loadCells(Minecraft mc, Block b, int n) {
        try {
            Identifier key = BuiltInRegistries.BLOCK.getKey(b);
            String ns = key.getNamespace();
            for (String cand : candidates(key.getPath())) {
                int[] cells = readCells(mc, Identifier.fromNamespaceAndPath(ns, "textures/block/" + cand + ".png"), n);
                if (cells != null) return cells;
                if (!ns.equals("minecraft")) {
                    cells = readCells(mc, Identifier.fromNamespaceAndPath("minecraft", "textures/block/" + cand + ".png"), n);
                    if (cells != null) return cells;
                }
            }
        } catch (Throwable ignored) { }
        return null;
    }

    private static final Map<Block, int[]> icons = new HashMap<>();
    private static final int[] NO_ICON = new int[0];

    /** 8x8 colours (rgb) of a block's real texture for the block picker, or null if it has none. */
    public static int[] icon(Minecraft mc, Block b) {
        int[] got = icons.get(b);
        if (got == null) {
            got = loadCells(mc, b, 8);
            icons.put(b, got == null ? NO_ICON : got);
        }
        return got == NO_ICON ? null : got;
    }

    private static int palette(Minecraft mc, Block b) {
        Integer got = palIndex.get(b);
        if (got != null) return got;
        int[] grid = loadCells(mc, b, 8);
        int idx = -1;
        if (grid != null) {
            grids.add(grid);
            idx = grids.size() - 1;
        }
        palIndex.put(b, idx);
        return idx;
    }

    /** n x n average colours (rgb) of a texture, or null if it can't be read. */
    private static int[] readCells(Minecraft mc, Identifier id, int n) {
        try {
            Optional<Resource> res = mc.getResourceManager().getResource(id);
            if (res.isEmpty()) return null;
            BufferedImage img;
            try (InputStream in = res.get().open()) {
                img = ImageIO.read(in);
            }
            if (img == null) return null;
            int w = img.getWidth(), h = Math.min(img.getHeight(), w);   // animated strips: first frame
            if (w < n || h < n) return null;
            int cells = n * n;
            int[] out = new int[cells];
            long tr = 0, tg = 0, tb = 0, tn = 0;
            long[] sr = new long[cells], sg = new long[cells], sb = new long[cells], sn = new long[cells];
            for (int yy = 0; yy < h; yy++) {
                for (int xx = 0; xx < w; xx++) {
                    int p = img.getRGB(xx, yy);
                    if ((p >>> 24) < 40) continue;
                    int cell = (yy * n / h) * n + (xx * n / w);
                    int r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
                    sr[cell] += r; sg[cell] += g; sb[cell] += b; sn[cell]++;
                    tr += r; tg += g; tb += b; tn++;
                }
            }
            if (tn == 0) return null;
            int avg = (int) (tr / tn) << 16 | (int) (tg / tn) << 8 | (int) (tb / tn);
            for (int i = 0; i < cells; i++) {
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
        int n = Math.max(1, grid.length);
        return (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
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

    public static double ppb(SnipConfig cfg) {
        return PPB[level(cfg)];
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

        int half = (int) Math.ceil(cfg.mmSize / 2.0 * 1.45 / ppb(cfg)) + 3;
        int range = Math.min(12, (int) Math.ceil(half / 16.0) + 1);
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

    // ---------- picture ----------

    private static net.minecraft.client.renderer.texture.DynamicTexture tex;
    private static Identifier texId;
    private static int texSize;

    private static boolean ensureTexture(Minecraft mc, int size) {
        try {
            if (tex != null && texSize == size) return true;
            if (tex != null && texId != null) {
                mc.getTextureManager().release(texId);
                tex = null;
            }
            tex = new net.minecraft.client.renderer.texture.DynamicTexture(() -> "snip minimap", size, size, false);
            texId = Identifier.fromNamespaceAndPath("snip", "minimap");
            mc.getTextureManager().register(texId, tex);
            texSize = size;
            return true;
        } catch (Throwable t) {
            tex = null;
            return false;
        }
    }

    /** 0..1 how much of pixel (px,py) lies inside the circle or rounded square. */
    private static double cover(int px, int py, int size, int radius, boolean circle) {
        double cx = px + 0.5, cy = py + 0.5;
        if (circle) {
            double d = Math.hypot(cx - size / 2.0, cy - size / 2.0);
            return Math.max(0, Math.min(1, size / 2.0 - d + 0.5));
        }
        if (radius <= 0) return 1;
        double dx = Math.max(radius - cx, cx - (size - radius)), dy = Math.max(radius - cy, cy - (size - radius));
        if (dx <= 0 || dy <= 0) return 1;
        return Math.max(0, Math.min(1, radius - Math.hypot(dx, dy) + 0.5));
    }

    private static Tile[] grid;
    private static int gridW, gridH, gridCx0, gridCz0;

    private static Tile tg(int wx, int wz) {
        int tx = (wx >> 4) - gridCx0, tz = (wz >> 4) - gridCz0;
        if (tx < 0 || tz < 0 || tx >= gridW || tz >= gridH) return null;
        return grid[tz * gridW + tx];
    }

    private static int hg(int wx, int wz, int fallback) {
        Tile t = tg(wx, wz);
        return t == null ? fallback : t.y[(wz & 15) * 16 + (wx & 15)];
    }

    /** Draws the map into a texture, one pixel per screen pixel, sampling the real block textures. */
    private static boolean paint(Minecraft mc, SnipConfig cfg, int size, int radius, boolean circle, int alpha) {
        if (!ensureTexture(mc, size)) return false;
        var img = tex.getPixels();
        if (img == null) return false;
        boolean swap = cfg.mmSwapRB;
        boolean haveData = mc.player != null && mc.level != null && tilesLevel == mc.level && !tiles.isEmpty();
        double ppb = ppb(cfg);
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double pxw = mc.player == null ? 0 : net.minecraft.util.Mth.lerp(pt, mc.player.xo, mc.player.getX());
        double pzw = mc.player == null ? 0 : net.minecraft.util.Mth.lerp(pt, mc.player.zo, mc.player.getZ());
        double yaw = mc.player == null ? 0 : Math.toRadians(mc.player.getYRot());
        boolean rot = cfg.mmRotate;
        double cs = Math.cos(yaw), sn = Math.sin(yaw);
        boolean cave = caveShown;
        int slice = mc.player == null ? 0 : (int) Math.floor(mc.player.getY()) + 2;

        if (haveData) {
            double reach = size / 2.0 * 1.45 / ppb + 3;
            gridCx0 = (int) Math.floor((pxw - reach) / 16);
            gridCz0 = (int) Math.floor((pzw - reach) / 16);
            gridW = (int) Math.floor((pxw + reach) / 16) - gridCx0 + 1;
            gridH = (int) Math.floor((pzw + reach) / 16) - gridCz0 + 1;
            if (grid == null || grid.length < gridW * gridH) grid = new Tile[gridW * gridH];
            for (int j = 0; j < gridH; j++) {
                for (int i = 0; i < gridW; i++) grid[j * gridW + i] = tiles.get(key(gridCx0 + i, gridCz0 + j));
            }
        }

        int voidCol = 0x0B0B12;
        int lastBx = Integer.MIN_VALUE, lastBz = Integer.MIN_VALUE;
        Tile lt = null;
        int lIdx = 0, lS256 = 256;
        int[] lGrid = null;
        boolean lWater = false;
        int half = size / 2;
        boolean showGrid = cfg.mmGrid;

        for (int py = 0; py < size; py++) {
            for (int px = 0; px < size; px++) {
                double cov = cover(px, py, size, radius, circle);
                if (cov <= 0) {
                    img.setPixel(px, py, 0);
                    continue;
                }
                int rgb;
                if (!haveData) {
                    rgb = voidCol;
                } else {
                    double ox = px + 0.5 - size / 2.0, oz = py + 0.5 - size / 2.0;
                    double wx, wz;
                    if (rot) {
                        wx = pxw + (-cs * ox + sn * oz) / ppb;
                        wz = pzw + (-sn * ox - cs * oz) / ppb;
                    } else {
                        wx = pxw + ox / ppb;
                        wz = pzw + oz / ppb;
                    }
                    int bx = (int) Math.floor(wx), bz = (int) Math.floor(wz);
                    if (bx != lastBx || bz != lastBz) {
                        lastBx = bx;
                        lastBz = bz;
                        lt = tg(bx, bz);
                        if (lt != null) {
                            lIdx = (bz & 15) * 16 + (bx & 15);
                            int h = lt.y[lIdx];
                            lWater = (lt.flag[lIdx] & F_WATER) != 0;
                            double relief = lWater ? 0 : ((h - hg(bx, bz - 1, h)) * 0.06 + (h - hg(bx - 1, bz, h)) * 0.03);
                            double s = lt.cave ? Math.max(0.38, 1.0 - Math.max(0, slice - h) * 0.028) * (1 + relief * 0.6) : 1.0 + relief;
                            lS256 = (int) (Math.max(0.55, Math.min(1.35, s)) * 256);
                            int pal = lt.pal[lIdx];
                            lGrid = (!lWater && pal >= 0 && pal < grids.size()) ? grids.get(pal) : null;
                        }
                    }
                    if (lt == null) {
                        rgb = voidCol;
                    } else if (lGrid != null) {
                        int tx = Math.min(7, (int) ((wx - bx) * 8)), tz = Math.min(7, (int) ((wz - bz) * 8));
                        rgb = shadeColor(mul(lGrid[tz * 8 + tx], lt.tint[lIdx]), lS256);
                        if (showGrid && ppb >= 2 && ((bx & 15) == 0 && tx == 0 || (bz & 15) == 0 && tz == 0)) rgb = lerp(rgb, 0xFFFFFF, 0.35);
                    } else {
                        rgb = shadeColor(lt.base[lIdx], lS256);
                        if (showGrid && ppb >= 2 && ((bx & 15) == 0 && (wx - bx) < 1.0 / ppb || (bz & 15) == 0 && (wz - bz) < 1.0 / ppb)) rgb = lerp(rgb, 0xFFFFFF, 0.35);
                    }
                }
                int a = (int) (alpha * cov);
                int argb = (a << 24) | rgb;
                if (swap) argb = (a << 24) | ((rgb & 255) << 16) | (rgb & 0xFF00) | ((rgb >> 16) & 255);
                img.setPixel(px, py, argb);
            }
        }
        tex.upload();
        return true;
    }

    /** Screen offset (pixels from the map centre) of a world offset in blocks. */
    private static double[] toScreen(SnipConfig cfg, Minecraft mc, double dx, double dz) {
        double ppb = ppb(cfg);
        if (!cfg.mmRotate || mc.player == null) return new double[]{dx * ppb, dz * ppb};
        double yaw = Math.toRadians(mc.player.getYRot());
        double cs = Math.cos(yaw), sn = Math.sin(yaw);
        // inverse of the rotation used in paint()
        double ox = (-cs * dx - sn * dz) * ppb;
        double oz = (sn * dx - cs * dz) * ppb;
        return new double[]{ox, oz};
    }

    public static void draw(GuiGraphics g, Minecraft mc, SnipConfig cfg, boolean preview) {
        int x = Hud.mapX(g, cfg), y = cfg.mmY;
        int size = cfg.mmSize;
        int alpha = Math.max(20, cfg.mmAlpha * 255 / 100);
        boolean circle = cfg.mmShape == 1;
        int radius = circle ? size / 2 : Math.max(0, Math.min(cfg.mmRound, size / 2));
        int accent = cfg.accentRgb();

        if (paint(mc, cfg, size, radius, circle, alpha)) {
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, texId, x, y, 0f, 0f, size, size, size, size);
        } else {
            Shapes.rect(g, x, y, size, size, radius, 0, Shapes.ALL, (alpha / 2 << 24));
        }

        if (mc.player != null && !preview) {
            int cx = x + size / 2, cy = y + size / 2;
            double pxx = mc.player.getX(), pzz = mc.player.getZ();
            if (cfg.mmFinds) {
                for (Finder f : Finders.ALL) {
                    if (!f.enabled) continue;
                    for (Finder.Hit h : f.shown()) {
                        double[] o = toScreen(cfg, mc, h.cx() - pxx, h.cz() - pzz);
                        dot(g, cx, cy, size, circle, o[0], o[1], 0xFF000000 | f.colorFor(h), 3);
                    }
                }
            }
            if (cfg.mmEnts && mc.level != null) {
                int n = 0;
                for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
                    if (e == mc.player || ++n > 400) continue;
                    int col;
                    if (e instanceof Player) col = cfg.mmPlayers ? 0xFFFF4444 : 0;
                    else if (e instanceof net.minecraft.world.entity.monster.Enemy) col = 0xFFFF5030;
                    else if (e instanceof net.minecraft.world.entity.item.ItemEntity) col = 0xFFFFE04A;
                    else if (e instanceof net.minecraft.world.entity.npc.Villager) col = 0xFF4AE0FF;
                    else if (e instanceof net.minecraft.world.entity.animal.Animal) col = 0xFF5CFF6A;
                    else col = 0;
                    if (col == 0) continue;
                    double[] o = toScreen(cfg, mc, e.getX() - pxx, e.getZ() - pzz);
                    if (Math.abs(o[0]) > size / 2.0 || Math.abs(o[1]) > size / 2.0) continue;
                    dot(g, cx, cy, size, circle, o[0], o[1], col, 2);
                }
            } else if (cfg.mmPlayers && mc.level != null) {
                for (Player p : mc.level.players()) {
                    if (p == mc.player) continue;
                    double[] o = toScreen(cfg, mc, p.getX() - pxx, p.getZ() - pzz);
                    dot(g, cx, cy, size, circle, o[0], o[1], 0xFFFF4444, 3);
                }
            }
            if (cfg.mmWps && cfg.waypoints != null) {
                String dim = Modules.dimName(mc);
                for (SnipConfig.Wp wp : cfg.waypoints) {
                    if (!wp.dim.equals(dim)) continue;
                    double[] o = toScreen(cfg, mc, wp.x - pxx, wp.z - pzz);
                    dot(g, cx, cy, size, circle, o[0], o[1], 0xFF4DFF9A, 4);
                }
            }
            if (cfg.hasDeath && Modules.deathHere(mc, cfg)) {
                double[] o = toScreen(cfg, mc, cfg.deathX - pxx, cfg.deathZ - pzz);
                dot(g, cx, cy, size, circle, o[0], o[1], 0xFFFFFFFF, 3);
            }
        }

        // you: an arrow that turns with your view (or points up when the map turns instead)
        int cx = x + size / 2, cy = y + size / 2;
        g.pose().pushMatrix();
        g.pose().translate((float) cx, (float) cy);
        if (mc.player != null && !cfg.mmRotate) g.pose().rotate((float) Math.toRadians(mc.player.getYRot() - 180f));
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
        if (cfg.mmRotate && mc.player != null) {
            double yaw = Math.toRadians(mc.player.getYRot());
            // north is +/-Z = (0,-1): where is it on the rotated map?
            double[] o = toScreen(cfg, mc, 0, -1000);
            double len = Math.hypot(o[0], o[1]);
            double ex = o[0] / len * (size / 2.0 - 8), ey = o[1] / len * (size / 2.0 - 8);
            g.drawString(mc.font, "N", (int) (cx + ex) - 2, (int) (cy + ey) - 4, 0xFFFF6B6B, true);
        } else {
            g.drawString(mc.font, "N", x + size / 2 - 2, y + 3, 0xFFFFFFFF, true);
        }
        if (caveShown) g.drawString(mc.font, "CAVE", x + 4, y + size - 12, 0xFFFFD27A, true);
        if (cfg.mmCoords && mc.player != null) {
            String s = (int) mc.player.getX() + ", " + (int) mc.player.getY() + ", " + (int) mc.player.getZ();
            g.drawString(mc.font, s, x + size / 2 - mc.font.width(s) / 2, y + size + 3, 0xFFFFFFFF, true);
        }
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
