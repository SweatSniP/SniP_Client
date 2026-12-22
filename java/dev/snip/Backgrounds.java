package dev.snip;

import net.minecraft.client.gui.GuiGraphics;

/** Procedural window backgrounds. Everything is drawn with fills, clipped to the window rectangle. */
public final class Backgrounds {
    private Backgrounds() {}

    public static final String[] NAMES = {
        "Gradient", "Solid", "Grid", "Stripes", "Diagonal", "Dots", "Checker", "Stars", "Aurora", "Scanlines",
        "Waves", "Rain", "Matrix", "Nebula", "Vignette", "Bubbles", "Noise", "Circuit", "Sweep", "Fireflies", "Sunrise", "Snow"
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

        if (type == 0 || type == 1) return;
        // one pass, clipped just inside the rounded corners (about 30% of the radius is enough to hide them)
        int k = (r <= 0 || c.cornerStyle == 2 || c.cornerMask == 0) ? 0 : (int) Math.ceil(r * 0.3);
        if (k > 0) g.enableScissor(x + k, y + k, x + w - k, y + h - k);
        pattern(g, x, y, w, h, c, accent, ms, type);
        if (k > 0) g.disableScissor();
    }

    private static int rgbOf(int c) {
        return c & 0xFFFFFF;
    }

