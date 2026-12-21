package dev.snip;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.HitResult;

/**
 * Fully customizable crosshair. Replaces the vanilla one while it is switched on.
 *
 * Centering: everything is built around one "hub" square of t x t pixels, and every arm / shape is
 * mirrored around the hub's exact centre, so no side is ever a pixel longer than the other.
 */
public final class Crosshair {
    private Crosshair() {}

    public static final String[] SHAPES = {"Cross", "X", "Dot", "Circle", "Square", "Diamond", "Triangle", "T-shape"};
    public static final String[] ENTITY_COLOR_NAMES = {"Red", "Orange", "Yellow", "Green", "Cyan", "Magenta", "White"};
    private static final int[] ENTITY_COLORS = {
        0xFF3C3C, 0xFF9A2E, 0xFFE83C, 0x3CFF6E, 0x3CF0FF, 0xFF4FD8, 0xFFFFFF
    };

    /** Same blend vanilla uses for its own crosshair: result = (1 - background) so it is always visible. */
    private static final RenderPipeline INVERT = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("snip", "pipeline/invert_fill"))
            .withBlend(new BlendFunction(SourceFactor.ONE_MINUS_DST_COLOR, DestFactor.ONE_MINUS_SRC_COLOR,
                SourceFactor.ONE, DestFactor.ZERO))
            .build());

    private static boolean invert;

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

    /** Filled rectangle from (x1,y1) inclusive to (x2,y2) exclusive, grown by e on every side. */
    private static void fill(GuiGraphics g, int x1, int y1, int x2, int y2, int e, int col) {
        if (invert) {
            g.fill(INVERT, x1 - e, y1 - e, x2 + e, y2 + e, 0xFFFFFFFF);
        } else {
            g.fill(x1 - e, y1 - e, x2 + e, y2 + e, col);
        }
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

        invert = c.xhInvert;
        try {
            if (c.xhOutline && !invert) {
                shape(g, cx, cy, gap, c, Colors.argb(alpha, 0x000000), c.xhOutlineSize);
            }
            shape(g, cx, cy, gap, c, fill, 0);
        } finally {
            invert = false;
        }
    }

    private static void shape(GuiGraphics g, int cx, int cy, int gap, SnipConfig c, int col, int e) {
        int len = Math.max(1, c.xhLength);
        int t = Math.max(1, c.xhThick);

        // hub: t x t pixels; (hx,hy) is its top-left, (fx,fy) its exact centre
        int hx = cx - t / 2, hy = cy - t / 2;
        double fx = hx + t / 2.0, fy = hy + t / 2.0;

        switch (Math.floorMod(c.xhShape, SHAPES.length)) {
            case 0 -> cross(g, hx, hy, t, gap, len, col, e, c.xhTop, c.xhBottom, c.xhLeft, c.xhRight);
            case 7 -> cross(g, hx, hy, t, gap, len, col, e, false, c.xhBottom, c.xhLeft, c.xhRight);
            case 1 -> {
                // X: four diagonal arms of t x t squares, mirrored around the hub centre
                for (int i = 0; i < len; i++) {
                    int d = gap + i;
                    fill(g, hx + t + d, hy + t + d, hx + 2 * t + d, hy + 2 * t + d, e, col);       // bottom right
                    fill(g, hx - t - d, hy + t + d, hx - d, hy + 2 * t + d, e, col);               // bottom left
                    fill(g, hx + t + d, hy - t - d, hx + 2 * t + d, hy - d, e, col);               // top right
                    fill(g, hx - t - d, hy - t - d, hx - d, hy - d, e, col);                       // top left
                }
            }
            case 2 -> disc(g, fx, fy, Math.max(0.5, len / 2.0), 0, e, col);
            case 3 -> {
                double r = Math.max(2, gap + len) + t / 2.0;
                disc(g, fx, fy, r, Math.max(0, r - t), e, col);
            }
            case 4 -> {
                int r = Math.max(2, gap + len);
                int x1 = hx - r, x2 = hx + t + r, y1 = hy - r, y2 = hy + t + r;
                fill(g, x1, y1, x2, y1 + t, e, col);
                fill(g, x1, y2 - t, x2, y2, e, col);
                fill(g, x1, y1 + t, x1 + t, y2 - t, e, col);
                fill(g, x2 - t, y1 + t, x2, y2 - t, e, col);
            }
            case 5 -> {
                double r = Math.max(2, gap + len) + t / 2.0;
                int n = (int) Math.ceil(r) + 1;
                for (int dy = -n; dy <= n; dy++) {
                    for (int dx = -n; dx <= n; dx++) {
                        int px = (int) Math.floor(fx) + dx, py = (int) Math.floor(fy) + dy;
                        double d = Math.abs(px + 0.5 - fx) + Math.abs(py + 0.5 - fy);
                        if (d <= r && d > r - t) fill(g, px, py, px + 1, py + 1, e, col);
                    }
                }
            }
            case 6 -> {
                int r = Math.max(3, gap + len);
                int base = hy + r + 1;
                for (int row = 0; row <= 2 * r; row++) {
                    int half = row / 2;                                      // grows by one pixel every 2 rows
                    int y = hy - r + row;
                    fill(g, hx - half, y, hx - half + t, y + 1, e, col);
                    fill(g, hx + t + half - t, y, hx + t + half, y + 1, e, col);
                }
                int half = r;
                fill(g, hx - half, base - t, hx + t + half, base, e, col);
            }
            default -> { }
        }

        if (c.xhDot) {
            // dot parity matches the hub, so it is perfectly centred on it
            int ds = Math.max(1, c.xhDotSize);
            if ((ds & 1) != (t & 1)) ds++;
            int dx0 = (int) Math.round(fx - ds / 2.0);
            int dy0 = (int) Math.round(fy - ds / 2.0);
            fill(g, dx0, dy0, dx0 + ds, dy0 + ds, e, col);
        }
    }

    /** Pixel-centre disc / ring around (fx, fy): pixels whose centre lies within [inner, outer]. */
    private static void disc(GuiGraphics g, double fx, double fy, double outer, double inner, int e, int col) {
        int n = (int) Math.ceil(outer) + 1;
        int bx = (int) Math.floor(fx), by = (int) Math.floor(fy);
        for (int dy = -n; dy <= n; dy++) {
            for (int dx = -n; dx <= n; dx++) {
                int px = bx + dx, py = by + dy;
                double ddx = px + 0.5 - fx, ddy = py + 0.5 - fy;
                double d = Math.sqrt(ddx * ddx + ddy * ddy);
                if (d <= outer && d >= inner) fill(g, px, py, px + 1, py + 1, e, col);
            }
        }
    }

    private static void cross(GuiGraphics g, int hx, int hy, int t, int gap, int len, int col, int e,
                              boolean top, boolean bottom, boolean left, boolean right) {
        if (right) fill(g, hx + t + gap, hy, hx + t + gap + len, hy + t, e, col);
        if (left) fill(g, hx - gap - len, hy, hx - gap, hy + t, e, col);
        if (bottom) fill(g, hx, hy + t + gap, hx + t, hy + t + gap + len, e, col);
        if (top) fill(g, hx, hy - gap - len, hx + t, hy - gap, e, col);
    }
}
