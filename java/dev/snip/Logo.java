package dev.snip;

import net.minecraft.client.gui.GuiGraphics;

import java.util.HashMap;
import java.util.Map;

/**
 * The SniP logo font: a bold 6x9 pixel typeface with a forward slant, an outline and a shine.
 * Every letter is a bitmap drawn with filled squares.
 */
public final class Logo {
    private Logo() {}

    private static final Map<Character, String[]> G = new HashMap<>();

    static {
        G.put('S', new String[]{".#####", "##..##", "##....", "###...", ".####.", "...###", "....##", "##..##", "#####."});
        G.put('N', new String[]{"##..##", "###.##", "###.##", "######", "##.###", "##.###", "##..##", "##..##", "##..##"});
        G.put('I', new String[]{"######", "######", "..##..", "..##..", "..##..", "..##..", "..##..", "######", "######"});
        G.put('P', new String[]{"#####.", "##..##", "##..##", "##..##", "#####.", "##....", "##....", "##....", "##...."});
        G.put('C', new String[]{".#####", "##..##", "##....", "##....", "##....", "##....", "##....", "##..##", ".#####"});
        G.put('L', new String[]{"##....", "##....", "##....", "##....", "##....", "##....", "##....", "######", "######"});
        G.put('E', new String[]{"######", "##....", "##....", "#####.", "#####.", "##....", "##....", "##....", "######"});
        G.put('T', new String[]{"######", "######", "..##..", "..##..", "..##..", "..##..", "..##..", "..##..", "..##.."});
    }

    public static final int FONT_COUNT = 8;
    public static final int STYLE_COUNT = 30;

    private static int font() {
        SnipConfig c = SnipClient.config;
        return c == null ? 0 : Math.floorMod(c.logoFont, FONT_COUNT);
    }

    private static int advance(int scale) {
        return font() == 2 ? 13 * scale : 7 * scale;
    }

    public static int width(String text, int scale) {
        return text.length() * advance(scale) - (font() == 2 ? 2 : 1) * scale;
    }

    public static int height(int scale) {
        return 9 * scale;
    }

    private static boolean inside(String[] glyph, int row, int col) {
        return set(glyph, row - 1, col) && set(glyph, row + 1, col) && set(glyph, row, col - 1) && set(glyph, row, col + 1);
    }

    private static boolean set(String[] glyph, int row, int col) {
        return row >= 0 && row < 9 && col >= 0 && col < 6 && glyph[row].charAt(col) == '#';
    }

