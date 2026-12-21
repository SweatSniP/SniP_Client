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

    public static int width(String text, int scale) {
        return text.length() * 7 * scale - scale;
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
            case 1:
                return Colors.lerp(c1, c2, t * 0.6f);
            default: { // italic: gradient with a shine on the top rows
                int base = Colors.lerp(c1, c2, t);
                return row < 2 ? Colors.lerp(base, 0xFFFFFF, 0.25f) : base;
            }
        }
    }

    /**
     * style 0 = italic with outline and shadow, 1 = neon glow, 2 = rainbow, 3 = chrome.
     * c1 is the colour at the top of the letters, c2 at the bottom (plain RRGGBB).
     */
    public static void draw(GuiGraphics g, String text, int x, int y, int scale, int c1, int c2, int style, long ms) {
        for (int pass = 0; pass < 2; pass++) {
            for (int li = 0; li < text.length(); li++) {
                String[] glyph = G.get(Character.toUpperCase(text.charAt(li)));
                if (glyph == null) continue;
                int gx = x + li * 7 * scale;

                for (int row = 0; row < 9; row++) {
                    int shear = (8 - row) * scale / 4;
                    int fill = 0xFF000000 | rowColor(style, row, c1, c2, li, ms);
                    for (int col = 0; col < 6; col++) {
                        if (glyph[row].charAt(col) != '#') continue;
                        int px = gx + shear + col * scale;
                        int py = y + row * scale;

                        if (pass == 0) {
                            if (style == 1) {
                                g.fill(px - scale, py - scale, px + 2 * scale, py + 2 * scale, Colors.argb(0x14, c1));
                                g.fill(px - scale / 2, py - scale / 2, px + scale + scale / 2, py + scale + scale / 2, Colors.argb(0x26, c1));
                            } else {
                                g.fill(px + 1, py + 1, px + scale + 2, py + scale + 2, 0x88000000);
                                g.fill(px - 1, py - 1, px + scale + 1, py + scale + 1, 0xDD000000);
                            }
                        } else {
                            g.fill(px, py, px + scale, py + scale, fill);
                        }
                    }
                }
            }
        }
    }
}
