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

    public static final String[] SHAPES = {"Cross", "X", "Dot", "Circle", "Square", "Diamond", "Triangle", "T-shape", "Chevron", "Star"};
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

    /** Everything the shape needs, resolved from the config (-1 values mean "same as the main setting"). */
    private static final class P {
        int lt, lb, ll, lr, gx, gy, tv, th;
    }

    private static P params(SnipConfig c, int extra) {
        P p = new P();
        int len = Math.max(1, c.xhLength);
        p.lt = c.xhLenT < 0 ? len : Math.max(1, c.xhLenT);
        p.lb = c.xhLenB < 0 ? len : Math.max(1, c.xhLenB);
        p.ll = c.xhLenL < 0 ? len : Math.max(1, c.xhLenL);
        p.lr = c.xhLenR < 0 ? len : Math.max(1, c.xhLenR);
        p.gx = Math.max(0, (c.xhGapX < 0 ? c.xhGap : c.xhGapX) + extra);
        p.gy = Math.max(0, (c.xhGapY < 0 ? c.xhGap : c.xhGapY) + extra);
        p.tv = Math.max(1, c.xhThickV < 0 ? c.xhThick : c.xhThickV);
        p.th = Math.max(1, c.xhThickH < 0 ? c.xhThick : c.xhThickH);
        return p;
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
        if (c.xhPulse) {
            extra += (int) Math.round((Math.sin(ms / 1000.0 * c.xhPulseSpeed) * 0.5 + 0.5) * c.xhPulseAmt);
        }

        int alpha = c.xhAlpha * 255 / 100;
        int fill = Colors.argb(alpha, rgb);
        int dotCol = c.xhDotCustom ? Colors.argb(alpha, Colors.rgb(c.xhDotR, c.xhDotG, c.xhDotB)) : fill;
        int outCol = Colors.argb(alpha, Colors.rgb(c.xhOutR, c.xhOutG, c.xhOutB));
        P p = params(c, extra);

        boolean xf = c.xhScale != 100 || c.xhRotate != 0;
        if (xf) {
            g.pose().pushMatrix();
            g.pose().translate((float) cx, (float) cy);
            if (c.xhRotate != 0) g.pose().rotate((float) Math.toRadians(c.xhRotate));
            float sf = Math.max(0.2f, c.xhScale / 100f);
            g.pose().scale(sf, sf);
            g.pose().translate((float) -cx, (float) -cy);
        }
        invert = c.xhInvert;
        try {
            if (c.xhShadow && !invert) {
                whole(g, cx + 1, cy + 1, p, c, Colors.argb(alpha / 2, 0x000000), Colors.argb(alpha / 2, 0x000000), 0);
            }
            if (c.xhOutline && !invert) {
                whole(g, cx, cy, p, c, outCol, outCol, c.xhOutlineSize);
            }
            whole(g, cx, cy, p, c, fill, dotCol, 0);
        } finally {
            invert = false;
            if (xf) g.pose().popMatrix();
        }
    }

    private static void whole(GuiGraphics g, int cx, int cy, P p, SnipConfig c, int col, int dotCol, int e) {
        shape(g, cx, cy, p, c, col, e);
        if (c.xhRing) ring(g, cx, cy, p, c, col, e);
        if (c.xhDot) dot(g, cx, cy, p, c, dotCol, e);
    }

    private static void ring(GuiGraphics g, int cx, int cy, P p, SnipConfig c, int col, int e) {
        double fx = cx - p.tv / 2 + p.tv / 2.0, fy = cy - p.th / 2 + p.th / 2.0;
        double outer = Math.max(3, c.xhRingRadius);
        disc(g, fx, fy, outer, Math.max(0, outer - Math.max(1, c.xhRingThick)), e, col);
    }

    private static void dot(GuiGraphics g, int cx, int cy, P p, SnipConfig c, int col, int e) {
        int hx = cx - p.tv / 2, hy = cy - p.th / 2;
        double fx = hx + p.tv / 2.0, fy = hy + p.th / 2.0;
        int ds = Math.max(1, c.xhDotSize);
        if (c.xhDotCircle) {
            disc(g, fx, fy, Math.max(0.6, ds / 2.0), 0, e, col);
            return;
        }
        int dsx = (ds & 1) != (p.tv & 1) ? ds + 1 : ds;
        int dsy = (ds & 1) != (p.th & 1) ? ds + 1 : ds;
        int dx0 = (int) Math.round(fx - dsx / 2.0);
        int dy0 = (int) Math.round(fy - dsy / 2.0);
        fill(g, dx0, dy0, dx0 + dsx, dy0 + dsy, e, col);
    }

    private static void shape(GuiGraphics g, int cx, int cy, P p, SnipConfig c, int col, int e) {
        // hub: tv wide and th tall; (hx,hy) is its top-left, (fx,fy) its exact centre
        int tv = p.tv, th = p.th;
        int hx = cx - tv / 2, hy = cy - th / 2;
        double fx = hx + tv / 2.0, fy = hy + th / 2.0;
        int len = Math.max(1, c.xhLength);
        int gap = Math.max(p.gx, p.gy);
        int shape = Math.floorMod(c.xhShape, SHAPES.length);

        switch (shape) {
            case 0 -> cross(g, hx, hy, p, col, e, c.xhTop, c.xhBottom, c.xhLeft, c.xhRight);
            case 7 -> cross(g, hx, hy, p, col, e, false, c.xhBottom, c.xhLeft, c.xhRight);
            case 1 -> xArms(g, hx, hy, p, len, col, e);
            case 9 -> {
                cross(g, hx, hy, p, col, e, c.xhTop, c.xhBottom, c.xhLeft, c.xhRight);
                xArms(g, hx, hy, p, len, col, e);
            }
            case 2 -> disc(g, fx, fy, Math.max(0.5, len / 2.0), 0, e, col);
            case 3 -> {
                double r = Math.max(2, gap + len) + Math.max(tv, th) / 2.0;
                disc(g, fx, fy, r, Math.max(0, r - Math.max(tv, th)), e, col);
            }
            case 4 -> {
                int r = Math.max(2, gap + len);
                int x1 = hx - r, x2 = hx + tv + r, y1 = hy - r, y2 = hy + th + r;
                fill(g, x1, y1, x2, y1 + th, e, col);
                fill(g, x1, y2 - th, x2, y2, e, col);
                fill(g, x1, y1 + th, x1 + tv, y2 - th, e, col);
                fill(g, x2 - tv, y1 + th, x2, y2 - th, e, col);
            }
            case 5 -> {
                double r = Math.max(2, gap + len) + Math.max(tv, th) / 2.0;
                double t = Math.max(tv, th);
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
                    int half = row / 2;
                    int y = hy - r + row;
                    fill(g, hx - half, y, hx - half + tv, y + 1, e, col);
                    fill(g, hx + half, y, hx + half + tv, y + 1, e, col);
                }
                fill(g, hx - r, base - th, hx + tv + r, base, e, col);
            }
            case 8 -> {
                // chevron "^": row i is i pixels either side of the centre line, so it is exactly symmetric
                int top = (int) Math.floor(fy - len / 2.0);
                for (int i = 0; i < len; i++) {
                    int o = i + gap / 2;
                    fill(g, hx - o, top + i, hx - o + tv, top + i + 1, e, col);
                    if (o != 0) fill(g, hx + o, top + i, hx + o + tv, top + i + 1, e, col);
                }
            }
            default -> { }
        }
    }

    private static void xArms(GuiGraphics g, int hx, int hy, P p, int len, int col, int e) {
        int tv = p.tv, th = p.th;
        int gap = Math.max(p.gx, p.gy);
        for (int i = 0; i < len; i++) {
            int d = gap + i;
            fill(g, hx + tv + d, hy + th + d, hx + 2 * tv + d, hy + 2 * th + d, e, col);
            fill(g, hx - tv - d, hy + th + d, hx - d, hy + 2 * th + d, e, col);
            fill(g, hx + tv + d, hy - th - d, hx + 2 * tv + d, hy - d, e, col);
            fill(g, hx - tv - d, hy - th - d, hx - d, hy - d, e, col);
        }
    }

    /** Pixel-centre disc / ring around (fx, fy): pixels whose centre lies within [inner, outer]. */
    private static void disc(GuiGraphics g, double fx, double fy, double outer, double inner, int e, int col) {
        int n = (int) Math.ceil(outer) + 1;
        int bx = (int) Math.floor(fx), by = (int) Math.floor(fy);
        for (int dy = -n; dy <= n; dy++) {
            int runStart = Integer.MIN_VALUE;
            for (int dx = -n; dx <= n + 1; dx++) {
                boolean in = false;
                if (dx <= n) {
                    double ddx = bx + dx + 0.5 - fx, ddy = by + dy + 0.5 - fy;
                    double d = Math.sqrt(ddx * ddx + ddy * ddy);
                    in = d <= outer && d >= inner;
                }
                if (in && runStart == Integer.MIN_VALUE) runStart = dx;
                if (!in && runStart != Integer.MIN_VALUE) {
                    fill(g, bx + runStart, by + dy, bx + dx, by + dy + 1, e, col);
                    runStart = Integer.MIN_VALUE;
                }
            }
        }
    }

    private static void cross(GuiGraphics g, int hx, int hy, P p, int col, int e,
                              boolean top, boolean bottom, boolean left, boolean right) {
        int tv = p.tv, th = p.th;
        if (right) fill(g, hx + tv + p.gx, hy, hx + tv + p.gx + p.lr, hy + th, e, col);
        if (left) fill(g, hx - p.gx - p.ll, hy, hx - p.gx, hy + th, e, col);
        if (bottom) fill(g, hx, hy + th + p.gy, hx + tv, hy + th + p.gy + p.lb, e, col);
        if (top) fill(g, hx, hy - p.gy - p.lt, hx + tv, hy - p.gy, e, col);
    }
}
