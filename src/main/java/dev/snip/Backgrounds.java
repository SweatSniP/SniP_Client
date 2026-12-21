package dev.snip;

import net.minecraft.client.gui.GuiGraphics;

/** Procedural window backgrounds. Everything is drawn with fills, clipped to the window rectangle. */
public final class Backgrounds {
    private Backgrounds() {}

    public static final String[] NAMES = {
        "Gradient", "Solid", "Grid", "Stripes", "Diagonal", "Dots", "Checker", "Stars", "Aurora", "Scanlines"
    };

    private static int hash(int n) {
        n = (n ^ 61) ^ (n >>> 16);
        n *= 9;
        n ^= n >>> 4;
        n *= 0x27D4EB2D;
        n ^= n >>> 15;
        return n & 0x7FFFFFFF;
    }

    public static void draw(GuiGraphics g, int x, int y, int w, int h, SnipConfig c, int accent, long ms) {
        int alpha = c.uiAlpha * 255 / 100;
        int top = Colors.argb(alpha, Colors.rgb(c.bgR1, c.bgG1, c.bgB1));
        int bot = Colors.argb(alpha, Colors.rgb(c.bgR2, c.bgG2, c.bgB2));
        int type = Math.floorMod(c.bgType, NAMES.length);

        int r = Math.max(0, Math.min(c.radiusWin, Math.min(w, h) / 2));
        if (type == 1) Shapes.rect(g, x, y, w, h, r, c.cornerStyle, c.cornerMask, top);
        else Shapes.gradient(g, x, y, w, h, r, c.cornerStyle, c.cornerMask, top, bot);

        if (r <= 0 || c.cornerStyle == 2 || c.cornerMask == 0) {
            pattern(g, x, y, w, h, c, accent, ms, type);
            return;
        }
        // keep the pattern out of the rounded corners: three non-overlapping bands
        int[][] bands = {{x + r, y, w - 2 * r, r}, {x, y + r, w, h - 2 * r}, {x + r, y + h - r, w - 2 * r, r}};
        for (int[] b : bands) {
            if (b[2] <= 0 || b[3] <= 0) continue;
            g.enableScissor(b[0], b[1], b[0] + b[2], b[1] + b[3]);
            pattern(g, x, y, w, h, c, accent, ms, type);
            g.disableScissor();
        }
    }

    private static void pattern(GuiGraphics g, int x, int y, int w, int h, SnipConfig c, int accent, long ms, int type) {
        int s = Math.max(6, c.bgScale);
        double t = ms / 1000.0 * (c.bgSpeed / 4.0);
        int off = (int) (t * 10) % (s * 2);
        int line = Colors.argb(0x22, accent & 0xFFFFFF);
        int soft = 0x12FFFFFF;

        switch (type) {
            case 2 -> { // grid
                int o = (int) (t * 8) % s;
                for (int gx = x - o + s; gx < x + w; gx += s) g.fill(gx, y, gx + 1, y + h, line);
                for (int gy = y - o + s; gy < y + h; gy += s) g.fill(x, gy, x + w, gy + 1, line);
            }
            case 3 -> { // horizontal stripes
                for (int sy = y - off; sy < y + h; sy += s * 2) {
                    int y1 = Math.max(y, sy), y2 = Math.min(y + h, sy + s);
                    if (y2 > y1) g.fill(x, y1, x + w, y2, soft);
                }
            }
            case 4 -> { // diagonal stripes
                for (int r = 0; r < h; r += 2) {
                    int start = -(((r + off) % (s * 2)));
                    for (int xx = start; xx < w; xx += s * 2) {
                        int x1 = Math.max(0, xx), x2 = Math.min(w, xx + s);
                        if (x2 > x1) g.fill(x + x1, y + r, x + x2, y + r + 2, soft);
                    }
                }
            }
            case 5 -> { // dots
                int o = (int) (t * 6) % s;
                for (int dy = y + 4 - o; dy < y + h; dy += s) {
                    for (int dx = x + 4; dx < x + w; dx += s) {
                        if (dy >= y) g.fill(dx, dy, dx + 2, dy + 2, line);
                    }
                }
            }
            case 6 -> { // checker
                int cell = s;
                for (int row = 0; row * cell < h; row++) {
                    for (int col = 0; col * cell < w; col++) {
                        if (((row + col) & 1) != 0) continue;
                        int x1 = x + col * cell, y1 = y + row * cell;
                        g.fill(x1, y1, Math.min(x + w, x1 + cell), Math.min(y + h, y1 + cell), 0x0DFFFFFF);
                    }
                }
            }
            case 7 -> { // stars
                for (int i = 0; i < 140; i++) {
                    int px = hash(i * 2 + 1) % w;
                    int py0 = hash(i * 2 + 2) % h;
                    int py = Math.floorMod(py0 - (int) (t * (2 + i % 5)), h);
                    double tw = 0.5 + 0.5 * Math.sin(t * 2.0 + i);
                    int a = 0x30 + (int) (0x70 * tw);
                    int size = (i % 7 == 0) ? 2 : 1;
                    g.fill(x + px, y + py, x + px + size, y + py + size, Colors.argb(a, 0xFFFFFF));
                }
            }
            case 8 -> { // aurora
                int c2 = Colors.rgb(c.bgR2 + 90, c.bgG2 + 110, c.bgB2 + 140);
                for (int xx = 0; xx < w; xx += 4) {
                    double f1 = 0.5 + 0.5 * Math.sin(xx * 0.035 + t * 1.2);
                    double f2 = 0.5 + 0.5 * Math.sin(xx * 0.021 - t * 0.8 + 2.0);
                    int bh = (int) (h * (0.18 + 0.30 * f1));
                    int y0 = y + (int) (h * 0.12 * f2);
                    int x2 = Math.min(x + w, x + xx + 4);
                    g.fillGradient(x + xx, y0, x2, y0 + bh, Colors.argb(0x00, accent & 0xFFFFFF), Colors.argb(0x30, accent & 0xFFFFFF));
                    g.fillGradient(x + xx, y0 + bh, x2, Math.min(y + h, y0 + bh * 2), Colors.argb(0x30, accent & 0xFFFFFF), Colors.argb(0x00, c2));
                }
            }
            case 9 -> { // scanlines
                for (int sy = y; sy < y + h; sy += 3) g.fill(x, sy, x + w, sy + 1, 0x30000000);
            }
            default -> { }
        }
    }
}
