package dev.snip;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Drag HUD items where you want them. Turn items on in the panel, then drag them on the screen.
 * Open it from the HUD tab in the SniP window or with its hotkey.
 */
public class HudEditor extends Screen {
    private record Btn(int x, int y, int w, int h, Runnable action) {}

    private final List<Btn> btns = new ArrayList<>();
    private String selected = "fps";
    private String dragging;
    private int dragDX, dragDY;
    private static final int RH = 14;
    private int page;
    private static final int PER_PAGE = 8;

    public HudEditor() {
        super(Component.literal("SniP HUD Editor"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0x55000000);
    }

    private boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void btn(GuiGraphics g, int mx, int my, String label, int x, int y, int w, boolean on, Runnable r) {
        SnipConfig c = SnipClient.config;
        boolean over = in(mx, my, x, y, w, RH);
        int acc = c.accentRgb();
        Shapes.rect(g, x, y, w, RH, c.radiusCtl, c.cornerStyle, c.cornerMask,
            on ? (acc & 0xFFFFFF) | 0x99000000 : (over ? 0xCC3A3D4A : 0xCC262833));
        String shown;
        if (label.endsWith(" ON")) shown = L.t(label.substring(0, label.length() - 3)) + " " + L.t("ON");
        else if (label.endsWith(" OFF")) shown = L.t(label.substring(0, label.length() - 4)) + " " + L.t("OFF");
        else shown = L.t(label);
        g.drawCenteredString(font, Component.literal(shown), x + w / 2, y + 3, 0xFFFFFFFF);
        btns.add(new Btn(x, y, w, RH, r));
    }

    private void panelBox(GuiGraphics g, int x, int y, int w, int h) {
        SnipConfig c = SnipClient.config;
        Shapes.rect(g, x, y, w, h, c.radiusWin / 2, c.cornerStyle, c.cornerMask, 0xDD141624);
        Shapes.outline(g, x, y, w, h, c.radiusWin / 2, c.cornerStyle, c.cornerMask, 1, (c.accentRgb() & 0xFFFFFF) | 0xAA000000);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        SnipConfig c = SnipClient.config;
        Minecraft mc = Minecraft.getInstance();
        btns.clear();
        Hud.editing = true;

        // widgets exactly as they will look in game
        for (String id : Hud.IDS) {
            SnipConfig.Widget w = Hud.widget(c, id);
            if (!w.on) continue;
            Hud.drawWidget(g, mc, w, id);
            if (id.equals(selected)) {
                int[] sz = Hud.size(mc, w, id);
                g.fill(w.x - 2, w.y - 2, w.x + sz[0] + 2, w.y - 1, 0xFFFFFFFF);
                g.fill(w.x - 2, w.y + sz[1] + 1, w.x + sz[0] + 2, w.y + sz[1] + 2, 0xFFFFFFFF);
                g.fill(w.x - 2, w.y - 2, w.x - 1, w.y + sz[1] + 2, 0xFFFFFFFF);
                g.fill(w.x + sz[0] + 1, w.y - 2, w.x + sz[0] + 2, w.y + sz[1] + 2, 0xFFFFFFFF);
            }
        }
        if (c.mmOn) {
            Hud.drawMinimap(g, mc, c, true);
            int x = Hud.mapX(g, c);
            if (selected.equals("map")) {
                g.fill(x - 2, c.mmY - 2, x + c.mmSize + 2, c.mmY - 1, 0xFFFFFFFF);
                g.fill(x - 2, c.mmY + c.mmSize + 1, x + c.mmSize + 2, c.mmY + c.mmSize + 2, 0xFFFFFFFF);
                g.fill(x - 2, c.mmY - 2, x - 1, c.mmY + c.mmSize + 2, 0xFFFFFFFF);
                g.fill(x + c.mmSize + 1, c.mmY - 2, x + c.mmSize + 2, c.mmY + c.mmSize + 2, 0xFFFFFFFF);
            }
        }

        // control panel, bottom centre so it never covers the default widget spots
        int pw = 330, ph = 188;
        int px = Math.max(4, (width - pw) / 2), py = Math.max(4, height - ph - 8);
        panelBox(g, px, py, pw, ph);
        g.drawString(font, L.t("HUD Editor  -  turn items on, then drag them on screen"), px + 8, py + 6, 0xFFFFFFFF, true);

        int colW = 100;
        int x0 = px + 8, y0 = py + 20;
        btn(g, mx, my, "HUD: " + (c.hudMaster ? "ON" : "OFF"), x0, y0, colW, c.hudMaster, () -> c.hudMaster = !c.hudMaster);
        int pages = (Hud.IDS.length + PER_PAGE - 1) / PER_PAGE;
        page = Math.max(0, Math.min(pages - 1, page));
        for (int n = 0; n < PER_PAGE; n++) {
            int i = page * PER_PAGE + n;
            if (i >= Hud.IDS.length) break;
            final String id = Hud.IDS[i];
            SnipConfig.Widget w = Hud.widget(c, id);
            int by = y0 + (n + 1) * (RH + 1);
            String full = L.t(Hud.NAMES[i]);
            String nm = full.length() > 17 ? full.substring(0, 16) + "." : full;
            btn(g, mx, my, nm + (w.on ? " *" : ""), x0, by, colW, w.on, () -> {
                w.on = !w.on;
                selected = id;
            });
        }
        int ny = y0 + (PER_PAGE + 1) * (RH + 1);
        btn(g, mx, my, "<", x0, ny, 24, false, () -> page = Math.max(0, page - 1));
        g.drawCenteredString(font, Component.literal((page + 1) + "/" + pages), x0 + colW / 2, ny + 3, 0xFFFFFFFF);
        btn(g, mx, my, ">", x0 + colW - 24, ny, 24, false, () -> page = Math.min(pages - 1, page + 1));

        // selected item
        int x1 = x0 + colW + 8;
        SnipConfig.Widget sw = Hud.widget(c, selected.equals("map") ? "fps" : selected);
        g.drawString(font, L.t("Selected") + ": " + L.t(selected.equals("map") ? "Minimap" : Hud.NAMES[indexOf(selected)]), x1, y0 + 2, 0xFFFFFFFF, true);
        if (!selected.equals("map")) {
            btn(g, mx, my, "Scale -", x1, y0 + 16, 50, false, () -> sw.scale = Math.max(50, sw.scale - 10));
            btn(g, mx, my, "Scale +", x1 + 54, y0 + 16, 50, false, () -> sw.scale = Math.min(300, sw.scale + 10));
            g.drawString(font, sw.scale + "%", x1 + 108, y0 + 19, 0xFFAAAAAA, false);
            btn(g, mx, my, "Color", x1, y0 + 32, 50, false, () -> {
                int idx = 0;
                for (int k = 0; k < Hud.COLORS.length; k++) {
                    if (Hud.COLORS[k] == sw.color) idx = k;
                }
                sw.color = Hud.COLORS[(idx + 1) % Hud.COLORS.length];
            });
            g.fill(x1 + 54, y0 + 32, x1 + 68, y0 + 32 + RH, 0xFF000000 | sw.color);
            btn(g, mx, my, "Shadow " + (sw.shadow ? "ON" : "OFF"), x1, y0 + 48, 104, sw.shadow, () -> sw.shadow = !sw.shadow);
            btn(g, mx, my, "Backdrop " + (sw.bg ? "ON" : "OFF"), x1, y0 + 64, 104, sw.bg, () -> sw.bg = !sw.bg);
        } else {
            g.drawString(font, L.t("Drag the map to move it."), x1, y0 + 20, 0xFFAAAAAA, false);
        }

        // minimap controls
        int x2 = x1 + 116;
        btn(g, mx, my, "Minimap " + (c.mmOn ? "ON" : "OFF"), x2, y0, 90, c.mmOn, () -> {
            c.mmOn = !c.mmOn;
            selected = "map";
        });
        btn(g, mx, my, "Size -", x2, y0 + 16, 44, false, () -> c.mmSize = Math.max(48, c.mmSize - 8));
        btn(g, mx, my, "Size +", x2 + 46, y0 + 16, 44, false, () -> c.mmSize = Math.min(300, c.mmSize + 8));
        btn(g, mx, my, "Zoom " + c.mmLevel, x2, y0 + 32, 44, false, () -> c.mmLevel = c.mmLevel % Minimap.LEVELS + 1);
        btn(g, mx, my, c.mmShape == 0 ? "Square" : "Circle", x2 + 46, y0 + 32, 44, false, () -> c.mmShape = 1 - c.mmShape);
        btn(g, mx, my, "Border", x2, y0 + 48, 44, c.mmBorder, () -> c.mmBorder = !c.mmBorder);
        btn(g, mx, my, "Opac " + c.mmAlpha, x2 + 46, y0 + 48, 44, false, () -> c.mmAlpha = c.mmAlpha >= 100 ? 30 : c.mmAlpha + 10);
        btn(g, mx, my, "Finds", x2, y0 + 64, 44, c.mmFinds, () -> c.mmFinds = !c.mmFinds);
        btn(g, mx, my, "Players", x2 + 46, y0 + 64, 44, c.mmPlayers, () -> c.mmPlayers = !c.mmPlayers);

        btn(g, mx, my, "Death HUD", x1, y0 + 84, 104, c.deathHud, () -> c.deathHud = !c.deathHud);
        btn(g, mx, my, "Done", px + pw - 58, py + ph - 20, 50, false, this::onClose);
    }

    private static int indexOf(String id) {
        for (int i = 0; i < Hud.IDS.length; i++) {
            if (Hud.IDS[i].equals(id)) return i;
        }
        return 0;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (event.button() == 0) {
            for (int i = btns.size() - 1; i >= 0; i--) {
                Btn b = btns.get(i);
                if (in(mx, my, b.x(), b.y(), b.w(), b.h())) {
                    b.action().run();
                    SnipClient.config.save();
                    return true;
                }
            }
            SnipConfig c = SnipClient.config;
            Minecraft mc = Minecraft.getInstance();
            if (c.mmOn) {
                int x = c.mmX < 0 ? width - c.mmSize - 4 : c.mmX;
                if (in(mx, my, x, c.mmY, c.mmSize, c.mmSize)) {
                    selected = "map";
                    dragging = "map";
                    dragDX = (int) mx - x;
                    dragDY = (int) my - c.mmY;
                    return true;
                }
            }
            for (int i = Hud.IDS.length - 1; i >= 0; i--) {
                String id = Hud.IDS[i];
                SnipConfig.Widget w = Hud.widget(c, id);
                if (!w.on) continue;
                int[] sz = Hud.size(mc, w, id);
                if (in(mx, my, w.x - 2, w.y - 2, sz[0] + 4, sz[1] + 4)) {
                    selected = id;
                    dragging = id;
                    dragDX = (int) mx - w.x;
                    dragDY = (int) my - w.y;
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragging != null) {
            SnipConfig c = SnipClient.config;
            int nx = (int) event.x() - dragDX, ny = (int) event.y() - dragDY;
            if (dragging.equals("map")) {
                c.mmX = Math.max(0, Math.min(width - c.mmSize, nx));
                c.mmY = Math.max(0, Math.min(height - c.mmSize, ny));
            } else {
                SnipConfig.Widget w = Hud.widget(c, dragging);
                w.x = Math.max(0, Math.min(width - 10, nx));
                w.y = Math.max(0, Math.min(height - 10, ny));
            }
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging != null) {
            dragging = null;
            SnipClient.config.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        Hud.editing = false;
        SnipClient.config.save();
        super.onClose();
    }
}
