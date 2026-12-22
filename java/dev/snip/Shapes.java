package dev.snip;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Rounded rectangles with any pixel radius, three corner styles and per-corner on/off. */
public final class Shapes {
    private Shapes() {}

    public static final String[] STYLES = {"Round", "Chamfer", "Square"};
    public static final int TL = 1, TR = 2, BL = 4, BR = 8, ALL = 15;

    /** Horizontal inset of the shape's edge on row i (0 = outermost row) for a corner of radius r. */
    public static int inset(int i, int r, int style) {
        if (r <= 0 || i >= r || style == 2) return 0;
        if (style == 1) return r - i;                       // straight diagonal cut
        double dy = r - i - 0.5;                            // distance of this row's centre from the arc centre
        double dx = Math.sqrt(Math.max(0, (double) r * r - dy * dy));
        return (int) Math.round(r - dx);
    }

    private static int radius(int r, int w, int h) {
        return Math.max(0, Math.min(r, Math.min(w, h) / 2));
    }

    /**
     * Pose scale the caller has already applied (the SniP window scales its whole drawing). Reset to 1 afterwards.
     */
    public static float poseScale = 1f;

    /** Real screen pixels per drawing unit. Shapes are drawn at this resolution, so edges are not blocky. */
    private static int pixels() {
        int gs = 1;
        try { gs = (int) Math.max(1, net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale()); } catch (Throwable ignored) { }
        return Math.max(1, Math.min(8, Math.round(gs * poseScale)));
    }

    private static int begin(GuiGraphics g, int r) {
        int s = pixels();
        if (r > 0) s = Math.min(s, Math.max(1, 24 / r));   // keeps corners from making thousands of fills
        g.pose().pushMatrix();
        g.pose().scale(1f / s, 1f / s);
        return s;
    }

    private static void end(GuiGraphics g) {
        g.pose().popMatrix();
    }

    /** How far in from the bounding box the shape's edge is on device row i (0 = outermost), as a fraction of a pixel. */
    private static double edge(int i, int rad, int style) {
        if (rad <= 0 || style == 2 || i >= rad) return 0;
        if (style == 1) return rad - i - 0.5;
        double dy = rad - i - 0.5;
        return rad - Math.sqrt(Math.max(0, (double) rad * rad - dy * dy));
    }

    private static int withAlpha(int color, double cov) {
        int a = (int) Math.round((color >>> 24) * Math.max(0, Math.min(1, cov)));
        return (a << 24) | (color & 0xFFFFFF);
    }

    /** One row of pixels from x position a to b (fractional), soft at both ends. */
    private static void seg(GuiGraphics g, int row, double a, double b, int color) {
        if (b <= a) return;
        int fa = (int) Math.floor(a), fb = (int) Math.floor(b);
        if (fa == fb) {
            px(g, fa, row, b - a, color);
            return;
        }
        double ca = fa + 1 - a;
        px(g, fa, row, ca, color);
        if (fb > fa + 1) g.fill(fa + 1, row, fb, row + 1, color);
        if (b > fb) px(g, fb, row, b - fb, color);
    }

    private static void px(GuiGraphics g, int x, int row, double cov, int color) {
        if (cov < 0.03) return;
        g.fill(x, row, x + 1, row + 1, cov > 0.97 ? color : withAlpha(color, cov));
    }


    // ---------- pre-made smooth sprites (one draw per shape) ----------

    private static final int[] SPR = {1, 2, 3, 4, 5, 6, 8, 10, 12, 14, 16, 20, 24, 28, 32, 40};
    private static final Identifier[] SPR_FILL = new Identifier[SPR.length];
    private static final Identifier[][] SPR_RING = new Identifier[SPR.length][5];

    static {
        for (int i = 0; i < SPR.length; i++) {
            SPR_FILL[i] = Identifier.fromNamespaceAndPath("snip", "shape/f" + SPR[i]);
            for (int t = 1; t <= 4; t++) SPR_RING[i][t] = Identifier.fromNamespaceAndPath("snip", "shape/o" + SPR[i] + "_" + t);
        }
    }

