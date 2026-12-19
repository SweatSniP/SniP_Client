package dev.snip;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;

/**
 * One tabbed window. Everything is drawn by hand; the clickable areas are invisible vanilla buttons
 * (alpha 0) sitting on top of the drawn controls, so no mouse-event APIs are needed.
 */
public class SnipScreen extends Screen {
    private static final String[] TABS = {"Finders", "ESP", "Tracers", "Visuals", "Settings", "About"};
    private static final int[] ACCENTS = {0xFFE63946, 0xFFFF8C1A, 0xFF2EC4B6, 0xFF8E5CF7, 0xFF3DDC84, 0xFF4EA8FF};
    private static final String[] ACCENT_NAMES = {"Red", "Orange", "Teal", "Purple", "Green", "Blue"};

    private static final int ROWH = 20;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int DIM = 0xFF8A8FA3;

    private static int tab = 0;

    private int winX, winY, winW, winH, cx0, cw, top;
    private final List<Object> rows = new ArrayList<>();
    private String hoverTip = "";

    record Toggle(String label, String tip, BooleanSupplier get, Runnable press, int x, int w, int row) {}
    record Step(String label, String tip, IntSupplier get, IntConsumer set, int min, int max, int step,
                IntFunction<String> fmt, int row) {}
    record FinderRow(Finder f, int row) {}
    record Action(String label, String tip, Runnable run, int row) {}

    public SnipScreen() {
        super(Component.literal("SniP Client"));
    }

    private int rowY(int row) {
        return top + row * ROWH;
    }

    // ---------- layout / widgets ----------

    @Override
    protected void init() {
        winW = Math.min(440, width - 8);
        winH = Math.min(250, height - 8);
        winX = (width - winW) / 2;
        winY = (height - winH) / 2;
        cx0 = winX + 110;
        cw = winW - 110 - 12;
        top = winY + 46;

        buildRows();

        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            hit(winX + 8, winY + 44 + i * 22, 92, 20, () -> {
                tab = idx;
                rebuildWidgets();
            });
        }
        hit(winX + winW - 22, winY + 6, 16, 16, this::onClose);

