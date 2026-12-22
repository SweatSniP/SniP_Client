package dev.snip;

import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/** Menu effects: click ripples and a soft glow that follows the mouse over buttons. */
public final class Fx {
    private Fx() {}

    private record Ripple(int x, int y, long t0) {}

    private static final List<Ripple> RIPPLES = new ArrayList<>();
    private static final long LIFE = 520;

    public static void click(int x, int y) {
        SnipConfig c = SnipClient.config;
        if (c == null || !c.fxRipple) return;
        if (RIPPLES.size() > 5) RIPPLES.remove(0);
        RIPPLES.add(new Ripple(x, y, System.currentTimeMillis()));
    }

    public static void drawRipples(GuiGraphics g, long now, int accent) {
        if (RIPPLES.isEmpty()) return;
        RIPPLES.removeIf(r -> now - r.t0() > LIFE);
        for (Ripple r : RIPPLES) {
            double t = (now - r.t0()) / (double) LIFE;
            double ease = 1 - (1 - t) * (1 - t);
            int a = (int) (190 * (1 - t));
            if (a < 6) continue;
            Shapes.ring(g, r.x(), r.y(), 3 + ease * 26, 2, (a << 24) | (accent & 0xFFFFFF));
        }
    }

    /** Soft light spot centred under the mouse, clipped to the button rectangle. */
    public static void glow(GuiGraphics g, int x, int y, int w, int h, int mx, int my, int size, int accent) {
        int col = accent & 0xFFFFFF;
        g.enableScissor(x, y, x + w, y + h);
        int[] rad = {size, size * 2 / 3, size / 3};
        for (int k = 0; k < rad.length; k++) {
            int r = rad[k];
            if (r < 2) continue;
            int alpha = k == 0 ? 0x16 : (k == 1 ? 0x1C : 0x26);
            int top = Math.max(y, my - r), bot = Math.min(y + h, my + r);
            for (int row = top; row < bot; row++) {
                double dy = row + 0.5 - my;
                int half = (int) Math.sqrt(Math.max(0, r * r - dy * dy));
                g.fill(mx - half, row, mx + half, row + 1, (alpha << 24) | col);
            }
        }
        g.disableScissor();
    }
}