    /** Index into SPR of the sprite closest to radius r that still fits a w x h shape, or -1. */
    private static int pick(int r, int w, int h) {
        int lim = Math.min(r, (Math.min(w, h) - 1) / 2);
        if (lim < 1 || r > SPR[SPR.length - 1]) return -1;
        int best = -1;
        for (int i = 0; i < SPR.length; i++) {
            if (SPR[i] <= lim && (best < 0 || Math.abs(SPR[i] - r) <= Math.abs(SPR[best] - r))) best = i;
        }
        return best;
    }

    private static void sprite(GuiGraphics g, Identifier id, int x, int y, int w, int h, int color) {
        g.pose().pushMatrix();
        g.pose().scale(0.25f, 0.25f);
        g.blitSprite(RenderPipelines.GUI_TEXTURED, id, x * 4, y * 4, w * 4, h * 4, color);
        g.pose().popMatrix();
    }

    /** Filled shape drawn at screen-pixel resolution with soft edges. */
    public static void rect(GuiGraphics g, int x, int y, int w, int h, int r, int style, int mask, int color) {
        r = radius(r, w, h);
        if (r <= 0 || style == 2 || mask == 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        if (style == 0 && mask == ALL) {
            int k = pick(r, w, h);
            if (k >= 0) {
                sprite(g, SPR_FILL[k], x, y, w, h, color);
                return;
            }
        }
        int s = begin(g, r);
        int X = x * s, Y = y * s, W = w * s, H = h * s, R = r * s;
        for (int i = 0; i < R; i++) {
            double e = edge(i, R, style);
            seg(g, Y + i, X + ((mask & TL) != 0 ? e : 0), X + W - ((mask & TR) != 0 ? e : 0), color);
            seg(g, Y + H - 1 - i, X + ((mask & BL) != 0 ? e : 0), X + W - ((mask & BR) != 0 ? e : 0), color);
        }
        g.fill(X, Y + R, X + W, Y + H - R, color);
        end(g);
    }

    /** Vertical gradient inside the same shape. */
    public static void gradient(GuiGraphics g, int x, int y, int w, int h, int r, int style, int mask, int top, int bottom) {
        r = radius(r, w, h);
        if (style == 0 && mask == ALL && h > 2 * r + 2) {
            int k = pick(r, w, h);
            if (k >= 0) {
                int rp = SPR[k];
                int capTop = lerp(top, bottom, (rp / 2f) / h), capBot = lerp(top, bottom, 1f - (rp / 2f) / h);
                g.enableScissor(x, y, x + w, y + rp);
                sprite(g, SPR_FILL[k], x, y, w, h, capTop);
                g.disableScissor();
                g.enableScissor(x, y + h - rp, x + w, y + h);
                sprite(g, SPR_FILL[k], x, y, w, h, capBot);
                g.disableScissor();
                g.fillGradient(x, y + rp, x + w, y + h - rp, lerp(top, bottom, rp / (float) h), lerp(top, bottom, 1f - rp / (float) h));
                return;
            }
        }
        int s = begin(g, r);
        int X = x * s, Y = y * s, W = w * s, H = h * s, R = (style == 2 ? 0 : r) * s;
        for (int i = 0; i < R; i++) {
            double e = edge(i, R, style);
            int ct = lerp(top, bottom, (float) ((i + 0.5) / H));
            int cb = lerp(top, bottom, (float) ((H - 1 - i + 0.5) / H));
            seg(g, Y + i, X + ((mask & TL) != 0 ? e : 0), X + W - ((mask & TR) != 0 ? e : 0), ct);
            seg(g, Y + H - 1 - i, X + ((mask & BL) != 0 ? e : 0), X + W - ((mask & BR) != 0 ? e : 0), cb);
        }
        int r0 = R / s;
        for (int row = r0; row < h - r0; row++) {
            int col = lerp(top, bottom, h <= 1 ? 0f : (row + 0.5f) / h);
            g.fill(X, Y + row * s, X + W, Y + (row + 1) * s, col);
        }
        end(g);
    }

    /** Outline that follows the shape: the outer shape minus the inner (inset) shape. */
    public static void outline(GuiGraphics g, int x, int y, int w, int h, int r, int style, int mask, int thick, int color) {
        thick = Math.max(1, thick);
        r = radius(r, w, h);
        if (w <= thick * 2 || h <= thick * 2) {
            rect(g, x, y, w, h, r, style, mask, color);
            return;
        }
        if (r <= 0 || style == 2 || mask == 0) {
            g.fill(x, y, x + w, y + thick, color);
            g.fill(x, y + h - thick, x + w, y + h, color);
            g.fill(x, y + thick, x + thick, y + h - thick, color);
            g.fill(x + w - thick, y + thick, x + w, y + h - thick, color);
            return;
        }
        if (style == 0 && mask == ALL && thick <= 4) {
            int k = pick(r, w, h);
            if (k >= 0) {
                sprite(g, SPR_RING[k][thick], x, y, w, h, color);
                return;
            }
        }
        int s = begin(g, r);
        int X = x * s, Y = y * s, W = w * s, H = h * s, R = r * s, T = thick * s;
        int Ri = Math.max(0, R - T);
        for (int i = 0; i < R; i++) {
            double e = edge(i, R, style);
            for (int side = 0; side < 2; side++) {
                boolean top = side == 0;
                int row = top ? Y + i : Y + H - 1 - i;
                boolean cl = (mask & (top ? TL : BL)) != 0, cr = (mask & (top ? TR : BR)) != 0;
                double ol = cl ? e : 0, or = cr ? e : 0;
                if (i < T) {
                    seg(g, row, X + ol, X + W - or, color);
                } else {
                    double ei = edge(i - T, Ri, style);
                    double il = T + (cl ? ei : 0), ir = T + (cr ? ei : 0);
                    seg(g, row, X + ol, X + il, color);
                    seg(g, row, X + W - ir, X + W - or, color);
                }
            }
        }
        int m = Math.max(R, T);
        if (T > R) {
            g.fill(X, Y + R, X + W, Y + T, color);
            g.fill(X, Y + H - T, X + W, Y + H - R, color);
        }
        g.fill(X, Y + m, X + T, Y + H - m, color);
        g.fill(X + W - T, Y + m, X + W, Y + H - m, color);
        end(g);
    }

    private static int lerp(int a, int b, float t) {
        int aa = (a >>> 24), ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = (b >>> 24), br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return ((int) (aa + (ba - aa) * t) << 24) | ((int) (ar + (br - ar) * t) << 16)
            | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    /** Three soft diagonal lines in a corner (cx, cy is the corner point). Used as the resize handle. */
    public static void grip(GuiGraphics g, int cx, int cy, int color) {
        int s = begin(g, 0);
        int CX = cx * s, CY = cy * s;
        double half = 0.95 * s;
        for (int k = 0; k < 3; k++) {
            int a = (4 + k * 4) * s;
            int fade = (int) Math.min(a, 3 * s);
            for (int v = 0; v < a; v++) {
                double centre = CX - a + v + 0.5;
                double cov = 1.0;
                if (v < fade) cov = (v + 1.0) / (fade + 1.0);
                if (a - 1 - v < fade) cov = Math.min(cov, (a - v) / (fade + 1.0));
                seg(g, CY - 1 - v, centre - half, centre + half, withAlpha(color, cov));
            }
        }
        end(g);
    }

    /** Ring centred on (cx, cy) made of short rotated pieces (about 100 draws). */
    public static void ring(GuiGraphics g, double cx, double cy, double outer, double thick, int color) {
        int n = (int) Math.max(48, Math.min(160, outer * 2));
        double rm = outer - thick / 2.0;
        float len = (float) (2 * Math.PI * rm / n + 1.2);
        for (int i = 0; i < n; i++) {
            double ang = 2 * Math.PI * i / n;
            g.pose().pushMatrix();
            g.pose().translate((float) (cx + rm * Math.cos(ang)), (float) (cy + rm * Math.sin(ang)));
            g.pose().rotate((float) (ang + Math.PI / 2));
            g.pose().scale(len, (float) thick);
            g.pose().translate(-0.5f, -0.5f);
            g.fill(0, 0, 1, 1, color);
            g.pose().popMatrix();
        }
    }
}
