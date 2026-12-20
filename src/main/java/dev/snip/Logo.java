package dev.snip;

import net.minecraft.client.gui.GuiGraphics;

import java.util.HashMap;
import java.util.Map;

/** The SniP pixel-font logo. Each letter is a 5x7 bitmap drawn with filled squares. */
public final class Logo {
    private Logo() {}

    private static final Map<Character, String[]> G = new HashMap<>();

    static {
        G.put('S', new String[]{".####", "#....", "#....", ".###.", "....#", "....#", "####."});
        G.put('N', new String[]{"#...#", "##..#", "##..#", "#.#.#", "#..##", "#..##", "#...#"});
        G.put('I', new String[]{"#####", "..#..", "..#..", "..#..", "..#..", "..#..", "#####"});
        G.put('P', new String[]{"####.", "#...#", "#...#", "####.", "#....", "#....", "#...."});
        G.put('C', new String[]{".####", "#....", "#....", "#....", "#....", "#....", ".####"});
        G.put('L', new String[]{"#....", "#....", "#....", "#....", "#....", "#....", "#####"});
        G.put('E', new String[]{"#####", "#....", "#....", "####.", "#....", "#....", "#####"});
        G.put('T', new String[]{"#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."});
    }

    public static int width(String text, int scale) {
        return text.length() * 6 * scale - scale;
    }

    public static int height(int scale) {
        return 7 * scale;
    }

    /**
     * style 0 = pixel with drop shadow, 1 = neon glow, 2 = rainbow letters.
     * c1 is the colour at the top of the letters, c2 at the bottom (plain RRGGBB).
     */
    public static void draw(GuiGraphics g, String text, int x, int y, int scale, int c1, int c2, int style, long ms) {
        for (int li = 0; li < text.length(); li++) {
            String[] glyph = G.get(Character.toUpperCase(text.charAt(li)));
            if (glyph == null) continue;
            int gx = x + li * 6 * scale;

            int top = c1, bottom = c2;
            if (style == 2) {
                top = Colors.rainbow(ms, 5, li * 0.12f);
                bottom = Colors.lerp(top, 0x000000, 0.35f);
            }

            for (int row = 0; row < 7; row++) {
                int rowColor = 0xFF000000 | Colors.lerp(top, bottom, row / 6f);
                for (int col = 0; col < 5; col++) {
                    if (glyph[row].charAt(col) != '#') continue;
                    int px = gx + col * scale, py = y + row * scale;
                    if (style == 1) {
                        int glow = Colors.argb(0x16, top);
                        g.fill(px - scale, py - scale, px + 2 * scale, py + 2 * scale, glow);
                        g.fill(px - scale / 2, py - scale / 2, px + scale + scale / 2, py + scale + scale / 2, Colors.argb(0x22, top));
                    } else {
                        g.fill(px + scale / 2 + 1, py + scale / 2 + 1, px + scale + scale / 2 + 1, py + scale + scale / 2 + 1, 0x99000000);
                    }
                    g.fill(px, py, px + scale, py + scale, rowColor);
                }
            }
        }
    }
}