    private static int rowColor(int style, int row, int col, int c1, int c2, int letter, long ms) {
        float t = row / 8f;
        switch (style) {
            case 2: {
                int top = Colors.rainbow(ms, 5, letter * 0.12f);
                return Colors.lerp(top, Colors.lerp(top, 0x000000, 0.45f), t);
            }
            case 3: { // chrome
                if (t < 0.5f) return Colors.lerp(c1, 0xFFFFFF, t * 1.6f);
                return Colors.lerp(0xE8EBF7, c2, (t - 0.5f) * 2f);
            }
            case 4: { // fire
                int hot = Colors.lerp(0xFFF2A0, 0xFF3A10, t);
                float flick = (float) Math.sin(ms / 140.0 + letter * 1.7 + row * 0.6) * 0.12f;
                return Colors.lerp(hot, flick > 0 ? 0xFFD060 : 0xC81E0A, Math.abs(flick));
            }
            case 5: return Colors.lerp(0xE8FBFF, 0x2D9CDB, t);          // ice
            case 6: return Colors.lerp(0xFFB347, 0x8E3CF0, t);          // sunset
            case 7: return Colors.lerp(0xFFE27A, 0xB8860B, t);          // gold
            case 8: return Colors.lerp(0x7CFF9B, 0x0E8F4A, t);          // toxic
            case 10: return Colors.lerp(0xFF5CE1, 0x37F0FF, t);         // vaporwave
            case 11: {                                                    // lava
                float w = (float) Math.sin(ms / 260.0 + letter * 1.3 + row * 0.9) * 0.5f + 0.5f;
                return Colors.lerp(Colors.lerp(0xFFE45C, 0xFF5A14, t), 0x9B1204, w * 0.45f);
            }
            case 12: {                                                    // ocean
                float w = (float) Math.sin(ms / 320.0 + letter * 0.8 - row * 0.7) * 0.5f + 0.5f;
                return Colors.lerp(Colors.lerp(0x9BF2FF, 0x0A5FB0, t), 0x1AD6C8, w * 0.35f);
            }
            case 13: {                                                    // aurora
                float a = (ms / 1400.0f + letter * 0.15f + t * 0.35f) % 1f;
                int top = a < 0.5f ? Colors.lerp(0x4DFFB5, 0x7A5CFF, a * 2f) : Colors.lerp(0x7A5CFF, 0x4DFFB5, (a - 0.5f) * 2f);
                return Colors.lerp(top, 0x10204A, t * 0.55f);
            }
            case 14: {                                                    // matrix
                float sweep = (float) ((ms / 90.0 + letter * 2) % 14) - 2;
                float d = Math.abs(row - sweep);
                return Colors.lerp(0x0B8F2E, 0xC8FFD2, Math.max(0f, 1f - d / 2.5f));
            }
            case 15: return ((row + letter) & 1) == 0 ? 0xFF8CCB : 0xFFF2F8;   // candy
            case 16: {                                                    // sparkle
                int baseC = Colors.lerp(0xBFD4FF, 0x6C7CFF, t);
                long h = (ms / 120 + letter * 31L + row * 17L) * 2654435761L;
                return ((h >>> 7) & 15) == 0 ? 0xFFFFFF : baseC;
            }
            case 17: {                                                    // pulse
                float p = (float) Math.sin(ms / 380.0) * 0.5f + 0.5f;
                return Colors.lerp(Colors.lerp(c1, c2, t), 0xFFFFFF, p * 0.35f);
            }
            case 18: return Colors.lerp(0x5E7BFF, 0x2A0F5C, t);         // midnight
            case 19: return Colors.lerp(0xFF4A4A, 0x5A0000, t);         // blood
            case 20: {                                                    // hologram
                float flick = (float) Math.sin(ms / 70.0 + row * 1.9 + letter) > 0.82f ? 0.6f : 0f;
                return Colors.lerp(Colors.lerp(0x7DFFFB, 0x1B7BD6, t), 0xFFFFFF, flick);
            }
            case 21: return Colors.lerp(0x7CFFC4, 0x0A7A4B, t);         // emerald
            case 22: return Colors.lerp(0xFF7A93, 0x7A0A2B, t);         // ruby
            case 23: return Colors.lerp(0xE0A8FF, 0x4B1B9B, t);         // amethyst
            case 24: return Colors.lerp(0xFFB27A, row > 5 ? 0x2FA38A : 0x8A3B12, t); // copper and patina
            case 25: return (row & 1) == 0 ? 0xFF4FD8 : 0x3FE6FF;       // retro stripes
            case 26: {                                                    // neon pulse
                float p = (float) Math.sin(ms / 300.0 + letter * 0.6) * 0.5f + 0.5f;
                return Colors.lerp(Colors.lerp(c1, 0xFFFFFF, 0.15f), c1, 1f - p * 0.6f);
            }
            case 27: {                                                    // glacier shimmer
                float pos = (float) ((ms / 40.0 + letter * -9.0 - row * 3.0) % 120) / 120f;
                float shine = Math.max(0f, 1f - Math.abs(pos - 0.5f) * 8f);
                return Colors.lerp(Colors.lerp(0xBFEFFF, 0x3E8FD9, t), 0xFFFFFF, shine * 0.8f);
            }
            case 28: {                                                    // lava lamp
                float p = (float) Math.sin(ms / 900.0 + row * 0.5 + letter) * 0.5f + 0.5f;
                return Colors.lerp(0xFF5D8F, 0xFFB347, p);
            }
            case 29: return Colors.rainbow(ms, 4, row * 0.09f + letter * 0.06f);   // rainbow wave
            case 1:
                return Colors.lerp(c1, c2, t * 0.6f);
            default: { // italic: gradient with a shine on the top rows
                int base = Colors.lerp(c1, c2, t);
                return row < 2 ? Colors.lerp(base, 0xFFFFFF, 0.25f) : base;
            }
        }
    }

