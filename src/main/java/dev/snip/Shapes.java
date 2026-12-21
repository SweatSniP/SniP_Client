package dev.snip;

import net.minecraft.client.gui.GuiGraphics;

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

    /** Filled shape. Overlap-free rows, so semi-transparent colours blend evenly. */
    public static void rect(GuiGraphics g, int x, int y, int w, int h, int r, int style, int mask, int color) {
        r = radius(r, w, h);
        if (r <= 0 || style == 2 || mask == 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        for (int i = 0; i < r; i++) {
            int l = (mask & TL) != 0 ? inset(i, r, style) : 0;
            int rr = (mask & TR) != 0 ? inset(i, r, style) : 0;
            g.fill(x + l, y + i, x + w - rr, y + i + 1, color);
            l = (mask & BL) != 0 ? inset(i, r, style) : 0;
            rr = (mask & BR) != 0 ? inset(i, r, style) : 0;
            g.fill(x + l, y + h - 1 - i, x + w - rr, y + h - i, color);
        }
        g.fill(x, y + r, x + w, y + h - r, color);
    }

    /** Vertical gradient inside the same shape (one fill per row). */
    public static void gradient(GuiGraphics g, int x, int y, int w, int h, int r, int style, int mask, int top, int bottom) {
        r = radius(r, w, h);
        for (int row = 0; row < h; row++) {
            float t = h <= 1 ? 0f : row / (float) (h - 1);
            int col = lerp(top, bottom, t);
            int l = 0, rr = 0;
            if (row < r && style != 2) {
                l = (mask & TL) != 0 ? inset(row, r, style) : 0;
                rr = (mask & TR) != 0 ? inset(row, r, style) : 0;
            } else if (row >= h - r && style != 2) {
                int i = h - 1 - row;
                l = (mask & BL) != 0 ? inset(i, r, style) : 0;
                rr = (mask & BR) != 0 ? inset(i, r, style) : 0;
            }
            g.fill(x + l, y + row, x + w - rr, y + row + 1, col);
        }
    }

    /** Outline that follows the shape: the outer shape minus the inner (inset) shape. */
    public static void outline(GuiGraphics g, int x, int y, int w, int h, int r, int style, int mask, int thick, int color) {
        thick = Math.max(1, thick);
        r = radius(r, w, h);
        if (w <= thick * 2 || h <= thick * 2) {
            rect(g, x, y, w, h, r, style, mask, color);
            return;
        }
        int ri = Math.max(0, r - thick);
        for (int row = 0; row < h; row++) {
            int[] o = span(row, w, h, r, style, mask);
            boolean edge = row < thick || row >= h - thick;
            if (edge) {
                g.fill(x + o[0], y + row, x + w - o[1], y + row + 1, color);
            } else {
                int[] in = span(row - thick, w - 2 * thick, h - 2 * thick, ri, style, mask);
                int il = thick + in[0], ir = thick + in[1];
                g.fill(x + o[0], y + row, x + Math.max(o[0], il), y + row + 1, color);
                g.fill(x + w - Math.max(o[1], ir), y + row, x + w - o[1], y + row + 1, color);
            }
        }
    }

    private static int[] span(int row, int w, int h, int r, int style, int mask) {
        r = radius(r, w, h);
        int l = 0, rr = 0;
        if (style != 2 && r > 0) {
            if (row < r) {
                l = (mask & TL) != 0 ? inset(row, r, style) : 0;
                rr = (mask & TR) != 0 ? inset(row, r, style) : 0;
            } else if (row >= h - r) {
                int i = h - 1 - row;
                l = (mask & BL) != 0 ? inset(i, r, style) : 0;
                rr = (mask & BR) != 0 ? inset(i, r, style) : 0;
            }
        }
        return new int[]{l, rr};
    }

    private static int lerp(int a, int b, float t) {
        int aa = (a >>> 24), ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = (b >>> 24), br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return ((int) (aa + (ba - aa) * t) << 24) | ((int) (ar + (br - ar) * t) << 16)
            | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }
}