    private static void pattern(GuiGraphics g, int x, int y, int w, int h, SnipConfig c, int accent, long ms, int type) {
        int s = Math.max(6, c.bgScale);
        double t = ms / 1000.0 * (c.bgSpeed / 4.0);
        int off = (int) (t * 10) % (s * 2);
        int line = Colors.argb(0x22, rgbOf(accent));
        int soft = 0x12FFFFFF;
        int ac = rgbOf(accent);

        switch (type) {
            case 2 -> { // grid
                int o = (int) (t * 8) % s;
                int step = Math.max(s, Math.min(w, h) / 24);
                for (int gx = x - o + step; gx < x + w; gx += step) g.fill(gx, y, gx + 1, y + h, line);
                for (int gy = y - o + step; gy < y + h; gy += step) g.fill(x, gy, x + w, gy + 1, line);
            }
            case 3 -> { // horizontal stripes
                int step = Math.max(s, h / 30);
                for (int sy = y - off; sy < y + h; sy += step * 2) {
                    int y1 = Math.max(y, sy), y2 = Math.min(y + h, sy + step);
                    if (y2 > y1) g.fill(x, y1, x + w, y2, soft);
                }
            }
            case 4 -> { // diagonal stripes: rotated wide strips, one draw each
                int step = Math.max(s * 2, 16);
                int span = w + h;
                g.pose().pushMatrix();
                g.pose().translate((float) x, (float) y);
                g.pose().rotate((float) (Math.PI / 4));
                int o = (int) (t * 10) % (step * 2);
                for (int d = -span - o; d < span; d += step * 2) g.fill(d, -span, d + step, span, soft);
                g.pose().popMatrix();
            }
            case 5 -> { // dots
                int o = (int) (t * 6) % s;
                int step = Math.max(s, (int) Math.ceil(Math.sqrt(w * (double) h / 600.0)));
                for (int dy = y + 4 - o; dy < y + h; dy += step) {
                    if (dy < y) continue;
                    for (int dx = x + 4; dx < x + w; dx += step) g.fill(dx, dy, dx + 2, dy + 2, line);
                }
            }
            case 6 -> { // checker
                int cell = Math.max(s, (int) Math.ceil(Math.sqrt(w * (double) h / 500.0)));
                for (int row = 0; row * cell < h; row++) {
                    for (int col = (row & 1); col * cell < w; col += 2) {
                        int x1 = x + col * cell, y1 = y + row * cell;
                        g.fill(x1, y1, Math.min(x + w, x1 + cell), Math.min(y + h, y1 + cell), 0x0DFFFFFF);
                    }
                }
            }
            case 7 -> { // stars
                for (int i = 0; i < 90; i++) {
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
                for (int xx = 0; xx < w; xx += 8) {
                    double f1 = 0.5 + 0.5 * Math.sin(xx * 0.035 + t * 1.2);
                    double f2 = 0.5 + 0.5 * Math.sin(xx * 0.021 - t * 0.8 + 2.0);
                    int bh = (int) (h * (0.18 + 0.30 * f1));
                    int y0 = y + (int) (h * 0.12 * f2);
                    int x2 = Math.min(x + w, x + xx + 8);
                    g.fillGradient(x + xx, y0, x2, y0 + bh, Colors.argb(0x00, ac), Colors.argb(0x30, ac));
                    g.fillGradient(x + xx, y0 + bh, x2, Math.min(y + h, y0 + bh * 2), Colors.argb(0x30, ac), Colors.argb(0x00, c2));
                }
            }
            case 9 -> { // scanlines
                for (int sy = y; sy < y + h; sy += 4) g.fill(x, sy, x + w, sy + 1, 0x30000000);
            }
            case 10 -> { // waves
                for (int layer = 0; layer < 2; layer++) {
                    int col = Colors.argb(layer == 0 ? 0x26 : 0x1A, layer == 0 ? ac : 0xFFFFFF);
                    for (int xx = 0; xx < w; xx += 6) {
                        double wy = h * (0.62 + 0.10 * layer) + Math.sin(xx * 0.03 + t * (1.0 + layer * 0.6) + layer * 2) * h * 0.05;
                        g.fill(x + xx, y + (int) wy, Math.min(x + w, x + xx + 6), y + h, col);
                    }
                }
            }
            case 11 -> { // rain
                for (int i = 0; i < 55; i++) {
                    int px = hash(i * 3 + 1) % w;
                    double speed = 60 + hash(i * 3 + 2) % 90;
                    int len = 10 + hash(i * 3 + 3) % 16;
                    int py = (int) Math.floorMod((long) (hash(i * 5) % (h + len) + t * speed), (long) (h + len)) - len;
                    int y1 = Math.max(0, py), y2 = Math.min(h, py + len);
                    if (y2 > y1) g.fillGradient(x + px, y + y1, x + px + 1, y + y2, Colors.argb(0x00, ac), Colors.argb(0x70, ac));
                }
            }
            case 12 -> { // matrix columns
                int cw = 11;
                for (int col = 0; col < w / cw; col++) {
                    int head = (int) Math.floorMod((long) (hash(col * 7) % (h / 8 + 10) + t * (4 + hash(col) % 6)), (long) (h / 8 + 10));
                    for (int k = 0; k < 7; k++) {
                        int cy2 = (head - k) * 8;
                        if (cy2 < 0 || cy2 >= h) continue;
                        int a = k == 0 ? 0xC0 : Math.max(0x10, 0x70 - k * 0x10);
                        g.fill(x + col * cw + 2, y + cy2, x + col * cw + 8, y + cy2 + 6, Colors.argb(a, k == 0 ? 0xC8FFD2 : 0x1FD655));
                    }
                }
            }
            case 13 -> { // nebula: slow drifting colour clouds
                int[] cols = {ac, Colors.rgb(c.bgR2 + 120, c.bgG2 + 40, c.bgB2 + 160), 0x3FA9F5};
                for (int i = 0; i < 3; i++) {
                    double ang = t * 0.25 + i * 2.1;
                    int cx2 = x + (int) (w * (0.5 + 0.28 * Math.cos(ang)));
                    int cy2 = y + (int) (h * (0.5 + 0.28 * Math.sin(ang * 1.3)));
                    int rad = Math.max(40, Math.min(w, h) / 2);
                    for (int ring = 0; ring < 4; ring++) {
                        int rr = rad * (4 - ring) / 4;
                        g.fillGradient(cx2 - rr, cy2 - rr, cx2 + rr, cy2, Colors.argb(0x00, cols[i]), Colors.argb(0x0E, cols[i]));
                        g.fillGradient(cx2 - rr, cy2, cx2 + rr, cy2 + rr, Colors.argb(0x0E, cols[i]), Colors.argb(0x00, cols[i]));
                    }
                }
            }
            case 14 -> { // vignette
                int e = Math.max(30, Math.min(w, h) / 3);
                g.fillGradient(x, y, x + w, y + e, 0x66000000, 0x00000000);
                g.fillGradient(x, y + h - e, x + w, y + h, 0x00000000, 0x66000000);
                for (int i = 0; i < 6; i++) {
                    int a = 0x14 - i * 2;
                    if (a <= 0) break;
                    g.fill(x + i * e / 6, y, x + i * e / 6 + e / 6, y + h, Colors.argb(a, 0));
                    g.fill(x + w - (i + 1) * e / 6, y, x + w - i * e / 6, y + h, Colors.argb(a, 0));
                }
            }
            case 15 -> { // bubbles
                for (int i = 0; i < 28; i++) {
                    int px = hash(i * 2 + 11) % w;
                    int size = 3 + hash(i * 2 + 12) % 6;
                    double speed = 12 + hash(i + 40) % 28;
                    int py = h - (int) Math.floorMod((long) (hash(i + 60) % h + t * speed), (long) (h + size)) ;
                    int sway = (int) (Math.sin(t + i) * 4);
                    int bx = x + px + sway, by = y + py;
                    int col = Colors.argb(0x40, 0xFFFFFF);
                    g.fill(bx + 1, by, bx + size - 1, by + 1, col);
                    g.fill(bx + 1, by + size - 1, bx + size - 1, by + size, col);
                    g.fill(bx, by + 1, bx + 1, by + size - 1, col);
                    g.fill(bx + size - 1, by + 1, bx + size, by + size - 1, col);
                }
            }
            case 16 -> { // noise
                int cell = Math.max(s, (int) Math.ceil(Math.sqrt(w * (double) h / 900.0)));
                int frame = (int) (t * 2);
                for (int row = 0; row * cell < h; row++) {
                    for (int col = 0; col * cell < w; col++) {
                        int hv = hash(row * 977 + col * 31 + (frame / 6) * 7919);
                        if ((hv & 7) > 2) continue;
                        int a = 0x06 + (hv >> 8) % 0x12;
                        g.fill(x + col * cell, y + row * cell, Math.min(x + w, x + (col + 1) * cell), Math.min(y + h, y + (row + 1) * cell), Colors.argb(a, 0xFFFFFF));
                    }
                }
            }
            case 17 -> { // circuit board traces
                int col = Colors.argb(0x28, ac);
                for (int i = 0; i < 36; i++) {
                    int px = hash(i * 4 + 1) % w, py = hash(i * 4 + 2) % h;
                    int len = 24 + hash(i * 4 + 3) % 80;
                    boolean horiz = (i & 1) == 0;
                    if (horiz) {
                        g.fill(x + px, y + py, Math.min(x + w, x + px + len), y + py + 1, col);
                        g.fill(x + Math.min(w - 3, px + len), y + py - 1, x + Math.min(w - 1, px + len + 3), y + py + 2, col);
                    } else {
                        g.fill(x + px, y + py, x + px + 1, Math.min(y + h, y + py + len), col);
                        g.fill(x + px - 1, y + Math.min(h - 3, py + len), x + px + 2, y + Math.min(h - 1, py + len + 3), col);
                    }
                }
                double pulse = (t * 60) % (w + 100);
                g.fill(x + (int) pulse - 50, y, x + (int) pulse - 49, y + h, Colors.argb(0x10, ac));
            }
            case 18 -> { // light sweep
                int bandW = Math.max(40, w / 3);
                int pos = (int) (((t * 70) % (w + bandW * 2)) - bandW);
                for (int i = 0; i < 14; i++) {
                    double f = 1.0 - Math.abs(i - 6.5) / 7.0;
                    int x1 = x + pos + i * bandW / 14, x2 = x1 + bandW / 14 + 1;
                    int cl = Math.max(x, x1), cr = Math.min(x + w, x2);
                    if (cr > cl) g.fill(cl, y, cr, y + h, Colors.argb((int) (0x1C * f), 0xFFFFFF));
                }
            }
            case 19 -> { // fireflies
                for (int i = 0; i < 30; i++) {
                    double ax = hash(i * 3 + 5) % 1000 / 1000.0, ay = hash(i * 3 + 6) % 1000 / 1000.0;
                    int px = x + (int) (w * (ax + 0.04 * Math.sin(t * 0.6 + i)) % w);
                    int py = y + (int) (h * (ay + 0.05 * Math.cos(t * 0.5 + i * 1.7)) % h);
                    double glow = 0.5 + 0.5 * Math.sin(t * 1.4 + i * 2.3);
                    g.fill(px - 2, py - 2, px + 3, py + 3, Colors.argb((int) (0x10 * glow), 0xFFE27A));
                    g.fill(px, py, px + 1, py + 1, Colors.argb(0x40 + (int) (0x90 * glow), 0xFFF2B0));
                }
            }
            case 20 -> { // sunrise bands
                int b = h / 3;
                g.fillGradient(x, y + h - b * 2, x + w, y + h - b, 0x00000000, Colors.argb(0x24, 0xFF8A3D));
                g.fillGradient(x, y + h - b, x + w, y + h, Colors.argb(0x24, 0xFF8A3D), Colors.argb(0x30, 0xFF4D6D));
                int sunY = y + h - b + (int) (Math.sin(t * 0.3) * 6);
                g.fillGradient(x + w / 2 - 36, sunY - 36, x + w / 2 + 36, sunY, Colors.argb(0x00, 0xFFD27A), Colors.argb(0x22, 0xFFD27A));
            }
            case 21 -> { // snow
                for (int i = 0; i < 60; i++) {
                    int px = hash(i * 2 + 21) % w;
                    double speed = 14 + hash(i + 80) % 26;
                    int py = (int) Math.floorMod((long) (hash(i + 100) % h + t * speed), (long) h);
                    int sway = (int) (Math.sin(t * 0.8 + i) * 5);
                    int size = (i % 5 == 0) ? 2 : 1;
                    g.fill(x + Math.floorMod(px + sway, w), y + py, x + Math.floorMod(px + sway, w) + size, y + py + size, Colors.argb(0x70, 0xFFFFFF));
                }
            }
            default -> { }
        }
    }
}
