package dev.snip;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Movable on-screen widgets (FPS, coordinates, armor, ...) and a customizable minimap. */
public final class Hud {
    private Hud() {}

    public static final String[] IDS = {"fps", "coords", "health", "armor", "speed", "direction", "clock", "ping", "spotify"};
    public static final String[] NAMES = {"FPS", "Coordinates", "Health", "Armor", "Speed", "Direction", "Clock", "Ping", "Spotify"};
    public static final int[] COLORS = {0xFFFFFF, 0xFF5555, 0xFFAA33, 0xFFE83C, 0x55FF77, 0x55E6FF, 0x6C8CFF, 0xFF66D9, 0xAAAAAA};

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    public static void register() {
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
            Identifier.fromNamespaceAndPath("snip", "widgets"), (graphics, tracker) -> render(graphics));
    }

    // ---------- widgets ----------

    public static SnipConfig.Widget widget(SnipConfig cfg, String id) {
        SnipConfig.Widget w = cfg.widgets.get(id);
        if (w == null) {
            int i = 0;
            for (int k = 0; k < IDS.length; k++) {
                if (IDS[k].equals(id)) i = k;
            }
            w = new SnipConfig.Widget();
            w.on = id.equals("fps") || id.equals("coords");
            w.x = 4;
            w.y = 40 + i * 16;
            cfg.widgets.put(id, w);
        }
        return w;
    }

    public static String label(String id, Minecraft mc) {
        if (mc.player == null) return NAMES[indexOf(id)];
        switch (id) {
            case "fps": return mc.getFps() + " FPS";
            case "coords": return String.format("XYZ %d %d %d", (int) Math.floor(mc.player.getX()),
                (int) Math.floor(mc.player.getY()), (int) Math.floor(mc.player.getZ()));
            case "health": {
                float hp = mc.player.getHealth(), ab = mc.player.getAbsorptionAmount();
                return String.format(Locale.ROOT, "HP %.1f%s", hp, ab > 0 ? String.format(Locale.ROOT, " +%.1f", ab) : "");
            }
            case "speed": return String.format(Locale.ROOT, "%.1f b/s", mc.player.getDeltaMovement().horizontalDistance() * 20.0);
            case "direction": {
                String n = mc.player.getDirection().getName();
                return n.substring(0, 1).toUpperCase(Locale.ROOT) + n.substring(1)
                    + String.format(Locale.ROOT, " (%d)", Math.floorMod((int) mc.player.getYRot(), 360));
            }
            case "clock": return LocalTime.now().format(CLOCK);
            case "ping": {
                int ms = 0;
                if (mc.getConnection() != null) {
                    PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
                    if (info != null) ms = info.getLatency();
                }
                return ms + " ms";
            }
            case "spotify": return Spotify.line();
            default: return "";
        }
    }

    private static int indexOf(String id) {
        for (int i = 0; i < IDS.length; i++) {
            if (IDS[i].equals(id)) return i;
        }
        return 0;
    }

    /** Size in GUI pixels of a widget, after its scale. */
    public static int[] size(Minecraft mc, SnipConfig.Widget w, String id) {
        float s = w.scale / 100f;
        if (id.equals("armor")) return new int[]{(int) (4 * 18 * s), (int) (18 * s)};
        int tw = mc.font.width(label(id, mc)) + (w.bg ? 6 : 0);
        return new int[]{(int) (tw * s), (int) ((w.bg ? 13 : 9) * s)};
    }

    public static void drawWidget(GuiGraphics g, Minecraft mc, SnipConfig.Widget w, String id) {
        float s = w.scale / 100f;
        g.pose().pushMatrix();
        g.pose().translate((float) w.x, (float) w.y);
        g.pose().scale(s, s);
        if (id.equals("armor")) {
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            if (w.bg) g.fill(0, 0, 4 * 18, 18, 0x66000000);
            for (int i = 0; i < 4; i++) {
                ItemStack st = mc.player == null ? ItemStack.EMPTY : mc.player.getItemBySlot(slots[i]);
                if (st.isEmpty()) continue;
                g.renderItem(st, i * 18 + 1, 1);
                g.renderItemDecorations(mc.font, st, i * 18 + 1, 1);
            }
        } else {
            String t = label(id, mc);
            if (w.bg) {
                g.fill(0, 0, mc.font.width(t) + 6, 13, 0x66000000);
                g.drawString(mc.font, t, 3, 3, 0xFF000000 | w.color, w.shadow);
            } else {
                g.drawString(mc.font, t, 0, 0, 0xFF000000 | w.color, w.shadow);
            }
        }
        g.pose().popMatrix();
    }

    // ---------- main render ----------

    private static void render(GuiGraphics g) {
        SnipConfig cfg = SnipClient.config;
        Minecraft mc = Minecraft.getInstance();
        if (cfg == null || mc.player == null || mc.level == null || mc.options.hideGui) return;
        if (mc.screen instanceof SnipScreen || mc.screen instanceof HudEditor) return;
        if (!cfg.hudMaster) return;

        for (String id : IDS) {
            SnipConfig.Widget w = widget(cfg, id);
            if (w.on) drawWidget(g, mc, w, id);
        }
        if (cfg.mmOn) drawMinimap(g, mc, cfg, false);

        if (cfg.deathHud && Modules.deathHere(mc, cfg)) {
            double d = Math.sqrt(mc.player.distanceToSqr(cfg.deathX, cfg.deathY, cfg.deathZ));
            g.drawString(mc.font, String.format("Last death: %d, %d, %d  (%dm)", (int) cfg.deathX, (int) cfg.deathY, (int) cfg.deathZ, (int) d),
                6, g.guiHeight() - 40, 0xFFFF6B6B, true);
        }
    }

    // ---------- minimap ----------

    private static final int CELL = 2;
    private static int[] colors = new int[0];
    private static int cells, cachedZoom = -1, lastX = Integer.MIN_VALUE, lastZ, lastTick;
    private static Object cachedLevel;

    public static int mapX(GuiGraphics g, SnipConfig cfg) {
        return cfg.mmX < 0 ? g.guiWidth() - cfg.mmSize - 4 : cfg.mmX;
    }

    /** Re-reads the blocks around the player into the colour cache (cheap enough to run every few ticks). */
    public static void tick(Minecraft mc, SnipConfig cfg) {
        if (!cfg.mmOn || mc.player == null || mc.level == null) return;
        int px = (int) Math.floor(mc.player.getX()), pz = (int) Math.floor(mc.player.getZ());
        int n = Math.max(8, cfg.mmSize / CELL);
        int zoom = Math.max(1, Math.min(4, cfg.mmZoom));
        boolean stale = colors.length != n * n || zoom != cachedZoom || cachedLevel != mc.level
            || Math.abs(px - lastX) >= zoom || Math.abs(pz - lastZ) >= zoom || mc.player.tickCount - lastTick > 40;
        if (!stale || mc.player.tickCount % 3 != 0) return;

        ClientLevel level = mc.level;
        cells = n;
        cachedZoom = zoom;
        cachedLevel = level;
        lastX = px;
        lastZ = pz;
        lastTick = mc.player.tickCount;
        if (colors.length != n * n) colors = new int[n * n];

        boolean ceiling = level.dimensionType().hasCeiling();
        int py = (int) mc.player.getY();
        int[] hts = new int[n];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minY = level.dimensionType().minY();

        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                int wx = px + (i - n / 2) * zoom, wz = pz + (j - n / 2) * zoom;
                ChunkAccess chunk = level.getChunk(wx >> 4, wz >> 4, ChunkStatus.FULL, false);
                if (chunk == null) {
                    colors[j * n + i] = 0;
                    hts[i] = Integer.MIN_VALUE;
                    continue;
                }
                int y = ceiling ? py + 1 : chunk.getHeight(Heightmap.Types.WORLD_SURFACE, wx & 15, wz & 15);
                int found = minY;
                int limit = Math.max(minY, y - 64);
                int col = 0;
                for (int yy = Math.min(y, level.getMaxY()) ; yy >= limit; yy--) {
                    pos.set(wx, yy, wz);
                    BlockState st = level.getBlockState(pos);
                    if (st.isAir()) continue;
                    MapColor mc2 = st.getMapColor(level, pos);
                    if (mc2 == MapColor.NONE) continue;
                    col = mc2.col;
                    found = yy;
                    break;
                }
                if (col == 0) {
                    colors[j * n + i] = 0x101010;
                    hts[i] = found;
                    continue;
                }
                // simple relief: brighter when the ground rises towards the viewer
                int up = (j > 0 && hts[i] != Integer.MIN_VALUE) ? found - hts[i] : 0;
                float shade = Math.max(0.72f, Math.min(1.22f, 1f + up * 0.07f));
                int r = Math.min(255, (int) (((col >> 16) & 255) * shade));
                int gg = Math.min(255, (int) (((col >> 8) & 255) * shade));
                int b = Math.min(255, (int) ((col & 255) * shade));
                colors[j * n + i] = (r << 16) | (gg << 8) | b | 0x01000000;   // top byte marks "has colour"
                hts[i] = found;
            }
        }
    }

    public static void drawMinimap(GuiGraphics g, Minecraft mc, SnipConfig cfg, boolean preview) {
        int x = mapX(g, cfg), y = cfg.mmY;
        int size = cfg.mmSize;
        int n = cells;
        int alpha = cfg.mmAlpha * 255 / 100;
        boolean circle = cfg.mmShape == 1;
        int accent = cfg.accentRgb();

        // backdrop
        g.fill(x, y, x + size, y + size, (alpha / 2 << 24) | 0x000000);

        if (n > 0 && colors.length == n * n) {
            int cellPx = Math.max(1, size / n);
            double rad = size / 2.0;
            for (int j = 0; j < n; j++) {
                int runStart = -1, runCol = 0;
                for (int i = 0; i <= n; i++) {
                    int col = -1;
                    if (i < n) {
                        int raw = colors[j * n + i];
                        int cx0 = i * cellPx + cellPx / 2, cy0 = j * cellPx + cellPx / 2;
                        boolean inside = !circle || Math.hypot(cx0 - rad, cy0 - rad) <= rad;
                        col = (inside && raw != 0) ? (raw & 0xFFFFFF) : -1;
                    }
                    if (runStart >= 0 && col != runCol) {
                        g.fill(x + runStart * cellPx, y + j * cellPx, x + i * cellPx, y + (j + 1) * cellPx, (alpha << 24) | runCol);
                        runStart = -1;
                    }
                    if (col >= 0 && runStart < 0) {
                        runStart = i;
                        runCol = col;
                    }
                }
            }
        }

        double zoom = Math.max(1, cfg.mmZoom);
        double scale = (cells > 0 ? Math.max(1, size / cells) : 1) / zoom;   // GUI pixels per block
        if (mc.player != null && !preview) {
            int cx = x + size / 2, cy = y + size / 2;
            double px = mc.player.getX(), pz = mc.player.getZ();
            if (cfg.mmFinds) {
                for (Finder f : Finders.ALL) {
                    if (!f.enabled) continue;
                    for (Finder.Hit h : f.shown()) {
                        dot(g, cx, cy, size, circle, (h.cx() - px) * scale, (h.cz() - pz) * scale, 0xFF000000 | f.colorFor(h), 2);
                    }
                }
            }
            if (cfg.mmPlayers && mc.level != null) {
                for (Player p : mc.level.players()) {
                    if (p == mc.player) continue;
                    dot(g, cx, cy, size, circle, (p.getX() - px) * scale, (p.getZ() - pz) * scale, 0xFFFF4444, 2);
                }
            }
            if (cfg.hasDeath && Modules.deathHere(mc, cfg)) {
                dot(g, cx, cy, size, circle, (cfg.deathX - px) * scale, (cfg.deathZ - pz) * scale, 0xFFFFFFFF, 2);
            }
        }
        // you
        g.fill(x + size / 2 - 1, y + size / 2 - 1, x + size / 2 + 2, y + size / 2 + 2, 0xFFFFFFFF);
        g.drawString(mc.font, "N", x + size / 2 - 2, y + 1, 0xFFFFFFFF, true);

        if (cfg.mmBorder) {
            if (circle) {
                // ring: draw a few pixel-wide dots around the edge
                double rad = size / 2.0;
                for (int a = 0; a < 360; a += 2) {
                    double t = Math.toRadians(a);
                    int bx = (int) Math.round(x + rad + Math.cos(t) * (rad - 0.5)), by = (int) Math.round(y + rad + Math.sin(t) * (rad - 0.5));
                    g.fill(bx, by, bx + 1, by + 1, accent);
                }
            } else {
                g.fill(x, y, x + size, y + 1, accent);
                g.fill(x, y + size - 1, x + size, y + size, accent);
                g.fill(x, y, x + 1, y + size, accent);
                g.fill(x + size - 1, y, x + size, y + size, accent);
            }
        }
    }

    private static void dot(GuiGraphics g, int cx, int cy, int size, boolean circle, double dx, double dz, int col, int s) {
        double half = size / 2.0 - 2;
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
        int x = (int) Math.round(cx + dx), y = (int) Math.round(cy + dz);
        g.fill(x - 1, y - 1, x - 1 + s, y - 1 + s, col);
    }
}
