package dev.snip;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.HitResult;

/** Fully customizable crosshair. Replaces the vanilla one while it is switched on. */
public final class Crosshair {
    private Crosshair() {}

    public static final String[] SHAPES = {"Cross", "X", "Dot", "Circle", "Square", "Diamond", "Triangle", "T-shape"};
    public static final String[] ENTITY_COLOR_NAMES = {"Red", "Orange", "Yellow", "Green", "Cyan", "Magenta", "White"};
    private static final int[] ENTITY_COLORS = {
        0xFF3C3C, 0xFF9A2E, 0xFFE83C, 0x3CFF6E, 0x3CF0FF, 0xFF4FD8, 0xFFFFFF
    };

    public static void register() {
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (graphics, tracker) -> {
            SnipConfig c = SnipClient.config;
            Minecraft mc = Minecraft.getInstance();
            if (c != null && c.xhEnabled && mc.player != null) {
                if (!mc.options.getCameraType().isFirstPerson()) return;
                draw(graphics, graphics.guiWidth() / 2 + c.xhOffX, graphics.guiHeight() / 2 + c.xhOffY, c, mc, false);
            } else {
                original.render(graphics, tracker);
            }
        });
    }

    public static int entityColor(int index) {
        return ENTITY_COLORS[Math.floorMod(index, ENTITY_COLORS.length)];
    }

    private static void rect(GuiGraphics g, int x, int y, int w, int h, int e, int col) {
        g.fill(x - e, y - e, x + w + e, y + h + e, col);
    }

    /** Draw the crosshair centred on (cx, cy). preview = true skips movement and target effects. */
    public static void draw(GuiGraphics g, int cx, int cy, SnipConfig c, Minecraft mc, boolean preview) {
        int rgb = Colors.rgb(c.xhR, c.xhG, c.xhB);
        long ms = System.currentTimeMillis();
        if (c.xhRainbow) rgb = Colors.rainbow(ms, c.xhRainbowSpeed, 0f);

        int extra = 0;
        if (!preview && mc.player != null) {
            if (c.xhEntity && mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.ENTITY) {
                rgb = entityColor(c.xhEntColor);
            }
            if (c.xhDynamic) {
                double speed = mc.player.getDeltaMovement().horizontalDistance();
                extra = (int) Math.round(Math.min(1.0, speed / 0.3) * c.xhSpread);
            }
        }

        int alpha = c.xhAlpha * 255 / 100;
        int fill = Colors.argb(alpha, rgb);
        int gap = c.xhGap + extra;

        if (c.xhOutline) {
            shape(g, cx, cy, gap, c, Colors.argb(alpha, 0x000000), c.xhOutlineSize);
        }
        shape(g, cx, cy, gap, c, fill, 0);
    }

    private static void shape(GuiGraphics g, int cx, int cy, int gap, SnipConfig c, int col, int e) {
        int len = Math.max(1, c.xhLength);
        int t = Math.max(1, c.xhThick);
        int ht = t / 2;

        switch (Math.floorMod(c.xhShape, SHAPES.length)) {
            case 0 -> cross(g, cx, cy, gap, len, t, col, e, c.xhTop, c.xhBottom, c.xhLeft, c.xhRight);
            case 7 -> cross(g, cx, cy, gap, len, t, col, e, false, c.xhBottom, c.xhLeft, c.xhRight);
            case 1 -> {
                for (int i = 0; i < len; i++) {
                    int d = gap + i;
                    rect(g, cx + d - ht, cy + d - ht, t, t, e, col);
                    rect(g, cx - d - ht, cy + d - ht, t, t, e, col);
                    rect(g, cx + d - ht, cy - d - ht, t, t, e, col);
                    rect(g, cx - d - ht, cy - d - ht, t, t, e, col);
                }
            }
            case 2 -> {
                int r = Math.max(1, len / 2);
                for (int dy = -r; dy <= r; dy++) {
                    for (int dx = -r; dx <= r; dx++) {
                        if (dx * dx + dy * dy <= r * r) rect(g, cx + dx, cy + dy, 1, 1, e, col);
                    }
                }
            }
            case 3 -> {
                int r = Math.max(2, gap + len);
                int inner = Math.max(0, r - t);
                for (int dy = -r; dy <= r; dy++) {
                    for (int dx = -r; dx <= r; dx++) {
                        int d2 = dx * dx + dy * dy;
                        if (d2 <= r * r && d2 >= inner * inner) rect(g, cx + dx, cy + dy, 1, 1, e, col);
                    }
                }
            }
            case 4 -> {
                int r = Math.max(2, gap + len);
                rect(g, cx - r, cy - r, 2 * r + 1, t, e, col);
                rect(g, cx - r, cy + r - t + 1, 2 * r + 1, t, e, col);
                rect(g, cx - r, cy - r, t, 2 * r + 1, e, col);
                rect(g, cx + r - t + 1, cy - r, t, 2 * r + 1, e, col);
            }
            case 5 -> {
                int r = Math.max(2, gap + len);
                for (int dy = -r; dy <= r; dy++) {
                    for (int dx = -r; dx <= r; dx++) {
                        int d = Math.abs(dx) + Math.abs(dy);
                        if (d <= r && d >= r - t + 1) rect(g, cx + dx, cy + dy, 1, 1, e, col);
                    }
                }
            }
            case 6 -> {
                int r = Math.max(3, gap + len);
                for (int y = -r; y <= r; y++) {
                    int half = (y + r) / 2;
                    rect(g, cx - half, cy + y, t, 1, e, col);
                    rect(g, cx + half - t + 1, cy + y, t, 1, e, col);
                }
                rect(g, cx - r, cy + r - t + 1, 2 * r + 1, t, e, col);
            }
            default -> { }
        }

        if (c.xhDot) {
            int ds = Math.max(1, c.xhDotSize);
            rect(g, cx - ds / 2, cy - ds / 2, ds, ds, e, col);
        }
    }

    private static void cross(GuiGraphics g, int cx, int cy, int gap, int len, int t, int col, int e,
                              boolean top, boolean bottom, boolean left, boolean right) {
        int ht = t / 2;
        if (right) rect(g, cx + gap, cy - ht, len, t, e, col);
        if (left) rect(g, cx - gap - len, cy - ht, len, t, e, col);
        if (bottom) rect(g, cx - ht, cy + gap, t, len, e, col);
        if (top) rect(g, cx - ht, cy - gap - len, t, len, e, col);
    }
}
