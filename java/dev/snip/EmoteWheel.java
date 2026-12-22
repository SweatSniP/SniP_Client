package dev.snip;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Radial emote picker: hold the hotkey, move the mouse toward an emote and let go (or click). */
public class EmoteWheel extends Screen {
    private final int key;
    private final long opened = System.currentTimeMillis();
    private int hover = -1;

    public EmoteWheel(int key) {
        super(Component.literal("Emotes"));
        this.key = key;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0x44000000);
    }

    private int pick(double mx, double my) {
        double dx = mx - width / 2.0, dy = my - height / 2.0;
        if (Math.hypot(dx, dy) < 14) return -1;
        double ang = Math.atan2(dy, dx) + Math.PI / 2 + Math.PI / Emotes.NAMES.length;
        int n = Emotes.NAMES.length;
        double a = ((ang % (2 * Math.PI)) + 2 * Math.PI) % (2 * Math.PI);
        return (int) (a / (2 * Math.PI) * n) % n;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        SnipConfig c = SnipClient.config;
        Minecraft mc = Minecraft.getInstance();
        int n = Emotes.NAMES.length;
        int cx = width / 2, cy = height / 2;
        int rad = Math.min(78, Math.min(width, height) / 2 - 24);
        hover = pick(mx, my);
        int acc = c.accentRgb() & 0xFFFFFF;

        for (int i = 0; i < n; i++) {
            double ang = -Math.PI / 2 + i * 2 * Math.PI / n;
            int bx = cx + (int) Math.round(Math.cos(ang) * rad) - 32, by = cy + (int) Math.round(Math.sin(ang) * rad) - 11;
            boolean on = i == hover;
            Shapes.rect(g, bx, by, 64, 22, c.radiusCtl, c.cornerStyle, c.cornerMask, on ? 0xCC000000 | acc : 0xCC1A1C28);
            Shapes.outline(g, bx, by, 64, 22, c.radiusCtl, c.cornerStyle, c.cornerMask, 1, 0xAA000000 | acc);
            g.drawCenteredString(font, Component.literal(L.t(Emotes.NAMES[i])), bx + 32, by + 7, 0xFFFFFFFF);
        }
        g.drawCenteredString(font, Component.literal(L.t(hover >= 0 ? Emotes.NAMES[hover] : "Emotes")), cx, cy - 4, 0xFFFFFFFF);

        // released the key: do it
        boolean down = key >= 0 && InputConstants.isKeyDown(mc.getWindow(), key);
        if (!down && System.currentTimeMillis() - opened > 250) choose(hover);
    }

    private void choose(int i) {
        Minecraft mc = Minecraft.getInstance();
        onClose();
        if (i >= 0) Emotes.start(mc, i);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        choose(pick(event.x(), event.y()));
        return true;
    }
}