        int rx = cx0 + cw;
        for (Object o : rows) {
            if (o instanceof Toggle t) {
                hit(cx0 + t.x(), rowY(t.row()), t.w(), ROWH - 2, t.press());
            } else if (o instanceof Action a) {
                hit(cx0, rowY(a.row()), cw, ROWH - 2, a.run());
            } else if (o instanceof Step s) {
                int y = rowY(s.row());
                hit(rx - 104, y, 18, ROWH - 2, () -> bump(s, -1));
                hit(rx - 26, y, 18, ROWH - 2, () -> bump(s, 1));
            } else if (o instanceof FinderRow fr) {
                int y = rowY(fr.row());
                Finder f = fr.f();
                hit(cx0, y, 142, ROWH - 2, () -> f.enabled = !f.enabled);
                hit(cx0 + 146, y, 18, ROWH - 2, () -> f.tracer = !f.tracer);
                hit(cx0 + 170, y, 16, ROWH - 2, () -> bumpThreshold(f, -1));
                hit(cx0 + 222, y, 16, ROWH - 2, () -> bumpThreshold(f, 1));
            }
        }
    }

    private void hit(int x, int y, int w, int h, Runnable action) {
        Button b = Button.builder(Component.empty(), btn -> action.run()).bounds(x, y, w, h).build();
        b.setAlpha(0f);
        addRenderableWidget(b);
    }

    private static void bump(Step s, int dir) {
        int v = s.get().getAsInt() + dir * s.step();
        v = Math.max(s.min(), Math.min(s.max(), v));
        s.set().accept(v);
    }

    private static void bumpThreshold(Finder f, int dir) {
        int size = (dir > 0 ? f.threshold >= 20 : f.threshold > 20) ? 5 : 1;
        f.threshold = Math.max(1, Math.min(500, f.threshold + dir * size));
        f.refresh();
    }

    private void buildRows() {
        rows.clear();
        SnipConfig c = SnipClient.config;

        switch (tab) {
            case 0 -> {
                int r = 0;
                for (Finder f : Finders.ALL) rows.add(new FinderRow(f, r++));
            }
            case 1 -> {
                rows.add(new Toggle("ESP (block outlines)", "Outlines storage, spawners, beds and more, exactly, through walls.",
                    () -> c.espEnabled, () -> c.espEnabled = !c.espEnabled, 0, cw, 0));
                rows.add(new Step("ESP range (blocks)", "How far away blocks are outlined.",
                    () -> c.espRange, v -> c.espRange = v, 32, 256, 16, v -> String.valueOf(v), 1));
                Esp.Cat[] cats = Esp.Cat.values();
                for (int i = 0; i < cats.length; i++) {
                    Esp.Cat cat = cats[i];
                    int col = i % 2;
                    rows.add(new Toggle(cat.label, "Show " + cat.label.toLowerCase() + " in ESP.",
                        () -> c.espOn(cat), () -> c.toggleEsp(cat), col * (cw / 2), cw / 2 - 2, 2 + i / 2));
                }
            }
            case 2 -> {
                rows.add(new Toggle("Tracer lines", "Half-transparent lines from you to the nearest finds.",
                    () -> c.tracers, () -> c.tracers = !c.tracers, 0, cw, 0));
                rows.add(new Step("Max lines", "How many of the nearest finds get a line.",
                    () -> c.tracerCount, v -> c.tracerCount = v, 1, 10, 1, v -> String.valueOf(v), 1));
                rows.add(new Step("Opacity", "How see-through the lines are.",
                    () -> c.tracerAlpha, v -> c.tracerAlpha = v, 10, 100, 10, v -> v + "%", 2));
                rows.add(new Step("Width", "Line thickness.",
                    () -> c.tracerWidth, v -> c.tracerWidth = v, 1, 5, 1, v -> String.valueOf(v), 3));
            }
            case 3 -> {
                rows.add(new Toggle("Finder boxes", "Draw colored boxes around flagged chunks.",
                    () -> c.showBoxes, () -> c.showBoxes = !c.showBoxes, 0, cw, 0));
                rows.add(new Step("Box opacity", "How strong the box fill is.",
                    () -> c.boxAlpha, v -> c.boxAlpha = v, 5, 80, 5, v -> v + "%", 1));
                rows.add(new Toggle("HUD nearest-find line", "Show the closest find at the top-left of your screen.",
                    () -> c.hud, () -> c.hud = !c.hud, 0, cw, 2));
                rows.add(new Step("Accent color", "Color of this window.",
                    () -> c.accent, v -> c.accent = v, 0, ACCENTS.length - 1, 1, v -> ACCENT_NAMES[v], 3));
            }
            case 4 -> {
                rows.add(new Toggle("Chat alerts", "Send coordinates to chat when something is found.",
                    () -> c.chatAlerts, () -> c.chatAlerts = !c.chatAlerts, 0, cw, 0));
                rows.add(new Step("Scan range (chunks)", "Capped by your render distance.",
                    () -> c.range, v -> c.range = v, 4, 32, 2, v -> String.valueOf(v), 1));
                rows.add(new Step("Scan speed (ms/tick)", "Higher scans faster but costs FPS. Shared by all finders.",
                    () -> c.budgetMs, v -> c.budgetMs = v, 1, 8, 1, v -> v + " ms", 2));
                rows.add(new Action("Clear all finds", "Forget everything found so far and rescan.",
                    () -> {
                        Finders.ALL.forEach(Finder::clear);
                        Esp.clear();
                    }, 4));
                rows.add(new Action("Reset all settings", "Back to defaults, all finders off.",
                    () -> {
                        c.reset();
                        Finders.resetAll();
                        rebuildWidgets();
                    }, 5));
            }
            default -> {}
        }
    }

    // ---------- drawing ----------

    private static int a(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private static boolean in(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static void round(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 1, y, x + w - 1, y + h, color);
        g.fill(x, y + 1, x + w, y + h - 1, color);
    }

    private static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    private static void switchAt(GuiGraphics g, int x, int y, boolean on, int accent) {
        round(g, x, y, 24, 12, on ? accent : 0xFF3A3D4A);
        round(g, on ? x + 13 : x + 1, y + 1, 10, 10, WHITE);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        SnipConfig c = SnipClient.config;
        int accent = ACCENTS[Math.floorMod(c.accent, ACCENTS.length)];
        hoverTip = "";

        // window
        g.fill(winX - 1, winY - 1, winX + winW + 1, winY + winH + 1, 0x77000000);
        g.fillGradient(winX, winY, winX + winW, winY + winH, 0xF4141626, 0xF40A0B12);
        g.fillGradient(winX, winY, winX + winW, winY + 34, a(accent, 0x66), 0x00000000);
        outline(g, winX, winY, winW, winH, a(accent, 0xAA));
        g.fill(winX, winY + 34, winX + 104, winY + winH, 0x33000000);
        g.fill(winX + 104, winY + 34, winX + 105, winY + winH, a(accent, 0x44));

        // header
        g.drawString(font, "\u00a7lSniP Client", winX + 12, winY + 12, accent);
        g.drawString(font, "1.21.11", winX + 12 + font.width("SniP Client") + 12, winY + 12, DIM);
        boolean closeHover = in(mx, my, winX + winW - 22, winY + 6, 16, 16);
        g.drawCenteredString(font, Component.literal("x"), winX + winW - 14, winY + 11, closeHover ? 0xFFFF5555 : DIM);

        // sidebar
        for (int i = 0; i < TABS.length; i++) {
            int y = winY + 44 + i * 22;
            boolean sel = i == tab;
            if (sel) {
                round(g, winX + 8, y, 92, 20, a(accent, 0x44));
                g.fill(winX + 8, y + 3, winX + 11, y + 17, accent);
            } else if (in(mx, my, winX + 8, y, 92, 20)) {
                round(g, winX + 8, y, 92, 20, 0x18FFFFFF);
            }
            g.drawString(font, TABS[i], winX + 18, y + 6, sel ? WHITE : 0xFFB0B4C4);
        }

        if (tab == 0) {
            g.drawString(font, "Finder", cx0 + 36, winY + 36, DIM);
            g.drawString(font, "Line", cx0 + 146, winY + 36, DIM);
            g.drawString(font, "Threshold", cx0 + 170, winY + 36, DIM);
            g.drawString(font, "Found", cx0 + 244, winY + 36, DIM);
        }

        int rx = cx0 + cw;
        for (Object o : rows) {
            if (o instanceof Toggle t) {
                int x = cx0 + t.x(), y = rowY(t.row());
                boolean hov = in(mx, my, x, y, t.w(), ROWH - 2);
                round(g, x, y, t.w(), ROWH - 2, hov ? 0x2AFFFFFF : 0x16FFFFFF);
                boolean on = t.get().getAsBoolean();
                switchAt(g, x + 6, y + 3, on, accent);
                g.drawString(font, t.label(), x + 36, y + 5, on ? WHITE : 0xFFB0B4C4);
                if (hov) hoverTip = t.tip();
            } else if (o instanceof Action ac) {
                int y = rowY(ac.row());
                boolean hov = in(mx, my, cx0, y, cw, ROWH - 2);
                round(g, cx0, y, cw, ROWH - 2, a(accent, hov ? 0x77 : 0x44));
                g.drawCenteredString(font, Component.literal(ac.label()), cx0 + cw / 2, y + 5, WHITE);
                if (hov) hoverTip = ac.tip();
            } else if (o instanceof Step s) {
                int y = rowY(s.row());
                boolean hov = in(mx, my, cx0, y, cw, ROWH - 2);
                round(g, cx0, y, cw, ROWH - 2, hov ? 0x2AFFFFFF : 0x16FFFFFF);
                g.drawString(font, s.label(), cx0 + 8, y + 5, WHITE);
                drawStepper(g, mx, my, rx - 104, rx - 26, rx - 57, y, s.fmt().apply(s.get().getAsInt()), accent);
                if (hov) hoverTip = s.tip();
            } else if (o instanceof FinderRow fr) {
                drawFinderRow(g, mx, my, fr.f(), rowY(fr.row()), accent);
            }
        }

        if (tab == 5) {
            String[] lines = {
                "\u00a7lSniP Client 1.1.0",
                "For Minecraft 1.21.11 (Fabric).",
                "",
                "Right Shift opens this window (rebind it in Controls).",
                "Finders scan chunks your game has already loaded,",
                "nearest first, and highlight the ones that score",
                "at or above their threshold.",
                "Lower threshold = more results and more false positives.",
                "",
                "Commands: /snip list, /snip clear",
                "Use it only where client mods are allowed."
            };
            for (int i = 0; i < lines.length; i++) {
                g.drawString(font, lines[i], cx0 + 4, top + i * 12, i == 0 ? accent : 0xFFC8CBD8);
            }
        }

        // footer
        g.drawString(font, hoverTip.isEmpty() ? "Hover a setting for details." : hoverTip, winX + 112, winY + winH - 13, DIM);
    }

    private void drawStepper(GuiGraphics g, int mx, int my, int leftX, int rightX, int centerX, int y, String text, int accent) {
        boolean hl = in(mx, my, leftX, y, 18, ROWH - 2);
        boolean hr = in(mx, my, rightX, y, 18, ROWH - 2);
        round(g, leftX, y + 1, 18, ROWH - 4, hl ? a(accent, 0x88) : 0x22FFFFFF);
        round(g, rightX, y + 1, 18, ROWH - 4, hr ? a(accent, 0x88) : 0x22FFFFFF);
        g.drawCenteredString(font, Component.literal("<"), leftX + 9, y + 5, WHITE);
        g.drawCenteredString(font, Component.literal(">"), rightX + 9, y + 5, WHITE);
        g.drawCenteredString(font, Component.literal(text), centerX, y + 5, WHITE);
    }

    private void drawFinderRow(GuiGraphics g, int mx, int my, Finder f, int y, int accent) {
        int x = cx0;
        int h = ROWH - 2;
        boolean hov = in(mx, my, x, y, cw, h);
        round(g, x, y, cw, h, hov ? 0x2AFFFFFF : 0x16FFFFFF);
        g.fill(x, y + 2, x + 2, y + h - 2, 0xFF000000 | (f.r << 16) | (f.g << 8) | f.b);

        switchAt(g, x + 6, y + 3, f.enabled, accent);
        g.drawString(font, f.title, x + 36, y + 5, f.enabled ? WHITE : 0xFFB0B4C4);

        round(g, x + 146, y + 2, 18, h - 4, f.tracer ? a(accent, 0xCC) : 0x22FFFFFF);
        g.drawCenteredString(font, Component.literal("T"), x + 155, y + 5, f.tracer ? WHITE : DIM);

        boolean hl = in(mx, my, x + 170, y, 16, h);
        boolean hr = in(mx, my, x + 222, y, 16, h);
        round(g, x + 170, y + 1, 16, h - 2, hl ? a(accent, 0x88) : 0x22FFFFFF);
        round(g, x + 222, y + 1, 16, h - 2, hr ? a(accent, 0x88) : 0x22FFFFFF);
        g.drawCenteredString(font, Component.literal("<"), x + 178, y + 5, WHITE);
        g.drawCenteredString(font, Component.literal(">"), x + 230, y + 5, WHITE);
        g.drawCenteredString(font, Component.literal(String.valueOf(f.threshold)), x + 204, y + 5, WHITE);

        g.drawString(font, String.valueOf(f.found()), x + 246, y + 5, f.found() > 0 ? 0xFF55FF55 : DIM);

        if (in(mx, my, x + 146, y, 18, h)) hoverTip = "Toggle the tracer line for " + f.title + ".";
        else if (hov) hoverTip = f.description;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        SnipClient.config.save();
    }
}
