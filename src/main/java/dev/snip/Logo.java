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

    private static int font() {
        SnipConfig c = SnipClient.config;
        return c == null ? 0 : Math.floorMod(c.logoFont, 3);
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

    private static int rowColor(int style, int row, int c1, int c2, int letter, long ms) {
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
                    int fill = 0xFF000000 | rowColor(style, row, c1, c2, li, ms);
                    for (int col = 0; col < 6; col++) {
                        if (glyph[row].charAt(col) != '#') continue;
                        int px = gx + shear + col * pw;
                        int py = y + row * scale;

                        if (pass == 0) {
                            if (style == 1) {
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
                            g.fill(px, py, px + pw, py + scale, col2);
                        }
                    }
                }
            }
        }
    }
}