    /**
     * style 0 = italic with outline and shadow, 1 = neon glow, 2 = rainbow, 3 = chrome, 4 = fire, 5 = ice,
     * 6 = sunset, 7 = gold, 8 = toxic, 9 = glitch. The font (slanted / upright / wide) comes from the config.
     * c1 is the colour at the top of the letters, c2 at the bottom (plain RRGGBB).
     */
    public static void draw(GuiGraphics g, String text, int x, int y, int scale, int c1, int c2, int style, long ms) {
        int font = font();
        int adv = advance(scale);
        int pw = font == 2 ? 2 * scale : scale;     // width of one font pixel
        for (int pass = 0; pass < 2; pass++) {
            for (int li = 0; li < text.length(); li++) {
                String[] glyph = G.get(Character.toUpperCase(text.charAt(li)));
                if (glyph == null) continue;
                int gx = x + li * adv;

                for (int row = 0; row < 9; row++) {
                    int shear = font == 0 ? (8 - row) * scale / 4 : 0;
                    int fill = 0xFF000000 | rowColor(style, row, 0, c1, c2, li, ms);
                    for (int col = 0; col < 6; col++) {
                        if (glyph[row].charAt(col) != '#') continue;
                        if (font == 3 && inside(glyph, row, col)) continue;      // hollow: edges only
                        if (font == 6 && (row & 1) == 1) continue;                // scanlines
                        int px = gx + shear + col * pw;
                        int py = y + row * scale;

                        if (pass == 0) {
                            if (font == 4) {
                                int dark = 0xFF000000 | Colors.lerp(rowColor(style, row, col, c1, c2, li, ms), 0x000000, 0.6f);
                                for (int k = Math.max(2, scale); k >= 1; k--) g.fill(px + k, py + k, px + pw + k, py + scale + k, dark);
                            }
                            if (style == 1 || style == 26) {
                                g.fill(px - scale, py - scale, px + pw + scale, py + 2 * scale, Colors.argb(0x14, c1));
                                g.fill(px - scale / 2, py - scale / 2, px + pw + scale / 2, py + scale + scale / 2, Colors.argb(0x26, c1));
                            } else if (style == 9) {
                                int j = (int) ((ms / 90 + li * 3 + row) % 7 == 0 ? scale : 0);
                                g.fill(px - scale + j, py, px - scale + j + pw, py + scale, 0xAAFF2D55);
                                g.fill(px + scale - j, py, px + scale - j + pw, py + scale, 0xAA2DE0FF);
                                g.fill(px - 1, py - 1, px + pw + 1, py + scale + 1, 0xDD000000);
                            } else {
                                g.fill(px + 1, py + 1, px + pw + 2, py + scale + 2, 0x88000000);
                                g.fill(px - 1, py - 1, px + pw + 1, py + scale + 1, 0xDD000000);
                            }
                        } else {
                            int col2 = style == 9 ? 0xFF000000 | Colors.lerp(c1, 0xFFFFFF, 0.5f - row / 16f) : fill;
                            if (font == 5) {
                                int in = Math.max(1, scale / 4);
                                g.fill(px + in, py + in, px + pw - in, py + scale - in, col2);      // dotted
                            } else if (font == 7) {
                                g.fill(px, py, px + pw + Math.max(1, scale / 2), py + scale, col2);   // bold
                            } else {
                                g.fill(px, py, px + pw, py + scale, col2);
                            }
                        }
                    }
                }
            }
        }
    }
}
