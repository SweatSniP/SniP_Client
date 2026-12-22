package dev.snip;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * SniP's window GUI, drawn in immediate mode: every frame each control draws itself and reports whether it
 * was clicked. Clicks, drags, scrolling and key presses come from the Screen's own input events, so windows
 * can be dragged and resized. Only the two text boxes are vanilla widgets.
 */
public class SnipScreen extends Screen {
    private static final String[] TABS = {
        "Modules", "Finders", "Blocks", "ESP", "Camera", "Crosshair", "Combat", "Builder", "Visuals", "Extras", "HUD",
        "Cosmetics", "Textures", "Sounds", "Helpers", "Hotkeys", "Theme", "Presets"
    };
    private static final int T_MODULES = 0, T_FINDERS = 1, T_BLOCKS = 2, T_ESP = 3, T_CAMERA = 4, T_CROSS = 5, T_COMBAT = 6,
        T_BUILD = 7, T_VISUALS = 8, T_EXTRAS = 9, T_HUD = 10, T_COS = 11, T_TEX = 12, T_SOUNDS = 13, T_HELP = 14,
        T_HOTKEYS = 15, T_THEME = 16, T_CONFIG = 17;

    private static final int TITLE_H = 34;
    private static final int MIN_W = 420, MIN_H = 260;

    private static final String[] THEME_NAMES = {"Midnight", "Obsidian", "Ocean", "Violet", "Forest", "Crimson", "Sunset"};
    // background 1 rgb, background 2 rgb, accent rgb
    private static final int[][] THEME_DATA = {
        {18, 20, 36, 10, 11, 20, 230, 57, 70},
        {24, 24, 24, 9, 9, 9, 255, 140, 26},
        {15, 27, 43, 8, 16, 25, 46, 196, 182},
        {26, 18, 48, 13, 8, 24, 142, 92, 247},
        {16, 30, 22, 8, 16, 11, 61, 220, 132},
        {40, 12, 16, 18, 6, 9, 230, 57, 70},
        {44, 22, 40, 20, 10, 30, 255, 140, 26}
    };
    private static final int[][] PRESET_ACCENTS = {
        {230, 57, 70}, {255, 140, 26}, {46, 196, 182}, {142, 92, 247}, {61, 220, 132}, {78, 168, 255}
    };
    private static final String[] LOGO_STYLES = {"Italic", "Neon", "Rainbow", "Chrome", "Fire", "Ice", "Sunset", "Gold", "Toxic", "Glitch", "Vaporwave", "Lava", "Ocean", "Aurora", "Matrix", "Candy", "Sparkle", "Pulse", "Midnight", "Blood",
        "Hologram", "Emerald", "Ruby", "Amethyst", "Copper", "Retro", "Neon pulse", "Glacier", "Lava lamp", "Rainbow wave"};
    private static final String[] LOGO_FONTS = {"Slanted", "Upright", "Wide", "Hollow", "3D", "Dotted", "Scanline", "Bold"};
    private static final String[] ROT_NAMES = {"0", "90", "180", "270"};

    private static final int WHITE = 0xFFFFFFFF;
    private static final int LIGHT = 0xFFB8BCCB;
    private static final int DIM = 0xFF868BA0;
    private static final int RH = 22;   // control height
    private static final int RS = 26;   // row step

    private static final class Win {
        int x, y, w, h;
        boolean open, min, max;
        int sx, sy, sw, sh;   // bounds to go back to after minimise / maximise
        final int titleH;
        Win(int titleH) { this.titleH = titleH; }
    }

    private static final Win MAIN = new Win(TITLE_H);
    private static final Win SET = new Win(22);
    private static final List<Win> ORDER = new ArrayList<>(List.of(MAIN, SET)); // last = on top

    private static boolean placed;
    private static int tab = T_MODULES;
    private static Finder settingsFinder;
    private static String listening;
    private static String searchText = "";
    private static String cfgNameText = "";
    private static int blockPage, blockPages = 1;
    private static boolean selectedOnly;
    private static int cfgPage;
    private static List<String> cfgList = List.of();
    private static int themePage, xhPage, buildPage, filePage;
    private static List<String> fileList = List.of();
    private static String builderMsg = "";
    private static int scroll, maxScroll;
    private static final ConfigStore.Slot[] SLOTS = new ConfigStore.Slot[ConfigStore.SLOTS];
    private static int confirmSlot = -1;
    private static long confirmAt;
    private static String presetMsg = "";

    static void resetPlacement() {
        placed = false;
    }

    private record BlockEntry(Block block, String key, String lower, ItemStack stack) {}
    private static List<BlockEntry> allBlocks;
    private static List<BlockEntry> filtered = List.of();
    private static String filterKey = "";

    // per-frame state
    private GuiGraphics g;
    private int mx, my;
    private boolean lClick, rClick;
    private boolean evPending;
    private int evButton, evX, evY;
    private Win clickWin, hoverWin, cur, dragWin;
    private int dragMode, dragDX, dragDY;
    private String tipText = "";
    private int acc = 0xFFE63946;
    private long now;
    private int cx, cy, cw, ch;
    private EditBox search, cfgName;
    private float sc = 1f;
    private int lw, lh;
    private boolean clipOn, tracking;
    private int clipX, clipY, clipW, clipH;
    private int viewX, viewY, viewW, viewH;
    private int contentBottom, sbX, sbY, sbH, sbThumbH, gridTop;

    public SnipScreen() {
        super(Component.literal("SniP Client"));
    }

    // ---------- setup ----------

    private float computeScale() {
        SnipConfig c = SnipClient.config;
        if (c.uiScale > 0) return c.uiScale / 100f;
        float fit = Math.min(1f, Math.min((width - 8) / 560f, (height - 8) / 330f));
        return Math.max(0.5f, fit);
    }

    private static void refreshSlots() {
        for (int i = 0; i < SLOTS.length; i++) SLOTS[i] = ConfigStore.info(i + 1);
    }

    @Override
    protected void init() {
        SnipConfig c = SnipClient.config;
        sc = computeScale();
        lw = Math.round(width / sc);
        lh = Math.round(height / sc);

        MAIN.min = false;
        MAIN.max = false;
        MAIN.w = Math.max(MIN_W, Math.min(c.winW, lw - 8));
        MAIN.h = Math.max(MIN_H, Math.min(c.winH, lh - 8));
        SET.min = false;
        SET.w = 250;
        SET.h = 214;
        if (!placed) {
            MAIN.x = c.winSaved ? c.winX : (lw - MAIN.w) / 2;
            MAIN.y = c.winSaved ? c.winY : (lh - MAIN.h) / 2;
            SET.x = MAIN.x + MAIN.w + 6;
            SET.y = MAIN.y;
            placed = true;
        }
        clampWin(MAIN);
        if (SET.x + SET.w > lw - 4) SET.x = Math.max(0, lw - SET.w - 4);
        clampWin(SET);
        MAIN.open = true;

        search = new EditBox(font, 0, 0, 150, 16, Component.literal("Search"));
        search.setHint(Component.literal("Search blocks..."));
        search.setMaxLength(40);
        search.setValue(searchText);
        search.setResponder(s -> {
            searchText = s;
            blockPage = 0;
        });
        addWidget(search);

        cfgName = new EditBox(font, 0, 0, 200, 16, Component.literal("Preset name"));
        cfgName.setHint(Component.literal("Preset name..."));
        cfgName.setMaxLength(24);
        cfgName.setValue(cfgNameText);
        cfgName.setResponder(s -> cfgNameText = s);
        addWidget(cfgName);

        refreshSlots();
        fileList = Builder.files();
    }

    /** Windows can be dragged partly off-screen like a normal desktop window, but never lost. */
    private void clampWin(Win w) {
        w.x = clamp(w.x, 80 - w.w, lw - 80);
        w.y = clamp(w.y, 0, Math.max(0, lh - w.titleH));
    }

    private static void front(Win w) {
        ORDER.remove(w);
        ORDER.add(w);
    }

    private Win topAt(int px, int py) {
        for (int i = ORDER.size() - 1; i >= 0; i--) {
            Win w = ORDER.get(i);
            if (w.open && in(px, py, w.x, w.y, w.w, w.h)) return w;
        }
        return null;
    }

    private static void openSettings(Finder f) {
        settingsFinder = f;
        SET.open = true;
        front(SET);
    }

    // ---------- helpers ----------

    private static int a(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static boolean in(int px, int py, int x, int y, int w, int h) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }

    private boolean clippedOut(int px, int py) {
        return clipOn && !in(px, py, clipX, clipY, clipW, clipH);
    }

    private boolean hov(int x, int y, int w, int h) {
        return cur != null && cur == hoverWin && in(mx, my, x, y, w, h) && !clippedOut(mx, my);
    }

    private boolean clickFlag;
    private int toggleFlag;

    private boolean clk(int x, int y, int w, int h) {
        boolean r = lClick && cur != null && cur == clickWin && in(evX, evY, x, y, w, h) && !clippedOut(evX, evY);
        if (r) clickFlag = true;
        return r;
    }

    private void glowFx(int x, int y, int w, int h) {
        SnipConfig c = SnipClient.config;
        if (c.fxGlow) Fx.glow(g, x, y, w, h, mx, my, c.fxGlowSize, acc);
    }

    private boolean rclk(int x, int y, int w, int h) {
        return rClick && cur != null && cur == clickWin && in(evX, evY, x, y, w, h) && !clippedOut(evX, evY);
    }

    /** Remember how far down the tab content reaches, so it can be scrolled. */
    private void track(int bottom) {
        if (tracking && bottom > contentBottom) contentBottom = bottom;
    }

    private void setTip(String t) {
        tipText = t;
    }

    private void text(String s, int x, int y, int color) {
        track(y + 9);
        g.drawString(font, L.t(s), x, y, color);
    }

    private void ctext(String s, int centerX, int y, int color) {
        track(y + 9);
        g.drawCenteredString(font, Component.literal(L.t(s)), centerX, y, color);
    }

    private String fit(String s, int maxW) {
        if (font.width(s) <= maxW) return s;
        String t = s;
        while (t.length() > 1 && font.width(t + "..") > maxW) t = t.substring(0, t.length() - 1);
        return t + "..";
    }

    /** Filled rectangle using the control corner radius, style and corner mask from the theme settings. */
    private void rrect(int x, int y, int w, int h, int color) {
        track(y + h);
        SnipConfig c = SnipClient.config;
        Shapes.rect(g, x, y, w, h, c.radiusCtl, c.cornerStyle, c.cornerMask, color);
    }

    private void outline(int x, int y, int w, int h, int color) {
        SnipConfig c = SnipClient.config;
        Shapes.outline(g, x, y, w, h, c.radiusCtl, c.cornerStyle, c.cornerMask, Math.max(1, c.outlineThick), color);
    }

    private void sw(int x, int y, boolean on) {
        rrect(x, y, 24, 12, on ? acc : 0xFF3A3D4A);
        rrect(on ? x + 13 : x + 1, y + 1, 10, 10, WHITE);
    }

    private int colW(int n) {
        return (cw - 8 * (n - 1)) / n;
    }

    private int colX(int i, int n) {
        return cx + i * (colW(n) + 8);
    }

    private boolean toggleRow(String label, boolean on, int x, int y, int w, int h, String tip) {
        boolean over = hov(x, y, w, h);
        rrect(x, y, w, h, over ? 0x30FFFFFF : 0x1CFFFFFF);
        if (over) glowFx(x, y, w, h);
        sw(x + 6, y + (h - 12) / 2, on);
        text(fit(L.t(label), w - 42), x + 36, y + (h - 8) / 2, on ? WHITE : LIGHT);
        if (over && tip != null) setTip(L.t(tip));
        boolean k = clk(x, y, w, h);
        if (k) toggleFlag = on ? -1 : 1;
        return k;
    }

    /** Returns -1, 0 or +1 depending on which arrow was clicked. */
    private int stepper(String label, String value, int x, int y, int w, int h, String tip) {
        boolean over = hov(x, y, w, h);
        rrect(x, y, w, h, over ? 0x30FFFFFF : 0x1CFFFFFF);
        if (over) glowFx(x, y, w, h);
        int ty = y + (h - 8) / 2;
        text(fit(L.t(label), w - 96), x + 8, ty, WHITE);
        int lx = x + w - 86, rx = x + w - 20;
        boolean hl = hov(lx, y + 2, 16, h - 4), hr = hov(rx, y + 2, 16, h - 4);
        rrect(lx, y + 2, 16, h - 4, hl ? a(acc, 0x99) : 0x26FFFFFF);
        rrect(rx, y + 2, 16, h - 4, hr ? a(acc, 0x99) : 0x26FFFFFF);
        ctext("<", lx + 8, ty, WHITE);
        ctext(">", rx + 8, ty, WHITE);
        ctext(fit(L.t(value), 46), (lx + 16 + rx) / 2, ty, WHITE);
        if (over && tip != null) setTip(L.t(tip));
        if (clk(lx, y + 2, 16, h - 4)) return -1;
        if (clk(rx, y + 2, 16, h - 4)) return 1;
        return 0;
    }

    private boolean button(String label, int x, int y, int w, int h, boolean highlight, String tip) {
        boolean over = hov(x, y, w, h);
        rrect(x, y, w, h, highlight ? a(acc, over ? 0xCC : 0x99) : (over ? 0x40FFFFFF : 0x26FFFFFF));
        if (over) glowFx(x, y, w, h);
        ctext(fit(L.t(label), w - 6), x + w / 2, y + (h - 8) / 2, WHITE);
        if (over && tip != null) setTip(L.t(tip));
        return clk(x, y, w, h);
    }

    private void keyButton(String actionId, int x, int y, int w, int h) {
        SnipConfig c = SnipClient.config;
        boolean wait = actionId.equals(listening);
        String label = wait ? "Press a key..." : Hotkeys.keyName(c.bindOf(actionId));
        if (button(label, x, y, w, h, wait, "Click, then press a key. Backspace clears it, Esc cancels.")) {
            listening = wait ? null : actionId;
        }
    }

    /** A row of small page buttons at the top of the content area. Returns the selected index. */
    private int subtabs(int current, String... names) {
        int n = names.length;
        int w = (cw - 4 * (n - 1)) / n;
        int result = current;
        for (int i = 0; i < n; i++) {
            if (button(names[i], cx + i * (w + 4), cy, w, 20, i == current, null)) result = i;
        }
        return result;
    }

    private void header(String s, int x, int y) {
        text("\u00a7l" + L.t(s), x + 2, y, acc);
    }

    // ---------- input events ----------

    private boolean boxHit(EditBox b, int x, int y) {
        return b.visible && in(x, y, viewX, viewY, viewW, viewH)
            && in(x, y, b.getX(), b.getY(), b.getWidth(), b.getHeight());
    }

    private void scrollTo(int y) {
        if (maxScroll <= 0 || sbH <= sbThumbH) return;
        float t = (y - sbY - sbThumbH / 2f) / (float) (sbH - sbThumbH);
        scroll = clamp(Math.round(t * maxScroll), 0, maxScroll);
    }

    private void toggleMin(Win w) {
        if (w.max) return;
        if (w.min) {
            w.h = w.sh;
            w.min = false;
        } else {
            w.sh = w.h;
            w.h = w.titleH;
            w.min = true;
        }
        clampWin(w);
    }

    private void toggleMax(Win w) {
        if (w.min) {
            w.h = w.sh;
            w.min = false;
        }
        if (w.max) {
            w.x = w.sx;
            w.y = w.sy;
            w.w = w.sw;
            w.h = w.sh;
            w.max = false;
            clampWin(w);
        } else {
            w.sx = w.x;
            w.sy = w.y;
            w.sw = w.w;
            w.sh = w.h;
            w.x = 0;
            w.y = 0;
            w.w = lw;
            w.h = lh;
            w.max = true;
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int x = (int) (event.x() / sc), y = (int) (event.y() / sc);
        evPending = true;
        evButton = event.button();
        evX = x;
        evY = y;

        Win w = topAt(x, y);
        clickWin = w;
        if (w != null) {
            front(w);
            if (evButton == 0) {
                boolean grip = w == MAIN && !w.min && !w.max && in(x, y, w.x + w.w - 20, w.y + w.h - 20, 20, 20);
                boolean bar = w == MAIN && !w.min && maxScroll > 0 && in(x, y, sbX - 2, sbY, 10, sbH);
                int reserved = w == MAIN ? 62 : 24;
                if (grip) {
                    dragWin = w;
                    dragMode = 2;
                    dragDX = w.x + w.w - x;
                    dragDY = w.y + w.h - y;
                } else if (bar) {
                    dragWin = w;
                    dragMode = 3;
                    scrollTo(y);
                } else if (in(x, y, w.x, w.y, w.w - reserved, w.titleH)) {
                    if (doubleClick && w == MAIN) {
                        toggleMax(w);
                    } else if (!w.max) {
                        dragWin = w;
                        dragMode = 1;
                        dragDX = x - w.x;
                        dragDY = y - w.y;
                    }
                }
            }
        }

        // The windows are drawn scaled, so the text boxes are focused by hand.
        if (evButton == 0) {
            boolean onSearch = boxHit(search, x, y), onName = boxHit(cfgName, x, y);
            setFocused(onSearch ? search : (onName ? cfgName : null));
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragWin != null) {
            int x = (int) (event.x() / sc), y = (int) (event.y() / sc);
            if (dragMode == 1) {
                dragWin.x = x - dragDX;
                dragWin.y = y - dragDY;
                clampWin(dragWin);
            } else if (dragMode == 2) {
                SnipConfig c = SnipClient.config;
                dragWin.w = clamp(x + dragDX - dragWin.x, MIN_W, 2000);
                dragWin.h = clamp(y + dragDY - dragWin.y, MIN_H, 2000);
                c.winW = dragWin.w;
                c.winH = dragWin.h;
            } else if (dragMode == 3) {
                scrollTo(y);
            }
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragWin = null;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int x = (int) (mouseX / sc), y = (int) (mouseY / sc);
        if (MAIN.open && !MAIN.min && topAt(x, y) == MAIN) {
            if (tab == T_BLOCKS && gridTop > 0 && y >= gridTop) {
                blockPage = clamp(blockPage - (int) Math.signum(scrollY), 0, Math.max(0, blockPages - 1));
            } else {
                scroll = clamp(scroll - (int) Math.signum(scrollY) * 24, 0, maxScroll);
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (listening != null) {
            int k = event.key();
            if (k != 256) SnipClient.config.binds.put(listening, (k == 259 || k == 261) ? -1 : k);
            listening = null;
            return true;
        }
        return super.keyPressed(event);
    }

    // ---------- frame ----------

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Default: no blur or dimming, so the game stays visible behind the windows.
        if (SnipClient.config.blurBg) super.renderBackground(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float delta) {
        super.render(gg, mouseX, mouseY, delta);
        this.g = gg;
        SnipConfig c = SnipClient.config;

        float newSc = computeScale();
        if (newSc != sc) {
            sc = newSc;
            lw = Math.round(width / sc);
            lh = Math.round(height / sc);
            clampWin(MAIN);
            clampWin(SET);
        }
        this.mx = (int) (mouseX / sc);
        this.my = (int) (mouseY / sc);
        this.now = System.currentTimeMillis();

        lClick = evPending && evButton == 0;
        rClick = evPending && evButton == 1;
        hoverWin = topAt(mx, my);
        acc = c.rainbowAccent ? (0xFF000000 | Colors.rainbow(now, 4, 0f)) : c.accentRgb();

        search.visible = false;
        search.active = false;
        cfgName.visible = false;
        cfgName.active = false;

        g.pose().pushMatrix();
        g.pose().scale(sc, sc);
        Shapes.poseScale = sc;
        try {
            for (Win w : new ArrayList<>(ORDER)) {
                if (!w.open) continue;
                if (w == MAIN) drawMain(delta);
                else drawSettings();
            }
            Fx.drawRipples(g, now, acc);
        } finally {
            Shapes.poseScale = 1f;
            g.pose().popMatrix();
        }

        if (clickFlag) {
            Fx.click(mx, my);
            if (toggleFlag != 0) Sounds.play(Sounds.TOGGLE, toggleFlag > 0 ? 1.18f : 0.84f);
            else Sounds.play(Sounds.CLICK);
        }
        clickFlag = false;
        toggleFlag = 0;
        evPending = false;
        clickWin = null;
    }

    private void windowFrame(Win w) {
        SnipConfig c = SnipClient.config;
        Shapes.rect(g, w.x - 1, w.y - 1, w.w + 2, w.h + 2, c.radiusWin + 1, c.cornerStyle, c.cornerMask, 0x88000000);
        Backgrounds.draw(g, w.x, w.y, w.w, w.h, c, acc, now);
        Shapes.gradient(g, w.x, w.y, w.w, w.titleH, c.radiusWin, c.cornerStyle, c.cornerMask & (Shapes.TL | Shapes.TR),
            a(acc, 0x77), a(acc, 0x10));
        Shapes.outline(g, w.x, w.y, w.w, w.h, c.radiusWin, c.cornerStyle, c.cornerMask, Math.max(1, c.outlineThick), a(acc, 0xAA));

        int by = w.y + (w.titleH - 14) / 2;
        int closeX = w.x + w.w - 20;
        boolean over = hov(closeX, by, 14, 14);
        text("x", closeX + 4, by + 3, over ? 0xFFFF5555 : DIM);
        if (clk(closeX, by, 14, 14)) {
            if (w == MAIN) onClose();
            else w.open = false;
        }

        if (w == MAIN) {
            int maxX = closeX - 18, minX = closeX - 36;
            boolean mo = hov(maxX, by, 14, 14), no = hov(minX, by, 14, 14);
            outline(maxX + 3, by + 3, 8, 8, mo ? WHITE : DIM);
            g.fill(minX + 3, by + 9, minX + 11, by + 11, no ? WHITE : DIM);
            if (clk(maxX, by, 14, 14)) toggleMax(w);
            if (clk(minX, by, 14, 14)) toggleMin(w);
        }
    }

    private void footer(Win w, String fallback) {
        text(fit(tipText.isEmpty() ? fallback : tipText, w.w - 30), w.x + 10, w.y + w.h - 13, DIM);
    }

    // ---------- main window ----------

    private static final int TAB_SIDE_W = 84;

    private int tabRows() {
        int per = tabsPerRow();
        return (TABS.length + per - 1) / per;
    }

    private int tabsPerRow() {
        return MAIN.w >= 700 ? 10 : (MAIN.w >= 520 ? 8 : 6);
    }

    /** 0 = left, 1 = top, 2 = right, 3 = bottom. */
    private int[] tabRect(int i) {
        int lay = Math.floorMod(SnipClient.config.tabLayout, 4);
        if (lay == 0 || lay == 2) {
            int avail = MAIN.h - TITLE_H - 8 - 24;
            int step = Math.max(14, Math.min(22, avail / TABS.length));
            int tx = lay == 0 ? MAIN.x + 8 : MAIN.x + MAIN.w - 8 - TAB_SIDE_W;
            return new int[]{tx, MAIN.y + TITLE_H + 8 + i * step, TAB_SIDE_W, step - 2};
        }
        int per = tabsPerRow();
        int tw = (MAIN.w - 16 - (per - 1) * 2) / per;
        int rows = tabRows();
        int baseY = lay == 1 ? MAIN.y + TITLE_H + 6 : MAIN.y + MAIN.h - 20 - rows * 22 + 2;
        return new int[]{MAIN.x + 8 + (i % per) * (tw + 2), baseY + (i / per) * 22, tw, 20};
    }

    private void drawMain(float delta) {
        SnipConfig c = SnipClient.config;
        cur = MAIN;
        tipText = "";
        if (MAIN.max) {
            MAIN.x = 0;
            MAIN.y = 0;
            MAIN.w = lw;
            MAIN.h = lh;
        }
        int x = MAIN.x, y = MAIN.y, w = MAIN.w, h = MAIN.h;

        windowFrame(MAIN);

        // logo
        int ls = clamp(c.logoScale, 1, 3);
        int logoY = y + (TITLE_H - Logo.height(ls)) / 2;
        int c1 = Colors.lerp(acc & 0xFFFFFF, 0xFFFFFF, 0.35f);
        int c2 = Colors.lerp(acc & 0xFFFFFF, 0x000000, 0.30f);
        int small = Math.max(1, ls - 1);
        int snipW = Logo.width("SNIP", ls);
        Logo.draw(g, "SNIP", x + 10, logoY, ls, c1, c2, c.logoStyle, now);
        Logo.draw(g, "CLIENT", x + 10 + snipW + 10, logoY + Logo.height(ls) - Logo.height(small), small, c1, c2, c.logoStyle, now);
        text("5.1", x + 10 + snipW + 10 + Logo.width("CLIENT", small) + 8, y + TITLE_H - 14, DIM);

        if (MAIN.min) return; // minimised: only the title bar

        // layout
        int lay = Math.floorMod(c.tabLayout, 4);
        int vy = y + TITLE_H + 8;
        int vh;
        if (lay == 0) {
            cx = x + 100;
            cw = w - 100 - 18;
            vh = Math.max(40, y + h - 20 - vy);
        } else if (lay == 2) {
            cx = x + 10;
            cw = w - 100 - 18;
            vh = Math.max(40, y + h - 20 - vy);
        } else if (lay == 1) {
            cx = x + 10;
            cw = w - 20 - 8;
            vy = y + TITLE_H + 8 + tabRows() * 22 + 4;
            vh = Math.max(40, y + h - 20 - vy);
        } else {
            cx = x + 10;
            cw = w - 20 - 8;
            vh = Math.max(40, (y + h - 20 - tabRows() * 22) - vy - 2);
        }
        ch = vh;

        // tabs
        for (int i = 0; i < TABS.length; i++) {
            int[] r = tabRect(i);
            boolean sel = i == tab;
            boolean over = hov(r[0], r[1], r[2], r[3]);
            rrect(r[0], r[1], r[2], r[3], sel ? a(acc, 0x55) : (over ? 0x28FFFFFF : 0x14FFFFFF));
            if (sel) g.fill(r[0] + 3, r[1] + 3, r[0] + 5, r[1] + r[3] - 3, acc);
            ctext(TABS[i], r[0] + r[2] / 2, r[1] + (r[3] - 8) / 2, sel ? WHITE : LIGHT);
            if (clk(r[0], r[1], r[2], r[3]) && tab != i) {
                tab = i;
                scroll = 0;
                maxScroll = 0;
                listening = null;
                setFocused(null);
                if (i == T_CONFIG) refreshSlots();
                if (i == T_BUILD) fileList = Builder.files();
            }
        }

        // scrollable content
        viewX = cx - 2;
        viewY = vy;
        viewW = cw + 4;
        viewH = vh;
        cy = vy - scroll;
        clipOn = true;
        clipX = viewX;
        clipY = viewY;
        clipW = viewW;
        clipH = viewH;
        tracking = true;
        contentBottom = cy;
        g.enableScissor(viewX, viewY, viewX + viewW, viewY + viewH);

        switch (tab) {
            case T_MODULES -> tabModules();
            case T_FINDERS -> tabFinders();
            case T_COS -> tabCosmetics();
            case T_TEX -> tabTextures();
            case T_SOUNDS -> tabSounds();
            case T_HELP -> tabHelpers();
            case T_BLOCKS -> tabBlocks(delta);
            case T_ESP -> tabEsp();
            case T_CAMERA -> tabCamera();
            case T_CROSS -> tabCrosshair();
            case T_COMBAT -> tabCombat();
            case T_BUILD -> tabBuilder();
            case T_VISUALS -> tabVisuals();
            case T_EXTRAS -> tabExtras();
            case T_HUD -> tabHud();
            case T_HOTKEYS -> tabHotkeys();
            case T_THEME -> tabTheme();
            case T_CONFIG -> tabPresets(delta);
            default -> { }
        }

        g.disableScissor();
        tracking = false;
        clipOn = false;

        int contentH = contentBottom - cy + 8;
        maxScroll = Math.max(0, contentH - vh);
        if (scroll > maxScroll) scroll = maxScroll;
        if (maxScroll > 0) {
            sbX = viewX + viewW + 1;
            sbY = vy;
            sbH = vh;
            sbThumbH = clamp(vh * vh / contentH, 18, vh);
            int ty = vy + (int) ((long) (vh - sbThumbH) * scroll / maxScroll);
            g.fill(sbX, sbY, sbX + 5, sbY + sbH, 0x22FFFFFF);
            boolean hot = hov(sbX - 2, ty, 9, sbThumbH) || (dragMode == 3 && dragWin == MAIN);
            g.fill(sbX, ty, sbX + 5, ty + sbThumbH, hot ? acc : a(acc, 0xAA));
        }

        // resize grip
        boolean gripOver = hov(x + w - 20, y + h - 20, 20, 20) || (dragMode == 2 && dragWin == MAIN);
        int gin = Math.max(4, SnipClient.config.radiusWin / 3 + 3);
        Shapes.grip(g, x + w - gin, y + h - gin, gripOver ? acc : 0xCCB5B9C6);

        footer(MAIN, "Drag the title bar to move. Mouse wheel scrolls. Drag the bottom-right corner to resize.");
    }

    // ----- Finders -----

    private void tabFinders() {
        int gap = 8;
        int cardW = (cw - gap) / 2;
        int cardH = 38;
        for (int i = 0; i < Finders.ALL.size(); i++) {
            Finder f = Finders.ALL.get(i);
            int x = cx + (i % 2) * (cardW + gap);
            int y = cy + (i / 2) * (cardH + 6);
            boolean over = hov(x, y, cardW, cardH);
            rrect(x, y, cardW, cardH, over ? 0x30FFFFFF : 0x1CFFFFFF);
            g.fill(x, y + 4, x + 3, y + cardH - 4, 0xFF000000 | (f.r << 16) | (f.g << 8) | f.b);
            sw(x + 12, y + 7, f.enabled);
            text(fit(f.title, cardW - 90), x + 44, y + 7, f.enabled ? WHITE : LIGHT);
            text(f.found() + " found  |  " + f.range + " chunks", x + 44, y + 21, DIM);

            int gx = x + cardW - 24, gy = y + 10;
            boolean gh = hov(gx, gy, 18, 18);
            rrect(gx, gy, 18, 18, gh ? a(acc, 0x99) : 0x26FFFFFF);
            g.fill(gx + 4, gy + 5, gx + 14, gy + 6, WHITE);
            g.fill(gx + 4, gy + 8, gx + 14, gy + 9, WHITE);
            g.fill(gx + 4, gy + 11, gx + 14, gy + 12, WHITE);

            if (over) setTip(f.description + "  (right click for settings)");
            if (clk(gx, gy, 18, 18) || rclk(x, y, cardW, cardH)) {
                openSettings(f);
            } else if (clk(x, y, cardW, cardH)) {
                f.enabled = !f.enabled;
            }
        }
        int rows = (Finders.ALL.size() + 1) / 2;
        int by = cy + rows * (cardH + 6) + 2;
        int bw = (cw - 2 * 8) / 3;
        if (button("Refresh sus chunks", cx, by, bw, RH, false, "Forget all sus chunk results and scan again. You can bind a key for this in the Hotkeys tab.")) {
            for (Finder f : Finders.ALL) {
                if (f.id.equals("sus-chunk-detector")) f.rescan();
            }
        }
        if (button("Refresh all finders", cx + bw + 8, by, bw, RH, false, "Rescan every finder.")) {
            Finders.ALL.forEach(Finder::rescan);
        }
        SnipConfig cc = SnipClient.config;
        if (toggleRow("Sus: underground only", cc.susDeepOnly, cx + 2 * (bw + 8), by, bw, RH,
            "Ignore anything near the surface. Bases are usually underground.")) {
            cc.susDeepOnly = !cc.susDeepOnly;
            for (Finder f : Finders.ALL) {
                if (f.id.equals("sus-chunk-detector")) f.rescan();
            }
        }
    }

    // ----- Blocks -----

    private static List<BlockEntry> blocks() {
        if (allBlocks == null) {
            List<BlockEntry> l = new ArrayList<>();
            for (Block b : BuiltInRegistries.BLOCK) {
                if (b.defaultBlockState().isAir()) continue;
                String key = BuiltInRegistries.BLOCK.getKey(b).toString();
                String name = b.getName().getString();
                l.add(new BlockEntry(b, key, (key + " " + name).toLowerCase(Locale.ROOT), new ItemStack(b)));
            }
            allBlocks = l;
        }
        return allBlocks;
    }

    private static List<BlockEntry> filteredBlocks(SnipConfig c) {
        String q = searchText.trim().toLowerCase(Locale.ROOT);
        String fk = q + "|" + selectedOnly + "|" + c.blocks.size();
        if (!fk.equals(filterKey)) {
            List<BlockEntry> out = new ArrayList<>();
            for (BlockEntry be : blocks()) {
                if (selectedOnly && !c.blocks.contains(be.key())) continue;
                if (!q.isEmpty() && !be.lower().contains(q)) continue;
                out.add(be);
            }
            filtered = out;
            filterKey = fk;
        }
        return filtered;
    }

    private void tabBlocks(float delta) {
        SnipConfig c = SnipClient.config;

        int w1 = 124, w2 = 96;
        if (toggleRow("Block Finder", c.blockFinderEnabled, cx, cy, w1, RH,
            "Outline and trace every selected block that is in loaded chunks.")) {
            c.blockFinderEnabled = !c.blockFinderEnabled;
            BlockSearch.clear();
        }
        if (toggleRow("Tracers", c.blockTracers, cx + w1 + 6, cy, w2, RH, "Draw a line to each selected block.")) {
            c.blockTracers = !c.blockTracers;
        }
        int d = stepper("Range (chunks)", String.valueOf(c.blockRange), cx + w1 + w2 + 12, cy, cw - w1 - w2 - 12, RH,
            "How far around you to look for the selected blocks.");
        if (d != 0) {
            c.blockRange = clamp(c.blockRange + d * 2, 2, 32);
            BlockSearch.clear();
        }

        // row 2: search | selected only | clear | pager
        int row2 = cy + RS;
        int nextX = cx + cw - 20;
        int prevX = nextX - 44 - 20;
        int clearX = prevX - 6 - 52;
        int selX = clearX - 6 - 112;
        int searchW = Math.max(70, selX - 6 - cx);

        search.visible = true;
        search.active = true;
        search.setX(cx);
        search.setY(row2 + 3);
        search.setWidth(searchW);
        search.render(g, mx, my, delta);

        if (toggleRow("Selected only", selectedOnly, selX, row2, 112, RH, "Show only the blocks you picked.")) {
            selectedOnly = !selectedOnly;
            blockPage = 0;
        }
        if (button("Clear", clearX, row2, 52, RH, false, "Unselect every block.")) {
            c.blocks.clear();
            BlockSearch.reload(c);
        }

        // grid
        int gy = row2 + RS;
        gridTop = gy;
        int cell = 24;
        int cols = Math.max(1, cw / (cell + 2));
        int rowsN = Math.max(1, (ch - (gy - cy) - 14) / (cell + 2));
        int perPage = cols * rowsN;
        List<BlockEntry> list = filteredBlocks(c);
        blockPages = Math.max(1, (list.size() + perPage - 1) / perPage);
        blockPage = clamp(blockPage, 0, blockPages - 1);

        if (button(">", nextX, row2, 20, RH, false, "Next page (mouse wheel also works)")) blockPage = Math.min(blockPages - 1, blockPage + 1);
        ctext((blockPage + 1) + "/" + blockPages, prevX + 20 + 22, row2 + 7, WHITE);
        if (button("<", prevX, row2, 20, RH, false, "Previous page")) blockPage = Math.max(0, blockPage - 1);

        int start = blockPage * perPage;
        int end = Math.min(list.size(), start + perPage);
        for (int i = start; i < end; i++) {
            BlockEntry be = list.get(i);
            int idx = i - start;
            int px = cx + (idx % cols) * (cell + 2);
            int py = gy + (idx / cols) * (cell + 2);
            boolean sel = c.blocks.contains(be.key());
            boolean over = hov(px, py, cell, cell);
            rrect(px, py, cell, cell, sel ? a(acc, 0x88) : (over ? 0x40FFFFFF : 0x1CFFFFFF));
            if (sel) outline(px, py, cell, cell, acc);
            if (!be.stack().isEmpty()) {
                g.renderItem(be.stack(), px + 4, py + 4);
            } else {
                // blocks with no item form (water, fire, portals, wall variants...): their real texture, drawn as 8x8 colours
                int[] icon = Minimap.icon(Minecraft.getInstance(), be.block());
                if (icon != null) {
                    for (int row = 0; row < 8; row++) {
                        int run = 0;
                        for (int col = 1; col <= 8; col++) {
                            if (col < 8 && icon[row * 8 + col] == icon[row * 8 + run]) continue;
                            g.fill(px + 5 + run * 2, py + 5 + row * 2, px + 5 + col * 2, py + 7 + row * 2, 0xFF000000 | icon[row * 8 + run]);
                            run = col;
                        }
                    }
                } else {
                    int mc2 = be.block().defaultMapColor().col;
                    int sr = (mc2 >> 16) & 255, sg = (mc2 >> 8) & 255, sb = mc2 & 255;
                    g.fill(px + 4, py + 4, px + cell - 4, py + cell - 4, 0xFF000000 | mc2);
                    g.fill(px + 4, py + 4, px + cell - 4, py + 5, 0x55FFFFFF);
                    g.fill(px + 4, py + cell - 5, px + cell - 4, py + cell - 4, 0x55000000);
                    String ini = be.key().substring(be.key().indexOf(':') + 1, be.key().indexOf(':') + 2).toUpperCase(Locale.ROOT);
                    boolean dark = (sr * 299 + sg * 587 + sb * 114) / 1000 < 128;
                    ctext(ini, px + cell / 2, py + 8, dark ? 0xFFFFFFFF : 0xFF000000);
                }
            }
            if (over) setTip(be.key());
            if (clk(px, py, cell, cell)) {
                if (sel) c.blocks.remove(be.key());
                else c.blocks.add(be.key());
                BlockSearch.reload(c);
            }
        }
        int sy = gy + rowsN * (cell + 2) + 1;
        text(c.blocks.size() + " selected  |  " + list.size() + " shown  |  "
            + BlockSearch.visible().size() + " found nearby", cx, sy, DIM);
        if (button("Refresh", cx + cw - 64, sy - 3, 64, RH, false, "Rescan for the selected blocks. Bindable in the Hotkeys tab.")) BlockSearch.clear();
    }

    // ----- ESP -----

    private void tabEsp() {
        SnipConfig c = SnipClient.config;
        int half = colW(2);
        if (toggleRow("ESP (block outlines)", c.espEnabled, colX(0, 2), cy, half, RH,
            "Exact outlines for storage, spawners, beds and more, through walls.")) c.espEnabled = !c.espEnabled;
        if (toggleRow("ESP tracers", c.espTracers, colX(1, 2), cy, half, RH, "Draw a line to every outlined block.")) {
            c.espTracers = !c.espTracers;
        }
        int d = stepper("ESP max distance (blocks)", String.valueOf(c.espRange), cx, cy + RS, cw, RH,
            "How far away blocks are outlined.");
        if (d != 0) c.espRange = clamp(c.espRange + d * 16, 16, 256);

        Esp.Cat[] cats = Esp.Cat.values();
        for (int i = 0; i < cats.length; i++) {
            Esp.Cat cat = cats[i];
            int x = colX(i % 2, 2);
            int y = cy + RS * 2 + 4 + (i / 2) * RS;
            if (toggleRow(cat.label, c.espOn(cat), x, y, half, RH, "Show " + cat.label.toLowerCase(Locale.ROOT) + " in ESP.")) {
                c.toggleEsp(cat);
            }
            g.fill(x + half - 10, y + 5, x + half - 4, y + 17, 0xFF000000 | (cat.r << 16) | (cat.g << 8) | cat.b);
        }
    }

    // ----- Camera -----

    private void tabCamera() {
        SnipConfig c = SnipClient.config;
        Minecraft mc = Minecraft.getInstance();
        if (toggleRow("Freecam (camera flies through walls)", Freecam.active(), cx, cy, cw, RH,
            "Your character stays put. Only the camera moves.")) {
            Freecam.toggle(mc);
        }
        int d = stepper("Freecam speed (blocks/sec)", String.valueOf(c.freecamSpeed), cx, cy + RS, cw, RH,
            "Hold Left Ctrl to move 3x faster.");
        if (d != 0) c.freecamSpeed = clamp(c.freecamSpeed + d * 2, 2, 80);

        text("Freecam hotkey", cx + 8, cy + RS * 2 + 7, WHITE);
        keyButton("freecam", cx + cw - 140, cy + RS * 2, 140, RH);

        String[] lines = {
            "While freecam is on:",
            "- W A S D / Space / Left Shift move the camera, the mouse looks around.",
            "- Hold Left Ctrl to fly faster.",
            "- Your real character does not move, attack or interact.",
            "- You only see chunks the server already sent you."
        };
        for (int i = 0; i < lines.length; i++) {
            text(lines[i], cx + 8, cy + RS * 3 + 8 + i * 12, i == 0 ? WHITE : LIGHT);
        }
    }

    // ----- Crosshair -----

    private void crosshairPreview(int x, int y, int w) {
        SnipConfig c = SnipClient.config;
        rrect(x, y, w, 92, 0xFF1B1D26);
        outline(x, y, w, 92, a(acc, 0x66));
        // a faint "world" so light and dark crosshairs both show
        g.fillGradient(x + 1, y + 1, x + w - 1, y + 91, 0xFF3C4B63, 0xFF2A2F3B);
        Crosshair.draw(g, x + w / 2, y + 46, c, Minecraft.getInstance(), true);
        text("preview", x + 4, y + 4, DIM);
    }

    private static String auto(int v) {
        return v < 0 ? "Same" : String.valueOf(v);
    }

    private static final String[] XH_PRESETS = {"White", "Red", "Green", "Cyan", "Yellow", "Pink", "Orange", "Black"};
    private static final int[][] XH_PRESET_RGB = {
        {255, 255, 255}, {255, 60, 60}, {60, 255, 110}, {60, 240, 255}, {255, 232, 60}, {255, 79, 216}, {255, 154, 46}, {0, 0, 0}
    };
    private int xhPreset;

    private void tabCrosshair() {
        SnipConfig c = SnipClient.config;
        xhPage = subtabs(xhPage, "Shape", "Arms", "Color", "Effects");
        int y0 = cy + 26;
        int half = colW(2);
        int lx = colX(0, 2), rx = colX(1, 2);
        int d;
        int ry = y0 + 98;

        crosshairPreview(rx, y0, half);

        if (xhPage == 0) {
            if (toggleRow("Custom crosshair", c.xhEnabled, lx, y0, half, RH, "Replace the vanilla crosshair.")) c.xhEnabled = !c.xhEnabled;
            d = stepper("Shape", Crosshair.SHAPES[Math.floorMod(c.xhShape, Crosshair.SHAPES.length)], lx, y0 + RS, half, RH, "Cross, X, dot, circle, square, diamond, triangle, T, chevron or star.");
            if (d != 0) c.xhShape = Math.floorMod(c.xhShape + d, Crosshair.SHAPES.length);
            d = stepper("Length / size", String.valueOf(c.xhLength), lx, y0 + RS * 2, half, RH, "Arm length (or radius for round shapes).");
            if (d != 0) c.xhLength = clamp(c.xhLength + d, 1, 60);
            d = stepper("Thickness", String.valueOf(c.xhThick), lx, y0 + RS * 3, half, RH, "Line thickness in pixels.");
            if (d != 0) c.xhThick = clamp(c.xhThick + d, 1, 12);
            d = stepper("Gap", String.valueOf(c.xhGap), lx, y0 + RS * 4, half, RH, "Space between the centre and the arms.");
            if (d != 0) c.xhGap = clamp(c.xhGap + d, 0, 40);
            d = stepper("Scale", c.xhScale + "%", lx, y0 + RS * 5, half, RH, "Scales the whole crosshair around its centre.");
            if (d != 0) c.xhScale = clamp(c.xhScale + d * 10, 30, 400);
            d = stepper("Rotation", c.xhRotate + "\u00b0", lx, y0 + RS * 6, half, RH, "Turns the whole crosshair.");
            if (d != 0) c.xhRotate = Math.floorMod(c.xhRotate + d * 5, 360);

            d = stepper("Offset X", String.valueOf(c.xhOffX), rx, ry, half, RH, "Move the crosshair left or right.");
            if (d != 0) c.xhOffX = clamp(c.xhOffX + d, -120, 120);
            d = stepper("Offset Y", String.valueOf(c.xhOffY), rx, ry + RS, half, RH, "Move the crosshair up or down.");
            if (d != 0) c.xhOffY = clamp(c.xhOffY + d, -120, 120);
            if (button("Reset to centre", rx, ry + RS * 2, half, RH, false, "Puts offset X and Y back to 0.")) { c.xhOffX = 0; c.xhOffY = 0; }
            if (button("Reset all crosshair settings", rx, ry + RS * 3, half, RH, false, "Defaults for every crosshair option.")) resetCrosshair(c);
        } else if (xhPage == 1) {
            int q = (half - 4) / 2;
            header("Arms", lx, y0);
            if (toggleRow("Top", c.xhTop, lx, y0 + 14, q, RH, "Show the top arm.")) c.xhTop = !c.xhTop;
            if (toggleRow("Bottom", c.xhBottom, lx + q + 4, y0 + 14, q, RH, "Show the bottom arm.")) c.xhBottom = !c.xhBottom;
            if (toggleRow("Left", c.xhLeft, lx, y0 + 14 + RS, q, RH, "Show the left arm.")) c.xhLeft = !c.xhLeft;
            if (toggleRow("Right", c.xhRight, lx + q + 4, y0 + 14 + RS, q, RH, "Show the right arm.")) c.xhRight = !c.xhRight;
            d = stepper("Top length", auto(c.xhLenT), lx, y0 + 14 + RS * 2, half, RH, "\"Same\" follows the main length.");
            if (d != 0) c.xhLenT = clamp(c.xhLenT + d, -1, 60);
            d = stepper("Bottom length", auto(c.xhLenB), lx, y0 + 14 + RS * 3, half, RH, null);
            if (d != 0) c.xhLenB = clamp(c.xhLenB + d, -1, 60);
            d = stepper("Left length", auto(c.xhLenL), lx, y0 + 14 + RS * 4, half, RH, null);
            if (d != 0) c.xhLenL = clamp(c.xhLenL + d, -1, 60);
            d = stepper("Right length", auto(c.xhLenR), lx, y0 + 14 + RS * 5, half, RH, null);
            if (d != 0) c.xhLenR = clamp(c.xhLenR + d, -1, 60);

            header("Spacing and thickness", rx, ry);
            d = stepper("Gap X (left/right)", auto(c.xhGapX), rx, ry + 14, half, RH, "\"Same\" follows the main gap.");
            if (d != 0) c.xhGapX = clamp(c.xhGapX + d, -1, 40);
            d = stepper("Gap Y (up/down)", auto(c.xhGapY), rx, ry + 14 + RS, half, RH, null);
            if (d != 0) c.xhGapY = clamp(c.xhGapY + d, -1, 40);
            d = stepper("Horizontal thickness", auto(c.xhThickH), rx, ry + 14 + RS * 2, half, RH, "Height of the left and right arms.");
            if (d != 0) c.xhThickH = clamp(c.xhThickH + d, -1, 12);
            d = stepper("Vertical thickness", auto(c.xhThickV), rx, ry + 14 + RS * 3, half, RH, "Width of the top and bottom arms.");
            if (d != 0) c.xhThickV = clamp(c.xhThickV + d, -1, 12);
        } else if (xhPage == 2) {
            d = stepper("Preset", XH_PRESETS[Math.floorMod(xhPreset, XH_PRESETS.length)], lx, y0, half, RH, "Quick colours. Changes red, green and blue below.");
            if (d != 0) {
                xhPreset = Math.floorMod(xhPreset + d, XH_PRESETS.length);
                int[] rgb = XH_PRESET_RGB[xhPreset];
                c.xhR = rgb[0]; c.xhG = rgb[1]; c.xhB = rgb[2];
            }
            d = stepper("Red", String.valueOf(c.xhR), lx, y0 + RS, half, RH, "Crosshair colour.");
            if (d != 0) c.xhR = clamp(c.xhR + d * 5, 0, 255);
            d = stepper("Green", String.valueOf(c.xhG), lx, y0 + RS * 2, half, RH, null);
            if (d != 0) c.xhG = clamp(c.xhG + d * 5, 0, 255);
            d = stepper("Blue", String.valueOf(c.xhB), lx, y0 + RS * 3, half, RH, null);
            if (d != 0) c.xhB = clamp(c.xhB + d * 5, 0, 255);
            d = stepper("Opacity", c.xhAlpha + "%", lx, y0 + RS * 4, half, RH, "How see-through the crosshair is.");
            if (d != 0) c.xhAlpha = clamp(c.xhAlpha + d * 5, 10, 100);
            if (toggleRow("Rainbow", c.xhRainbow, lx, y0 + RS * 5, half, RH, "Cycle through colours.")) c.xhRainbow = !c.xhRainbow;
            d = stepper("Rainbow speed", String.valueOf(c.xhRainbowSpeed), lx, y0 + RS * 6, half, RH, null);
            if (d != 0) c.xhRainbowSpeed = clamp(c.xhRainbowSpeed + d, 1, 20);

            if (toggleRow("Outline", c.xhOutline, rx, ry, half, RH, "Outline around the crosshair.")) c.xhOutline = !c.xhOutline;
            d = stepper("Outline size", String.valueOf(c.xhOutlineSize), rx, ry + RS, half, RH, null);
            if (d != 0) c.xhOutlineSize = clamp(c.xhOutlineSize + d, 1, 4);
            d = stepper("Outline red", String.valueOf(c.xhOutR), rx, ry + RS * 2, half, RH, null);
            if (d != 0) c.xhOutR = clamp(c.xhOutR + d * 15, 0, 255);
            d = stepper("Outline green", String.valueOf(c.xhOutG), rx, ry + RS * 3, half, RH, null);
            if (d != 0) c.xhOutG = clamp(c.xhOutG + d * 15, 0, 255);
            d = stepper("Outline blue", String.valueOf(c.xhOutB), rx, ry + RS * 4, half, RH, null);
            if (d != 0) c.xhOutB = clamp(c.xhOutB + d * 15, 0, 255);
            if (toggleRow("Inverted color", c.xhInvert, rx, ry + RS * 5, half, RH,
                "The crosshair flips the colours behind it, so it is always visible. Ignores color and outline.")) c.xhInvert = !c.xhInvert;
        } else {
            header("Centre dot", lx, y0);
            if (toggleRow("Center dot", c.xhDot, lx, y0 + 14, half, RH, "A dot in the middle of any shape.")) c.xhDot = !c.xhDot;
            d = stepper("Dot size", String.valueOf(c.xhDotSize), lx, y0 + 14 + RS, half, RH, null);
            if (d != 0) c.xhDotSize = clamp(c.xhDotSize + d, 1, 16);
            if (toggleRow("Round dot", c.xhDotCircle, lx, y0 + 14 + RS * 2, half, RH, null)) c.xhDotCircle = !c.xhDotCircle;
            if (toggleRow("Own dot color", c.xhDotCustom, lx, y0 + 14 + RS * 3, half, RH, "Use the colour below instead of the crosshair colour.")) c.xhDotCustom = !c.xhDotCustom;
            d = stepper("Dot red", String.valueOf(c.xhDotR), lx, y0 + 14 + RS * 4, half, RH, null);
            if (d != 0) c.xhDotR = clamp(c.xhDotR + d * 15, 0, 255);
            d = stepper("Dot green", String.valueOf(c.xhDotG), lx, y0 + 14 + RS * 5, half, RH, null);
            if (d != 0) c.xhDotG = clamp(c.xhDotG + d * 15, 0, 255);
            d = stepper("Dot blue", String.valueOf(c.xhDotB), lx, y0 + 14 + RS * 6, half, RH, null);
            if (d != 0) c.xhDotB = clamp(c.xhDotB + d * 15, 0, 255);

            header("Ring", rx, ry);
            if (toggleRow("Ring", c.xhRing, rx, ry + 14, half, RH, "A circle around the crosshair.")) c.xhRing = !c.xhRing;
            d = stepper("Ring radius", String.valueOf(c.xhRingRadius), rx, ry + 14 + RS, half, RH, null);
            if (d != 0) c.xhRingRadius = clamp(c.xhRingRadius + d, 3, 60);
            d = stepper("Ring thickness", String.valueOf(c.xhRingThick), rx, ry + 14 + RS * 2, half, RH, null);
            if (d != 0) c.xhRingThick = clamp(c.xhRingThick + d, 1, 8);
            if (toggleRow("Shadow", c.xhShadow, rx, ry + 14 + RS * 3, half, RH, "Soft dark copy behind the crosshair.")) c.xhShadow = !c.xhShadow;

            int zy = y0 + 14 + RS * 7 + 8;
            header("Movement and targets", lx, zy);
            if (toggleRow("Dynamic spread", c.xhDynamic, lx, zy + 14, half, RH, "The gap widens while you move.")) c.xhDynamic = !c.xhDynamic;
            d = stepper("Spread amount", String.valueOf(c.xhSpread), lx, zy + 14 + RS, half, RH, null);
            if (d != 0) c.xhSpread = clamp(c.xhSpread + d, 1, 30);
            if (toggleRow("Color on target", c.xhEntity, lx, zy + 14 + RS * 2, half, RH, "Change colour when you aim at an entity.")) c.xhEntity = !c.xhEntity;
            d = stepper("Target color", Crosshair.ENTITY_COLOR_NAMES[Math.floorMod(c.xhEntColor, Crosshair.ENTITY_COLOR_NAMES.length)], lx, zy + 14 + RS * 3, half, RH, null);
            if (d != 0) c.xhEntColor = Math.floorMod(c.xhEntColor + d, Crosshair.ENTITY_COLOR_NAMES.length);
            if (toggleRow("Pulse", c.xhPulse, rx, zy + 14, half, RH, "The gap breathes in and out.")) c.xhPulse = !c.xhPulse;
            d = stepper("Pulse speed", String.valueOf(c.xhPulseSpeed), rx, zy + 14 + RS, half, RH, null);
            if (d != 0) c.xhPulseSpeed = clamp(c.xhPulseSpeed + d, 1, 20);
            d = stepper("Pulse size", String.valueOf(c.xhPulseAmt), rx, zy + 14 + RS * 2, half, RH, null);
            if (d != 0) c.xhPulseAmt = clamp(c.xhPulseAmt + d, 1, 20);
        }
    }

    private static void resetCrosshair(SnipConfig c) {
        SnipConfig f = new SnipConfig();
        boolean on = c.xhEnabled;
        c.xhShape = f.xhShape; c.xhLength = f.xhLength; c.xhThick = f.xhThick; c.xhGap = f.xhGap;
        c.xhDot = f.xhDot; c.xhDotSize = f.xhDotSize; c.xhR = f.xhR; c.xhG = f.xhG; c.xhB = f.xhB; c.xhAlpha = f.xhAlpha;
        c.xhRainbow = f.xhRainbow; c.xhOutline = f.xhOutline; c.xhOutlineSize = f.xhOutlineSize; c.xhDynamic = f.xhDynamic;
        c.xhOffX = 0; c.xhOffY = 0; c.xhInvert = false;
        c.xhTop = c.xhBottom = c.xhLeft = c.xhRight = true;
        c.xhLenT = c.xhLenB = c.xhLenL = c.xhLenR = -1;
        c.xhGapX = c.xhGapY = c.xhThickH = c.xhThickV = -1;
        c.xhRing = false; c.xhRingRadius = 10; c.xhRingThick = 1;
        c.xhDotCircle = false; c.xhDotCustom = false;
        c.xhOutR = c.xhOutG = c.xhOutB = 0;
        c.xhShadow = false; c.xhPulse = false; c.xhPulseSpeed = 5; c.xhPulseAmt = 3;
        c.xhScale = 100; c.xhRotate = 0;
        c.xhEnabled = on;
    }

    // ----- Combat -----

    private void tabCombat() {
        SnipConfig c = SnipClient.config;
        int half = colW(2);
        int lx = colX(0, 2), rx = colX(1, 2);
        int d;

        header("Auto Totem", lx, cy);
        int y = cy + 14;
        if (toggleRow("Auto Totem", c.autoTotem, lx, y, half, RH, "Keeps a totem of undying in your offhand.")) c.autoTotem = !c.autoTotem;
        d = stepper("Swap delay (ticks)", String.valueOf(c.totemDelay), lx, y + RS, half, RH, "Ticks to wait between swaps.");
        if (d != 0) c.totemDelay = clamp(c.totemDelay + d, 0, 10);
        d = stepper("Only below HP", c.totemHealth == 0 ? "Always" : String.valueOf(c.totemHealth), lx, y + RS * 2, half, RH,
            "0 = always keep a totem equipped, otherwise only when your health is at or below this (20 = full).");
        if (d != 0) c.totemHealth = clamp(c.totemHealth + d, 0, 20);
        text("Totems can be in your hotbar or inventory.", lx + 4, y + RS * 3 + 4, DIM);
        keyLine("Hotkey", "autototem", lx, y + RS * 3 + 22, half);

        header("Auto Crystal", rx, cy);
        y = cy + 14;
        if (toggleRow("Auto Crystal", c.autoCrystal, rx, y, half, RH,
            "Places crystals on obsidian/bedrock near the nearest player and breaks them.")) c.autoCrystal = !c.autoCrystal;
        d = stepper("Place delay (ticks)", String.valueOf(c.crystalPlaceDelay), rx, y + RS, half, RH, null);
        if (d != 0) c.crystalPlaceDelay = clamp(c.crystalPlaceDelay + d, 0, 10);
        d = stepper("Break delay (ticks)", String.valueOf(c.crystalBreakDelay), rx, y + RS * 2, half, RH, null);
        if (d != 0) c.crystalBreakDelay = clamp(c.crystalBreakDelay + d, 0, 10);
        d = stepper("Target range", String.valueOf(c.crystalRange), rx, y + RS * 3, half, RH, "How far away to look for a player to target (blocks).");
        if (d != 0) c.crystalRange = clamp(c.crystalRange + d, 4, 20);
        d = stepper("Stop below HP", String.valueOf(c.crystalMinHealth), rx, y + RS * 4, half, RH, "Auto Crystal pauses when your health is below this.");
        if (d != 0) c.crystalMinHealth = clamp(c.crystalMinHealth + d, 0, 20);
        d = stepper("Min distance from me", String.valueOf(c.crystalSelfDist), rx, y + RS * 5, half, RH, "Never place or break a crystal closer than this to you (blocks).");
        if (d != 0) c.crystalSelfDist = clamp(c.crystalSelfDist + d, 0, 6);
        if (toggleRow("Auto-switch to crystals", c.crystalSwitch, rx, y + RS * 6, half, RH, "Select end crystals in your hotbar if you are not holding one.")) {
            c.crystalSwitch = !c.crystalSwitch;
        }
        keyLine("Hotkey", "autocrystal", rx, y + RS * 7 + 2, half);

        text("These use normal clicks, placements and attacks at the delays above.", cx + 4, cy + ch - 22, DIM);
    }

    private void keyLine(String label, String action, int x, int y, int w) {
        text(label, x + 4, y + 6, WHITE);
        keyButton(action, x + w - 110, y, 110, RH);
    }

    // ----- Builder -----

    private void tabBuilder() {
        SnipConfig c = SnipClient.config;
        Minecraft mc = Minecraft.getInstance();
        buildPage = subtabs(buildPage, "Generate & run", "Import & position");
        int y0 = cy + 26;
        int half = colW(2);
        int lx = colX(0, 2), rx = colX(1, 2);
        int d;

        if (buildPage == 0) {
            if (toggleRow("Auto Builder", Builder.running(), lx, y0, half, RH, "Start or stop placing blocks from the plan.")) {
                Builder.setRunning(!Builder.running());
            }
            d = stepper("Delay (ticks)", String.valueOf(c.builderDelay), rx, y0, half, RH, "Ticks between placements. Higher is slower.");
            if (d != 0) c.builderDelay = clamp(c.builderDelay + d, 0, 20);

            d = stepper("Shape", Builder.SHAPES[Math.floorMod(c.bShape, Builder.SHAPES.length)], lx, y0 + RS, half, RH,
                "Built-in shapes you can build without importing anything.");
            if (d != 0) c.bShape = Math.floorMod(c.bShape + d, Builder.SHAPES.length);
            d = stepper("Block", Builder.chosenBlockName(c), rx, y0 + RS, half, RH,
                "Presets, or the first block you selected in the Blocks tab (last option).");
            if (d != 0) c.bBlock = Math.floorMod(c.bBlock + d, Builder.blockChoices());

            d = stepper("Width", String.valueOf(c.bSizeX), lx, y0 + RS * 2, half, RH, "For sphere and tower, this is the diameter.");
            if (d != 0) c.bSizeX = clamp(c.bSizeX + d, 1, 64);
            d = stepper("Height", String.valueOf(c.bSizeY), rx, y0 + RS * 2, half, RH, null);
            if (d != 0) c.bSizeY = clamp(c.bSizeY + d, 1, 64);
            d = stepper("Depth", String.valueOf(c.bSizeZ), lx, y0 + RS * 3, half, RH, null);
            if (d != 0) c.bSizeZ = clamp(c.bSizeZ + d, 1, 64);
            if (button("Generate plan", rx, y0 + RS * 3, half, RH, true, "Make a plan from the shape, block and size above.")) {
                String err = Builder.generate(mc, c);
                builderMsg = err == null ? "Plan created. Stand near it and press Auto Builder." : err;
            }

            if (toggleRow("Ghost preview", c.builderGhost, lx, y0 + RS * 4, half, RH, "Show the blocks still to build as coloured boxes.")) c.builderGhost = !c.builderGhost;
            d = stepper("Reach (blocks)", String.format("%.1f", c.builderReach / 10.0), rx, y0 + RS * 4, half, RH, "How far away it will place blocks. Normal reach is 4.5.");
            if (d != 0) c.builderReach = clamp(c.builderReach + d * 5, 30, 60);

            if (button("Clear plan", lx, y0 + RS * 5, half, RH, false, "Forget the current plan.")) {
                Builder.clearPlan();
                builderMsg = "Plan cleared.";
            }
            keyLine("Hotkey", "builder", rx, y0 + RS * 5, half);

            int ty = y0 + RS * 6 + 4;
            text("Plan: " + (Builder.hasPlan() ? Builder.planName() + " (" + Builder.total() + " blocks)" : "none"), cx + 4, ty, WHITE);
            text("Status: " + Builder.status() + (Builder.hasPlan() ? "   " + Builder.doneCount() + "/" + Builder.total() : ""), cx + 4, ty + 12, LIGHT);
            String miss = Builder.missing(mc);
            if (!miss.isEmpty()) text("Need: " + miss, cx + 4, ty + 24, 0xFFFFAA55);
            if (!builderMsg.isEmpty()) text(fit(builderMsg, cw - 8), cx + 4, ty + 36, DIM);
        } else {
            // left: position
            header("Position", lx, y0);
            int y = y0 + 14;
            d = stepper("Rotation", ROT_NAMES[Math.floorMod(c.bRot, 4)], lx, y, half, RH, "Rotate the plan around the origin.");
            if (d != 0) {
                c.bRot = Math.floorMod(c.bRot + d, 4);
                Builder.rebuild(mc, c);
            }
            d = stepper("Offset X", String.valueOf(c.bOffX), lx, y + RS, half, RH, null);
            if (d != 0) {
                c.bOffX = clamp(c.bOffX + d, -128, 128);
                Builder.rebuild(mc, c);
            }
            d = stepper("Offset Y", String.valueOf(c.bOffY), lx, y + RS * 2, half, RH, null);
            if (d != 0) {
                c.bOffY = clamp(c.bOffY + d, -64, 64);
                Builder.rebuild(mc, c);
            }
            d = stepper("Offset Z", String.valueOf(c.bOffZ), lx, y + RS * 3, half, RH, null);
            if (d != 0) {
                c.bOffZ = clamp(c.bOffZ + d, -128, 128);
                Builder.rebuild(mc, c);
            }
            if (button("Set origin here", lx, y + RS * 4, half, RH, true, "Move the plan to 2 blocks in front of you.")) {
                Builder.setOrigin(mc);
                Builder.rebuild(mc, c);
                builderMsg = "Origin set in front of you.";
            }
            text(fit(builderMsg, half), lx + 2, y + RS * 5 + 2, DIM);

            // right: files
            header("Import (.litematic, .schem, .nbt)", rx, y0);
            int perPage = 5;
            int pages = Math.max(1, (fileList.size() + perPage - 1) / perPage);
            filePage = clamp(filePage, 0, pages - 1);
            int fy = y0 + 14;
            int start = filePage * perPage;
            int end = Math.min(fileList.size(), start + perPage);
            if (fileList.isEmpty()) {
                text("No files yet. Put schematics in", rx + 4, fy + 4, LIGHT);
                text(".minecraft/snip-schematics and press Refresh.", rx + 4, fy + 16, LIGHT);
            }
            for (int i = start; i < end; i++) {
                String name = fileList.get(i);
                int ry = fy + (i - start) * RS;
                rrect(rx, ry, half, RH, 0x1CFFFFFF);
                text(fit(name, half - 64), rx + 8, ry + 7, WHITE);
                if (button("Load", rx + half - 54, ry + 2, 50, RH - 4, false, "Load " + name + " as the plan.")) {
                    String err = Builder.loadFile(mc, c, name);
                    builderMsg = err == null ? "Loaded " + name + " (" + Builder.total() + " blocks)." : err;
                }
            }
            int by = fy + perPage * RS + 2;
            if (button("Refresh", rx, by, 64, RH, false, "Rescan the snip-schematics folder.")) fileList = Builder.files();
            if (button("<", rx + half - 70, by, 20, RH, false, null)) filePage = Math.max(0, filePage - 1);
            ctext((filePage + 1) + "/" + pages, rx + half - 36, by + 7, WHITE);
            if (button(">", rx + half - 20, by, 20, RH, false, null)) filePage = Math.min(pages - 1, filePage + 1);
        }
    }

    // ----- Visuals -----

    private void tabVisuals() {
        SnipConfig c = SnipClient.config;
        int half = colW(2);
        int lx = colX(0, 2), rx = colX(1, 2);
        int d;

        if (toggleRow("Finder boxes", c.showBoxes, lx, cy, half, RH, "Colored boxes around flagged chunks.")) c.showBoxes = !c.showBoxes;
        if (toggleRow("Tracer lines", c.tracers, lx, cy + RS, half, RH, "Lines from you to every box that is drawn.")) c.tracers = !c.tracers;
        if (toggleRow("HUD nearest-find line", c.hud, lx, cy + RS * 2, half, RH, "Closest find at the top-left of your screen.")) c.hud = !c.hud;
        if (toggleRow("Chat alerts", c.chatAlerts, lx, cy + RS * 3, half, RH, "Coordinates in chat when a finder flags something.")) c.chatAlerts = !c.chatAlerts;

        d = stepper("Box opacity", c.boxAlpha + "%", rx, cy, half, RH, "How strong the box fill is.");
        if (d != 0) c.boxAlpha = clamp(c.boxAlpha + d * 5, 5, 80);
        d = stepper("Tracer opacity", c.tracerAlpha + "%", rx, cy + RS, half, RH, "How see-through the lines are.");
        if (d != 0) c.tracerAlpha = clamp(c.tracerAlpha + d * 10, 10, 100);
        d = stepper("Tracer width", String.valueOf(c.tracerWidth), rx, cy + RS * 2, half, RH, "Line thickness.");
        if (d != 0) c.tracerWidth = clamp(c.tracerWidth + d, 1, 5);
        d = stepper("Max boxes per source", String.valueOf(c.maxDraw), rx, cy + RS * 3, half, RH,
            "Boxes and tracers drawn per finder, ESP, block search and builder ghost. Lower if FPS drops.");
        if (d != 0) c.maxDraw = clamp(c.maxDraw + d * 500, 500, 8000);
        d = stepper("Scan speed (ms/tick)", c.budgetMs + " ms", rx, cy + RS * 4, half, RH,
            "Time spent scanning chunks each tick. Higher finds things faster but costs FPS.");
        if (d != 0) c.budgetMs = clamp(c.budgetMs + d, 1, 8);

        text("Boxes and tracers go through walls. Tracers are drawn to every box that is drawn.", cx + 4, cy + RS * 5 + 8, LIGHT);
    }


    // ----- Modules (card grid) -----

    private record Mod(String name, String cat, String tip, java.util.function.BooleanSupplier on, Runnable toggle, int tab) {}

    private static final String[] MOD_CATS = {"All", "Finders", "Visual", "Combat", "HUD", "Utility", "Social"};
    private int cosPage, texPage;

    private List<Mod> mods() {
        SnipConfig c = SnipClient.config;
        Minecraft mc = Minecraft.getInstance();
        List<Mod> l = new ArrayList<>();
        for (Finder f : Finders.ALL) l.add(new Mod(f.title, "Finders", f.description, () -> f.enabled, () -> f.enabled = !f.enabled, T_FINDERS));
        l.add(new Mod("Block Finder", "Finders", "Outline and trace any blocks you pick.", () -> c.blockFinderEnabled, () -> { c.blockFinderEnabled = !c.blockFinderEnabled; BlockSearch.clear(); }, T_BLOCKS));
        l.add(new Mod("ESP", "Visual", "Outlines for chests, spawners, beds and more.", () -> c.espEnabled, () -> c.espEnabled = !c.espEnabled, T_ESP));
        l.add(new Mod("Tracers", "Visual", "Lines to every box that is drawn.", () -> c.tracers, () -> c.tracers = !c.tracers, T_VISUALS));
        l.add(new Mod("Crosshair", "Visual", "Fully custom crosshair.", () -> c.xhEnabled, () -> c.xhEnabled = !c.xhEnabled, T_CROSS));
        l.add(new Mod("Fullbright", "Visual", "See everything in the dark.", () -> c.fullbright, () -> c.fullbright = !c.fullbright, T_EXTRAS));
        l.add(new Mod("Freecam", "Utility", "Fly the camera through walls.", Freecam::active, () -> Freecam.toggle(mc), T_CAMERA));
        l.add(new Mod("Zoom", "Utility", "Hold a key to zoom.", () -> c.zoomEnabled, () -> c.zoomEnabled = !c.zoomEnabled, T_EXTRAS));
        l.add(new Mod("Death Position", "Utility", "Remember where you died.", () -> c.deathPos, () -> c.deathPos = !c.deathPos, T_EXTRAS));
        l.add(new Mod("Auto Builder", "Utility", "Builds a shape or schematic.", Builder::running, () -> Builder.setRunning(!Builder.running()), T_BUILD));
        l.add(new Mod("Route Recorder", "Utility", "Record and replay your path.", Routes::recording, () -> { if (Routes.recording()) Routes.stopRecording(); else Routes.startRecording(mc); }, T_COS));
        l.add(new Mod("Auto Totem", "Combat", "Keeps a totem in your offhand.", () -> c.autoTotem, () -> c.autoTotem = !c.autoTotem, T_COMBAT));
        l.add(new Mod("Auto Crystal", "Combat", "Places and breaks crystals.", () -> c.autoCrystal, () -> c.autoCrystal = !c.autoCrystal, T_COMBAT));
        l.add(new Mod("HUD Widgets", "HUD", "FPS, coordinates, armor and more.", () -> c.hudMaster, () -> c.hudMaster = !c.hudMaster, T_HUD));
        l.add(new Mod("Minimap", "HUD", "Top-down map of your surroundings.", () -> c.mmOn, () -> c.mmOn = !c.mmOn, T_HUD));
        l.add(new Mod("Emotes", "Social", "Emote wheel on a hotkey.", () -> c.emotesOn, () -> c.emotesOn = !c.emotesOn, T_COS));
        l.add(new Mod("Hit Marker", "Combat", "Marker and sounds when you hit or kill.", () -> c.hitMarker, () -> c.hitMarker = !c.hitMarker, T_HELP));
        l.add(new Mod("Block Outline", "Visual", "Custom outline on the block you look at.", () -> c.boOn, () -> c.boOn = !c.boOn, T_HELP));
        l.add(new Mod("Damage Tint", "Visual", "Screen flash when you take damage.", () -> c.dmgTint, () -> c.dmgTint = !c.dmgTint, T_HELP));
        l.add(new Mod("TNT Timer", "Utility", "Countdown above lit TNT.", () -> c.tntTimer, () -> c.tntTimer = !c.tntTimer, T_HELP));
        l.add(new Mod("Inventory Search", "Utility", "Ctrl+F in any inventory.", () -> c.invSearch, () -> c.invSearch = !c.invSearch, T_HELP));
        l.add(new Mod("Shulker Peek", "Utility", "See inside shulkers on hover.", () -> c.shulkerPeek, () -> c.shulkerPeek = !c.shulkerPeek, T_HELP));
        l.add(new Mod("Sounds", "Utility", "Menu, hit, kill and warning sounds.", () -> c.sndOn, () -> c.sndOn = !c.sndOn, T_SOUNDS));
        l.add(new Mod("3D Cosmetics", "Social", "Hats, pets, capes and auras.", () -> c.cos3d, () -> c.cos3d = !c.cos3d, T_COS));
        l.add(new Mod("Particle Cosmetics", "Social", "Halo, wings, orbs and trails.", () -> c.cosOn, () -> c.cosOn = !c.cosOn, T_COS));
        return l;
    }

    private void tabModules() {
        SnipConfig c = SnipClient.config;
        c.modCat = subtabs(clamp(c.modCat, 0, MOD_CATS.length - 1), MOD_CATS);
        String cat = MOD_CATS[c.modCat];
        int cols = cw >= 460 ? 3 : 2;
        int gap = 6;
        int cardW = (cw - gap * (cols - 1)) / cols;
        int cardH = 50;
        int n = 0;
        for (Mod m : mods()) {
            if (!cat.equals("All") && !m.cat().equals(cat)) continue;
            int x = cx + (n % cols) * (cardW + gap);
            int y = cy + 28 + (n / cols) * (cardH + gap);
            n++;
            boolean on = m.on().getAsBoolean();
            boolean over = hov(x, y, cardW, cardH);
            rrect(x, y, cardW, cardH, over ? 0x30FFFFFF : 0x1CFFFFFF);
            if (on) g.fill(x + 3, y + 8, x + 5, y + cardH - 8, acc);
            text(fit(m.name(), cardW - 16), x + 10, y + 6, on ? WHITE : LIGHT);
            text(fit(m.cat(), cardW - 16), x + 10, y + 18, DIM);

            int bw = 46, bh = 16, by = y + cardH - bh - 6;
            boolean bo = hov(x + 10, by, bw, bh);
            rrect(x + 10, by, bw, bh, on ? a(acc, bo ? 0xEE : 0xBB) : (bo ? 0x55FFFFFF : 0x30FFFFFF));
            ctext(on ? "ON" : "OFF", x + 10 + bw / 2, by + 4, WHITE);
            int gx = x + cardW - 24, gh = 16;
            boolean go = hov(gx, by, 18, gh);
            rrect(gx, by, 18, gh, go ? a(acc, 0x99) : 0x26FFFFFF);
            g.fill(gx + 4, by + 4, gx + 14, by + 5, WHITE);
            g.fill(gx + 4, by + 7, gx + 14, by + 8, WHITE);
            g.fill(gx + 4, by + 10, gx + 14, by + 11, WHITE);
            if (over) setTip(L.t(m.tip()) + "  (" + L.t("gear = settings") + ")");
            if (clk(x + 10, by, bw, bh)) {
                m.toggle().run();
            } else if (clk(gx, by, 18, gh)) {
                tab = m.tab();
                scroll = 0;
            }
        }
        track(cy + 28 + ((n + cols - 1) / cols) * (cardH + gap));
    }

    // ----- Cosmetics -----

    private void tabCosmetics() {
        SnipConfig c = SnipClient.config;
        cosPage = subtabs(cosPage, "Particles", "3D items", "Emotes", "Routes");
        int y0 = cy + 26;
        int half = colW(2);
        int lx = colX(0, 2), rx = colX(1, 2);
        int d;
        Minecraft mc = Minecraft.getInstance();

        if (cosPage == 0) {
            if (toggleRow("Particle cosmetics", c.cosOn, lx, y0, half, RH, "Particle effects around you. Only you see them (third person or freecam).")) c.cosOn = !c.cosOn;
            if (toggleRow("Halo", c.cosHalo, lx, y0 + RS, half, RH, "A ring above your head.")) c.cosHalo = !c.cosHalo;
            if (toggleRow("Wings", c.cosWings, lx, y0 + RS * 2, half, RH, "Two wings of particles behind you.")) c.cosWings = !c.cosWings;
            if (toggleRow("Orbiting orbs", c.cosOrbs, lx, y0 + RS * 3, half, RH, "Orbs circling your body.")) c.cosOrbs = !c.cosOrbs;
            if (toggleRow("Trail", c.cosTrail, lx, y0 + RS * 4, half, RH, "Particles behind your feet while you move.")) c.cosTrail = !c.cosTrail;
            if (toggleRow("Aura", c.cosAura, lx, y0 + RS * 5, half, RH, "Particles drifting around your body.")) c.cosAura = !c.cosAura;
            d = stepper("Particle", Cosmetics.PARTICLE_NAMES[Math.floorMod(c.cosParticle, Cosmetics.PARTICLE_NAMES.length)], rx, y0, half, RH, null);
            if (d != 0) c.cosParticle = Math.floorMod(c.cosParticle + d, Cosmetics.PARTICLE_NAMES.length);
            d = stepper("Amount", String.valueOf(c.cosDensity), rx, y0 + RS, half, RH, "Particles per effect. Higher costs FPS.");
            if (d != 0) c.cosDensity = clamp(c.cosDensity + d, 1, 8);
            d = stepper("Size", String.valueOf(c.cosSize), rx, y0 + RS * 2, half, RH, null);
            if (d != 0) c.cosSize = clamp(c.cosSize + d, 2, 12);
            d = stepper("Spin speed", String.valueOf(c.cosSpeed), rx, y0 + RS * 3, half, RH, null);
            if (d != 0) c.cosSpeed = clamp(c.cosSpeed + d, 1, 12);
            if (toggleRow("Only in third person", c.cosThirdOnly, rx, y0 + RS * 4, half, RH, "Hide them in first person so they never block your view.")) c.cosThirdOnly = !c.cosThirdOnly;
            keyLine("Hotkey", "cosmetics", rx, y0 + RS * 5, half);
            text("Skin and cape changing is not possible from a client-only mod without game hooks.", lx + 4, y0 + RS * 6 + 6, DIM);
        } else if (cosPage == 1) {
            if (toggleRow("3D cosmetics", c.cos3d, lx, y0, half, RH, "Hats, face items, pets, capes and auras. Only you see them (third person or freecam).")) c.cos3d = !c.cos3d;
            d = stepper("Hat", Cosmetics3D.HATS[Math.floorMod(c.cosHat, Cosmetics3D.HATS.length)], lx, y0 + RS, half, RH, null);
            if (d != 0) c.cosHat = Math.floorMod(c.cosHat + d, Cosmetics3D.HATS.length);
            d = stepper("Face", Cosmetics3D.FACES[Math.floorMod(c.cosFace, Cosmetics3D.FACES.length)], lx, y0 + RS * 2, half, RH, null);
            if (d != 0) c.cosFace = Math.floorMod(c.cosFace + d, Cosmetics3D.FACES.length);
            d = stepper("Shoulder pet", Cosmetics3D.PETS[Math.floorMod(c.cosPet, Cosmetics3D.PETS.length)], lx, y0 + RS * 3, half, RH, null);
            if (d != 0) c.cosPet = Math.floorMod(c.cosPet + d, Cosmetics3D.PETS.length);
            d = stepper("Pet side", c.cosPetSide == 0 ? "Right" : "Left", lx, y0 + RS * 4, half, RH, null);
            if (d != 0) c.cosPetSide = 1 - c.cosPetSide;
            d = stepper("Cape", Cosmetics3D.CAPES[Math.floorMod(c.cosCape, Cosmetics3D.CAPES.length)], rx, y0, half, RH, "A swaying cape made of panels.");
            if (d != 0) c.cosCape = Math.floorMod(c.cosCape + d, Cosmetics3D.CAPES.length);
            d = stepper("Aura", Cosmetics3D.RINGS[Math.floorMod(c.cosRing, Cosmetics3D.RINGS.length)], rx, y0 + RS, half, RH, null);
            if (d != 0) c.cosRing = Math.floorMod(c.cosRing + d, Cosmetics3D.RINGS.length);
            c.cosColA = colorStepper("Main colour", c.cosColA, rx, y0 + RS * 2, half, null);
            c.cosColB = colorStepper("Second colour", c.cosColB, rx, y0 + RS * 3, half, null);
            text("Skins and capes from skin websites cannot be loaded here.", lx + 4, y0 + RS * 5 + 4, DIM);
            text("These 3D items are built into SniP, and only you can see them.", lx + 4, y0 + RS * 6, DIM);
        } else if (cosPage == 2) {
            if (toggleRow("Emotes", c.emotesOn, lx, y0, half, RH, "Emotes use normal movements, so other players see them.")) c.emotesOn = !c.emotesOn;
            keyLine("Wheel (hold)", "emotes", lx, y0 + RS, half);
            text("Hold the wheel key, move toward an emote, let go.", lx + 4, y0 + RS * 2 + 4, LIGHT);
            header("Try one", lx, y0 + RS * 3);
            int bw = (half - 4) / 2;
            for (int i = 0; i < Emotes.NAMES.length; i++) {
                int bx = lx + (i % 2) * (bw + 4), by = y0 + RS * 3 + 14 + (i / 2) * RS;
                if (button(Emotes.NAMES[i], bx, by, bw, RH, false, "Play this emote now.")) {
                    mc.setScreen(null);
                    Emotes.start(mc, i);
                }
            }
            header("Direct hotkeys", rx, y0);
            for (int i = 0; i < Emotes.NAMES.length; i++) {
                int by = y0 + 14 + i * 24;
                text(Emotes.NAMES[i], rx + 4, by + 6, WHITE);
                keyButton("emote:" + i, rx + half - 110, by, 110, 20);
            }
        } else {
            if (button(Routes.recording() ? "Stop recording" : "Record route", lx, y0, half, RH, Routes.recording(), "Records where you walk, fly or look.")) {
                if (Routes.recording()) Routes.stopRecording();
                else Routes.startRecording(mc);
            }
            if (button(Routes.playing() ? "Stop replay" : "Play route", lx, y0 + RS, half, RH, Routes.playing(), "A marker follows the recorded path.")) {
                if (Routes.playing()) Routes.stopPlaying();
                else Routes.play();
            }
            if (button("Clear route", lx, y0 + RS * 2, half, RH, false, null)) Routes.clear();
            if (toggleRow("Show route line", c.routeShow, lx, y0 + RS * 3, half, RH, "Boxes along the route, through walls.")) c.routeShow = !c.routeShow;
            d = stepper("Replay speed", c.routeSpeed + "x", lx, y0 + RS * 4, half, RH, null);
            if (d != 0) c.routeSpeed = clamp(c.routeSpeed + d, 1, 8);
            text(fit(Routes.status.isEmpty() ? "Ready" : Routes.status, half), lx + 4, y0 + RS * 5 + 4, LIGHT);

            header("Slots", rx, y0);
            for (int i = 1; i <= Routes.SLOTS; i++) {
                int by = y0 + 14 + (i - 1) * RS;
                int bw = (half - 8) / 2;
                if (button("Save " + i, rx, by, bw, RH, false, "Save the current route to slot " + i + ".")) Routes.save(i);
                if (button(Routes.hasSlot(i) ? "Load " + i : "Slot " + i + " empty", rx + bw + 8, by, bw, RH, false, null)) Routes.load(i);
            }
            keyLine("Record key", "route:rec", rx, y0 + 14 + RS * 3 + 4, half);
            keyLine("Play key", "route:play", rx, y0 + 14 + RS * 4 + 4, half);
            text("This records your path, not the world around it.", rx + 4, y0 + 14 + RS * 5 + 8, DIM);
        }
    }


    // ----- Sounds -----

    private static final String[] COLOR_NAMES = {"White", "Red", "Orange", "Yellow", "Green", "Cyan", "Blue", "Purple", "Pink", "Black",
        "Gold", "Hot pink", "Mint", "Navy"};
    private static final int[] COLOR_VALUES = {0xFFFFFF, 0xFF4040, 0xFF9A2E, 0xFFE83C, 0x55FF77, 0x55FFFF, 0x4D7CFF, 0xB066FF, 0xFF66D9, 0x202020,
        0xFFD54A, 0xFF6EC7, 0x7CFFC8, 0x1E2F6B};

    private int colorIndex(int rgb) {
        int best = 0;
        long bd = Long.MAX_VALUE;
        for (int i = 0; i < COLOR_VALUES.length; i++) {
            int v = COLOR_VALUES[i];
            long dr = ((rgb >> 16) & 255) - ((v >> 16) & 255), dg = ((rgb >> 8) & 255) - ((v >> 8) & 255), db = (rgb & 255) - (v & 255);
            long dd = dr * dr + dg * dg + db * db;
            if (dd < bd) {
                bd = dd;
                best = i;
            }
        }
        return best;
    }

    /** A stepper that cycles through colour names; returns the new colour (or the same one). */
    private int colorStepper(String label, int rgb, int x, int y, int w, String tip) {
        int i = colorIndex(rgb);
        int d = stepper(label, COLOR_NAMES[i], x, y, w, RH, tip);
        if (d != 0) return COLOR_VALUES[Math.floorMod(i + d, COLOR_VALUES.length)];
        // little swatch so the colour can be seen
        rrect(x + w - 108, y + 6, 8, RH - 12, 0xFF000000 | rgb);
        return rgb;
    }

    private void tabSounds() {
        SnipConfig c = SnipClient.config;
        int half = colW(2);
        int lx = colX(0, 2), rx = colX(1, 2);
        int d;

        header("Sounds", lx, cy);
        if (toggleRow("Client sounds", c.sndOn, lx, cy + 14, half, RH, "Master switch for every sound below.")) c.sndOn = !c.sndOn;
        d = stepper("Volume", c.sndVol + "%", rx, cy + 14, half, RH, null);
        if (d != 0) c.sndVol = clamp(c.sndVol + d * 10, 0, 100);

        for (int i = 0; i < Sounds.EVENTS.length; i++) {
            int y = cy + 14 + RS * (1 + i * 2) + 6;
            if (toggleRow(Sounds.EVENTS[i], c.sndEn[i], lx, y, half, RH, null)) c.sndEn[i] = !c.sndEn[i];
            d = stepper("Sound", Sounds.CHOICES[Math.floorMod(c.sndSel[i], Sounds.CHOICES.length)][0], rx, y, half, RH, null);
            if (d != 0) {
                c.sndSel[i] = Math.floorMod(c.sndSel[i] + d, Sounds.CHOICES.length);
                Sounds.playRaw(c.sndSel[i], c.sndPitch[i] / 100f);
            }
            d = stepper("Pitch", c.sndPitch[i] + "%", lx, y + RS, half, RH, "Lower is deeper, higher is sharper.");
            if (d != 0) c.sndPitch[i] = clamp(c.sndPitch[i] + d * 10, 50, 200);
            if (button("Test", rx, y + RS, half, RH, false, "Play it now.")) Sounds.playRaw(c.sndSel[i], c.sndPitch[i] / 100f);
        }

        int fy = cy + 14 + RS * (1 + Sounds.EVENTS.length * 2) + 14;
        header("Menu effects", lx, fy);
        if (toggleRow("Click ripple", c.fxRipple, lx, fy + 14, half, RH, "A ring spreads out where you click.")) c.fxRipple = !c.fxRipple;
        if (toggleRow("Glow follows mouse", c.fxGlow, rx, fy + 14, half, RH, "A soft light under your mouse on buttons.")) c.fxGlow = !c.fxGlow;
        d = stepper("Glow size", String.valueOf(c.fxGlowSize), lx, fy + 14 + RS, half, RH, null);
        if (d != 0) c.fxGlowSize = clamp(c.fxGlowSize + d * 8, 16, 96);
    }

    // ----- Helpers -----

    private static final String[] HM_STYLES = {"X", "Plus", "Dots"};
    private static final String[] BO_STYLES = {"Edges", "Filled", "Both"};

    private void tabHelpers() {
        SnipConfig c = SnipClient.config;
        int half = colW(2);
        int lx = colX(0, 2), rx = colX(1, 2);
        int d;
        int y = cy;

        header("Combat feedback", lx, y);
        if (toggleRow("Hit marker", c.hitMarker, lx, y + 14, half, RH, "A marker around the crosshair when you hit something.")) c.hitMarker = !c.hitMarker;
        d = stepper("Marker style", HM_STYLES[Math.floorMod(c.hmStyle, 3)], rx, y + 14, half, RH, null);
        if (d != 0) c.hmStyle = Math.floorMod(c.hmStyle + d, 3);
        d = stepper("Marker size", String.valueOf(c.hmSize), lx, y + 14 + RS, half, RH, null);
        if (d != 0) c.hmSize = clamp(c.hmSize + d, 3, 16);
        d = stepper("Marker time", c.hmTime + " ms", rx, y + 14 + RS, half, RH, null);
        if (d != 0) c.hmTime = clamp(c.hmTime + d * 50, 100, 1000);
        c.hmColor = colorStepper("Hit colour", c.hmColor, lx, y + 14 + RS * 2, half, null);
        c.hmKillColor = colorStepper("Kill colour", c.hmKillColor, rx, y + 14 + RS * 2, half, null);
        text("Hit and kill sounds are set on the Sounds tab.", lx + 4, y + 14 + RS * 3 + 4, DIM);

        y += 14 + RS * 4;
        header("Low health and damage", lx, y);
        if (toggleRow("Low health warning", c.lowHp, lx, y + 14, half, RH, "Red pulsing edges and a warning sound when you are low.")) c.lowHp = !c.lowHp;
        d = stepper("Warn at", (c.lowHpAt / 2.0) + " hearts", rx, y + 14, half, RH, null);
        if (d != 0) c.lowHpAt = clamp(c.lowHpAt + d * 2, 2, 18);
        if (toggleRow("Damage tint", c.dmgTint, lx, y + 14 + RS, half, RH, "The screen flashes a colour when you take damage.")) c.dmgTint = !c.dmgTint;
        c.dmgColor = colorStepper("Tint colour", c.dmgColor, rx, y + 14 + RS, half, null);
        d = stepper("Tint strength", c.dmgAlpha + "%", lx, y + 14 + RS * 2, half, RH, null);
        if (d != 0) c.dmgAlpha = clamp(c.dmgAlpha + d * 5, 5, 90);
        d = stepper("Tint time", c.dmgTime + " ms", rx, y + 14 + RS * 2, half, RH, null);
        if (d != 0) c.dmgTime = clamp(c.dmgTime + d * 50, 100, 1500);

        y += 14 + RS * 3 + 8;
        header("Block outline", lx, y);
        if (toggleRow("Block outline", c.boOn, lx, y + 14, half, RH, "Draws an outline on the block you are looking at (on top of the normal one).")) c.boOn = !c.boOn;
        d = stepper("Style", BO_STYLES[Math.floorMod(c.boStyle, 3)], rx, y + 14, half, RH, null);
        if (d != 0) c.boStyle = Math.floorMod(c.boStyle + d, 3);
        c.boColor = colorStepper("Colour", c.boColor, lx, y + 14 + RS, half, null);
        d = stepper("Opacity", c.boAlpha + "%", rx, y + 14 + RS, half, RH, null);
        if (d != 0) c.boAlpha = clamp(c.boAlpha + d * 10, 10, 100);
        d = stepper("Thickness", String.valueOf(c.boThick), lx, y + 14 + RS * 2, half, RH, null);
        if (d != 0) c.boThick = clamp(c.boThick + d, 1, 12);
        if (toggleRow("Rainbow", c.boRainbow, rx, y + 14 + RS * 2, half, RH, null)) c.boRainbow = !c.boRainbow;
        if (toggleRow("Pulse", c.boPulse, lx, y + 14 + RS * 3, half, RH, null)) c.boPulse = !c.boPulse;

        y += 14 + RS * 4 + 8;
        header("Helpers", lx, y);
        if (toggleRow("TNT timer", c.tntTimer, lx, y + 14, half, RH, "Shows the time left on lit TNT.")) c.tntTimer = !c.tntTimer;
        if (toggleRow("Portal screens", c.portalScreens, rx, y + 14, half, RH, "Inventory, chat and menus stay open while you stand in a nether portal.")) c.portalScreens = !c.portalScreens;
        if (toggleRow("Hotbar scroll stop", c.hotbarStop, lx, y + 14 + RS, half, RH, "Scrolling stops at slot 1 and slot 9 instead of wrapping around.")) c.hotbarStop = !c.hotbarStop;
        d = stepper("Low fire", c.fireLow == 0 ? "Off" : c.fireLow + "%", rx, y + 14 + RS, half, RH, "Moves the burning overlay down so you can see.");
        if (d != 0) c.fireLow = clamp(c.fireLow + d * 10, 0, 100);
        if (toggleRow("Inventory search", c.invSearch, lx, y + 14 + RS * 2, half, RH, "Press Ctrl+F in a chest or your inventory and type an item name.")) c.invSearch = !c.invSearch;
        if (toggleRow("Shulker peek", c.shulkerPeek, rx, y + 14 + RS * 2, half, RH, "Hover a shulker box in an inventory to see what is inside.")) c.shulkerPeek = !c.shulkerPeek;
        if (toggleRow("Enchantment info", c.enchDesc, lx, y + 14 + RS * 3, half, RH, "Adds a short description under each enchantment in item tooltips.")) c.enchDesc = !c.enchDesc;
        keyLine("Stopwatch start / stop", "sw:toggle", rx, y + 14 + RS * 3, half);
        keyLine("Stopwatch reset", "sw:reset", lx, y + 14 + RS * 4, half);
        text("Show the stopwatch, CPS, pearl timer and more on the HUD tab.", lx + 4, y + 14 + RS * 5 + 2, DIM);
    }

    // ----- Textures -----

    private void tabTextures() {
        SnipConfig c = SnipClient.config;
        Minecraft mc = Minecraft.getInstance();
        int half = colW(2);
        int lx = colX(0, 2), rx = colX(1, 2);
        int d;

        header("Effect", lx, cy);
        d = stepper("Effect", Textures.MODES[Math.floorMod(c.texMode, Textures.MODES.length)], lx, cy + 14, half, RH, "Tint, colorize, grayscale, invert, brighten, darken, solid or rainbow shift.");
        if (d != 0) c.texMode = Math.floorMod(c.texMode + d, Textures.MODES.length);
        d = stepper("Red", String.valueOf(c.texR), lx, cy + 14 + RS, half, RH, null);
        if (d != 0) c.texR = clamp(c.texR + d * 15, 0, 255);
        d = stepper("Green", String.valueOf(c.texG), lx, cy + 14 + RS * 2, half, RH, null);
        if (d != 0) c.texG = clamp(c.texG + d * 15, 0, 255);
        d = stepper("Blue", String.valueOf(c.texB), lx, cy + 14 + RS * 3, half, RH, null);
        if (d != 0) c.texB = clamp(c.texB + d * 15, 0, 255);
        d = stepper("Strength", c.texStrength + "%", lx, cy + 14 + RS * 4, half, RH, "How strongly the effect replaces the original colours.");
        if (d != 0) c.texStrength = clamp(c.texStrength + d * 10, 10, 100);
        rrect(lx, cy + 14 + RS * 5, half, 14, 0xFF000000 | Colors.rgb(c.texR, c.texG, c.texB));

        text(c.blocks.size() + " blocks picked in the Blocks tab, " + c.texEnts.size() + " entities picked.", lx + 4, cy + 14 + RS * 5 + 22, LIGHT);
        if (button("Build and apply pack", lx, cy + 14 + RS * 6 + 4, half, RH, true,
            "Recolours the picked textures into resourcepacks/SniP Custom.zip and switches it on.")) {
            Textures.status = Textures.build(mc, c);
        }
        if (button("Turn pack off", lx, cy + 14 + RS * 7 + 4, (half - 4) / 2, RH, false, null)) Textures.status = Textures.enable(mc, false);
        if (button("Pick blocks...", lx + (half - 4) / 2 + 4, cy + 14 + RS * 7 + 4, (half - 4) / 2, RH, false, "Go to the Blocks tab to select blocks.")) {
            tab = T_BLOCKS;
            scroll = 0;
        }
        text(fit(Textures.status.isEmpty() ? "Pack saved to your resourcepacks folder." : Textures.status, half * 2 + 8), lx + 4, cy + 14 + RS * 8 + 8, LIGHT);

        // entity picker
        List<String> ents = Textures.entities(mc);
        header("Entities", rx, cy);
        int rows = 8;
        int per = rows * 2;
        int pages = Math.max(1, (ents.size() + per - 1) / per);
        texPage = clamp(texPage, 0, pages - 1);
        int cw2 = (half - 4) / 2;
        for (int i = texPage * per; i < Math.min(ents.size(), texPage * per + per); i++) {
            String nm = ents.get(i);
            int idx = i - texPage * per;
            int x = rx + (idx % 2) * (cw2 + 4), y = cy + 14 + (idx / 2) * 22;
            boolean sel = c.texEnts.contains(nm);
            if (button(nm.replace('_', ' '), x, y, cw2, 20, sel, "Click to " + (sel ? "unselect" : "select") + " " + nm)) {
                if (sel) c.texEnts.remove(nm);
                else c.texEnts.add(nm);
            }
        }
        int py = cy + 14 + rows * 22 + 2;
        if (button("<", rx, py, 24, 20, false, null)) texPage = Math.max(0, texPage - 1);
        ctext((texPage + 1) + "/" + pages, rx + half / 2, py + 6, WHITE);
        if (button(">", rx + half - 24, py, 24, 20, false, null)) texPage = Math.min(pages - 1, texPage + 1);
        if (button("Clear entities", rx, py + 24, half, 20, false, null)) c.texEnts.clear();
    }

    // ----- Extras -----

    private void tabExtras() {
        SnipConfig c = SnipClient.config;
        int half = colW(2);
        int lx = colX(0, 2), rx = colX(1, 2);
        int d;

        header("View", lx, cy);
        if (toggleRow("Fullbright", c.fullbright, lx, cy + 14, half, RH, "Night vision effect on your client, so everything is bright.")) c.fullbright = !c.fullbright;
        keyLine("Hotkey", "fullbright", lx, cy + 14 + RS, half);

        d = stepper("Invisible armor", ArmorHider.MODES[Math.floorMod(c.armorHide, ArmorHider.MODES.length)], lx, cy + 14 + RS * 2, half, RH,
            "Hides worn armor on your screen only. Only mine hides your own armor (visible in third person and freecam); Everyone hides all players' armor.");
        if (d != 0) c.armorHide = Math.floorMod(c.armorHide + d, ArmorHider.MODES.length);
        keyLine("Cycle armor key", "armorcycle", lx, cy + 14 + RS * 3, half);
        text(fit(ArmorHider.status(), half), lx + 4, cy + 14 + RS * 4 - 2, DIM);

        header("Zoom (hold the key)", lx, cy + 14 + RS * 4 + 12);
        int zy = cy + 14 + RS * 4 + 26;
        if (toggleRow("Zoom enabled", c.zoomEnabled, lx, zy, half, RH, "Hold the zoom key to zoom in.")) c.zoomEnabled = !c.zoomEnabled;
        d = stepper("Strength", String.format(java.util.Locale.ROOT, "%.1fx", c.zoomStrength / 10.0), lx, zy + RS, half, RH, "How far it zooms (up to 100x). You can also scroll the mouse wheel while holding the zoom key.");
        if (d != 0) {
            int next = (int) Math.round(c.zoomStrength * (d > 0 ? 1.25 : 0.8));
            if (next == c.zoomStrength) next += d;
            c.zoomStrength = clamp(next, 11, Modules.MAX_ZOOM);
        }
        if (toggleRow("Smooth", c.zoomSmooth, lx, zy + RS * 2, half, RH, "Ease in and out instead of snapping.")) c.zoomSmooth = !c.zoomSmooth;
        keyLine("Zoom key", "zoom", lx, zy + RS * 3, half);
        if (toggleRow("Mouse wheel zoom", c.zoomScroll, lx, zy + RS * 4, half, RH, "Scroll while holding the zoom key to zoom more or less. Your hotbar does not scroll.")) c.zoomScroll = !c.zoomScroll;
        if (toggleRow("Slower mouse", c.zoomSens, lx, zy + RS * 5, half, RH, "Lowers mouse sensitivity while zoomed.")) c.zoomSens = !c.zoomSens;

        header("Death position", rx, cy);
        if (toggleRow("Remember where I died", c.deathPos, rx, cy + 14, half, RH, "Saves your death point.")) c.deathPos = !c.deathPos;
        if (toggleRow("Tell me in chat", c.deathChat, rx, cy + 14 + RS, half, RH, null)) c.deathChat = !c.deathChat;
        if (toggleRow("Line to death spot", c.deathTracer, rx, cy + 14 + RS * 2, half, RH, "Tracer and box at the place you died.")) c.deathTracer = !c.deathTracer;
        if (toggleRow("Show on HUD", c.deathHud, rx, cy + 14 + RS * 3, half, RH, null)) c.deathHud = !c.deathHud;
        if (toggleRow("Screenshot when I die", c.shotOnDeath, rx, cy + 14 + RS * 4, half, RH, "Saves a screenshot at the moment of death.")) c.shotOnDeath = !c.shotOnDeath;
        if (c.hasDeath) text(fit("Last: " + (int) c.deathX + ", " + (int) c.deathY + ", " + (int) c.deathZ + " (" + c.deathDim + ")", half), rx + 4, cy + 14 + RS * 5 + 4, LIGHT);

        header("Screenshot", rx, cy + 14 + RS * 6 + 4);
        if (button("Take screenshot now", rx, cy + 14 + RS * 6 + 18, half, RH, false, "Saved to your screenshots folder like F2.")) {
            Minecraft.getInstance().setScreen(null);
            Modules.screenshot(Minecraft.getInstance());
        }
        keyLine("Hotkey", "screenshot", rx, cy + 14 + RS * 7 + 18, half);

        int by = cy + 14 + RS * 10 + 36;
        header("Instant chat commands (no typing, sent at once)", lx, by);
        String[] cmds = {"rtp", "ah", "friends", "home", "sell"};
        for (int i = 0; i < cmds.length; i++) {
            int x = colX(i % 2, 2);
            int y = by + 14 + (i / 2) * RS;
            text("/" + cmds[i], x + 4, y + 6, WHITE);
            keyButton("cmd:" + cmds[i], x + half - 110, y, 110, RH);
        }
        int ry = by + 14 + 3 * RS + 6;
        header("Refresh keys", lx, ry);
        keyLine("Sus chunks", "refresh:sus", lx, ry + 14, half);
        keyLine("Block finder", "refresh:blocks", rx, ry + 14, half);
        keyLine("Everything", "refresh:all", lx, ry + 14 + RS, half);

        int wy = ry + 14 + RS * 2 + 8;
        header("Waypoints (box + line, only in the dimension you saved them)", lx, wy);
        if (toggleRow("Show waypoints", c.wpShow, lx, wy + 14, half, RH, null)) c.wpShow = !c.wpShow;
        keyLine("Add waypoint here", "wp:add", rx, wy + 14, half);
        keyLine("Copy my coordinates", "wp:copy", lx, wy + 14 + RS, half);
        if (button("Add waypoint now", rx, wy + 14 + RS, half, RH, false, "Saves your current position.") && Minecraft.getInstance().player != null) Hotkeys.fire("wp:add", Minecraft.getInstance(), c);
        int removeAt = -1;
        for (int i = 0; i < c.waypoints.size(); i++) {
            SnipConfig.Wp wp = c.waypoints.get(i);
            int y = wy + 14 + RS * (2 + i);
            text(fit(wp.name + "  " + (int) wp.x + " " + (int) wp.y + " " + (int) wp.z + " (" + wp.dim + ")", half), lx + 4, y + 6, LIGHT);
            if (button("Delete", rx, y, 60, RH, false, null)) removeAt = i;
        }
        if (removeAt >= 0) {
            c.waypoints.remove(removeAt);
            c.save();
        }
    }

    // ----- HUD -----

    private void tabHud() {
        SnipConfig c = SnipClient.config;
        int half = colW(2);
        int lx = colX(0, 2), rx = colX(1, 2);
        int d;

        if (toggleRow("HUD widgets", c.hudMaster, lx, cy, half, RH, "Master switch for everything below. They only show outside menus.")) c.hudMaster = !c.hudMaster;
        if (button("Open HUD editor (drag items)", lx, cy + RS, half, RH, true, "Move, resize and recolour items directly on your screen.")) {
            Minecraft.getInstance().setScreen(new HudEditor());
        }
        keyLine("Editor hotkey", "hudedit", lx, cy + RS * 2, half);

        header("Items", lx, cy + RS * 3 + 4);
        for (int i = 0; i < Hud.IDS.length; i++) {
            SnipConfig.Widget w = Hud.widget(c, Hud.IDS[i]);
            int x = colX(i % 2, 2);
            int y = cy + RS * 3 + 18 + (i / 2) * RS;
            if (toggleRow(Hud.NAMES[i], w.on, x, y, half, RH, "Click to show or hide. Drag it in the editor.")) w.on = !w.on;
        }

        int my0 = cy + RS * 3 + 18 + ((Hud.IDS.length + 1) / 2) * RS + 6;
        header("Minimap", lx, my0);
        if (toggleRow("Minimap", c.mmOn, lx, my0 + 14, half, RH, "Top-down map of the blocks around you.")) c.mmOn = !c.mmOn;
        d = stepper("Size", c.mmSize + " px", rx, my0 + 14, half, RH, "Width and height of the map.");
        if (d != 0) c.mmSize = clamp(c.mmSize + d * 8, 48, 300);
        d = stepper("Detail / zoom", Minimap.LEVEL_NAMES[clamp(c.mmLevel, 1, Minimap.LEVELS) - 1], lx, my0 + 14 + RS, half, RH,
            "Closer levels draw the real texture of every block. Farther levels show a bigger area.");
        if (d != 0) c.mmLevel = clamp(c.mmLevel - d, 1, Minimap.LEVELS);
        d = stepper("Shape", c.mmShape == 0 ? "Square" : "Circle", rx, my0 + 14 + RS, half, RH, null);
        if (d != 0) c.mmShape = 1 - c.mmShape;
        d = stepper("View", Minimap.MODES[Math.floorMod(c.mmMode, Minimap.MODES.length)], lx, my0 + 14 + RS * 2, half, RH,
            "Auto switches to a cave view when you are underground. Surface always shows the top. Cave always shows your level.");
        if (d != 0) c.mmMode = Math.floorMod(c.mmMode + d, Minimap.MODES.length);
        d = stepper("Corner radius", String.valueOf(c.mmRound), rx, my0 + 14 + RS * 2, half, RH, "Rounded corners of the square map.");
        if (d != 0) c.mmRound = clamp(c.mmRound + d * 2, 0, 40);
        d = stepper("Opacity", c.mmAlpha + "%", lx, my0 + 14 + RS * 3, half, RH, null);
        if (d != 0) c.mmAlpha = clamp(c.mmAlpha + d * 10, 30, 100);
        if (toggleRow("Border", c.mmBorder, rx, my0 + 14 + RS * 3, half, RH, null)) c.mmBorder = !c.mmBorder;
        if (toggleRow("Show finder results", c.mmFinds, lx, my0 + 14 + RS * 4, half, RH, "Dots for sus chunks and other finds.")) c.mmFinds = !c.mmFinds;
        if (toggleRow("Show other players", c.mmPlayers, rx, my0 + 14 + RS * 4, half, RH, null)) c.mmPlayers = !c.mmPlayers;
        if (toggleRow("Coordinates", c.mmCoords, lx, my0 + 14 + RS * 5, half, RH, "Your coordinates under the map.")) c.mmCoords = !c.mmCoords;
        keyLine("Minimap hotkey", "minimap", rx, my0 + 14 + RS * 5, half);
        if (toggleRow("Turn with my view", c.mmRotate, lx, my0 + 14 + RS * 6, half, RH, "Up on the map is where you look.")) c.mmRotate = !c.mmRotate;
        if (toggleRow("Mobs and items", c.mmEnts, rx, my0 + 14 + RS * 6, half, RH, "Dots: red hostile, green animals, cyan villagers, yellow items.")) c.mmEnts = !c.mmEnts;
        if (toggleRow("Chunk lines", c.mmGrid, lx, my0 + 14 + RS * 7, half, RH, "Faint lines on chunk borders (zoomed in).")) c.mmGrid = !c.mmGrid;
        if (toggleRow("Waypoints on map", c.mmWps, rx, my0 + 14 + RS * 7, half, RH, null)) c.mmWps = !c.mmWps;
        if (toggleRow("Fix map colours", c.mmSwapRB, lx, my0 + 14 + RS * 8, half, RH, "Turn on if the map looks blue where it should be orange or red.")) c.mmSwapRB = !c.mmSwapRB;
    }

    // ----- Hotkeys -----

    private void tabHotkeys() {
        int half = colW(2);
        int n = Hotkeys.ACTIONS.size();
        int perCol = (n + 1) / 2;
        for (int i = 0; i < n; i++) {
            Hotkeys.Action act = Hotkeys.ACTIONS.get(i);
            int x = colX(i / perCol, 2);
            int y = cy + (i % perCol) * RS;
            rrect(x, y, half, RH, 0x1CFFFFFF);
            text(fit(act.label(), half - 108), x + 8, y + 7, WHITE);
            keyButton(act.id(), x + half - 98, y + 1, 96, RH - 2);
        }
        text("Click a key box, then press the key you want. Backspace clears it.", cx + 4, cy + perCol * RS + 4, LIGHT);
    }

    // ----- Theme -----

    private void tabTheme() {
        SnipConfig c = SnipClient.config;
        themePage = subtabs(themePage, "Style", "Background", "Layout", "Corners");
        int y0 = cy + 26;
        int half = colW(2);
        int lx = colX(0, 2), rx = colX(1, 2);
        int d;

        if (themePage == 0) {
            header("Presets", lx, y0);
            int bw = (half - 4) / 2;
            for (int i = 0; i < THEME_NAMES.length; i++) {
                int bx = lx + (i % 2) * (bw + 4);
                int by = y0 + 14 + (i / 2) * RS;
                if (button(THEME_NAMES[i], bx, by, bw, RH, false, "Applies the background colours and accent.")) {
                    int[] t = THEME_DATA[i];
                    c.bgR1 = t[0]; c.bgG1 = t[1]; c.bgB1 = t[2];
                    c.bgR2 = t[3]; c.bgG2 = t[4]; c.bgB2 = t[5];
                    c.accentR = t[6]; c.accentG = t[7]; c.accentB = t[8];
                    c.rainbowAccent = false;
                }
            }
            int y = y0 + 14 + RS * 4 + 4;
            d = stepper("Window opacity", c.uiAlpha + "%", lx, y, half, RH, "How see-through the windows are.");
            if (d != 0) c.uiAlpha = clamp(c.uiAlpha + d * 5, 40, 100);
            d = stepper("Outline thickness", c.outlineThick + " px", lx, y + RS, half, RH, "Thickness of window and button outlines.");
            if (d != 0) c.outlineThick = clamp(c.outlineThick + d, 1, 4);
            d = stepper("Logo style", LOGO_STYLES[Math.floorMod(c.logoStyle, LOGO_STYLES.length)], lx, y + RS * 2, half, RH, "30 looks, many of them animated.");
            if (d != 0) c.logoStyle = Math.floorMod(c.logoStyle + d, LOGO_STYLES.length);
            d = stepper("Logo size", String.valueOf(c.logoScale), lx, y + RS * 3, half, RH, null);
            if (d != 0) c.logoScale = clamp(c.logoScale + d, 1, 3);
            d = stepper("Logo font", LOGO_FONTS[Math.floorMod(c.logoFont, LOGO_FONTS.length)], lx, y + RS * 4, half, RH, "Slanted, upright, wide, hollow, 3D, dotted, scanline or bold lettering.");
            if (d != 0) c.logoFont = Math.floorMod(c.logoFont + d, LOGO_FONTS.length);

            header("Accent color", rx, y0);
            for (int i = 0; i < PRESET_ACCENTS.length; i++) {
                int[] p = PRESET_ACCENTS[i];
                int sx = rx + i * ((half - 4) / PRESET_ACCENTS.length + 1);
                int sw2 = (half - 4) / PRESET_ACCENTS.length - 2;
                int col = 0xFF000000 | (p[0] << 16) | (p[1] << 8) | p[2];
                boolean over = hov(sx, y0 + 14, sw2, RH);
                rrect(sx, y0 + 14, sw2, RH, col);
                if (over) outline(sx, y0 + 14, sw2, RH, WHITE);
                if (clk(sx, y0 + 14, sw2, RH)) {
                    c.accentR = p[0];
                    c.accentG = p[1];
                    c.accentB = p[2];
                    c.rainbowAccent = false;
                }
            }
            int ry = y0 + 14 + RS;
            d = stepper("Red", String.valueOf(c.accentR), rx, ry, half, RH, "Fine-tune the accent colour.");
            if (d != 0) c.accentR = clamp(c.accentR + d * 5, 0, 255);
            d = stepper("Green", String.valueOf(c.accentG), rx, ry + RS, half, RH, null);
            if (d != 0) c.accentG = clamp(c.accentG + d * 5, 0, 255);
            d = stepper("Blue", String.valueOf(c.accentB), rx, ry + RS * 2, half, RH, null);
            if (d != 0) c.accentB = clamp(c.accentB + d * 5, 0, 255);
            if (toggleRow("Rainbow accent", c.rainbowAccent, rx, ry + RS * 3, half, RH, "The accent colour slowly cycles.")) c.rainbowAccent = !c.rainbowAccent;
            if (button("Reset appearance", rx, ry + RS * 4, half, RH, false, "Back to the default look.")) c.resetAppearance();
        } else if (themePage == 1) {
            header("Pattern", lx, y0);
            d = stepper("Background", Backgrounds.NAMES[Math.floorMod(c.bgType, Backgrounds.NAMES.length)], lx, y0 + 14, half, RH,
                "Gradient, solid, grid, stripes, diagonal, dots, checker, stars, aurora or scanlines.");
            if (d != 0) c.bgType = Math.floorMod(c.bgType + d, Backgrounds.NAMES.length);
            d = stepper("Pattern size", String.valueOf(c.bgScale), lx, y0 + 14 + RS, half, RH, "Spacing of the pattern in pixels.");
            if (d != 0) c.bgScale = clamp(c.bgScale + d * 2, 6, 48);
            d = stepper("Animation speed", String.valueOf(c.bgSpeed), lx, y0 + 14 + RS * 2, half, RH, "0 = still.");
            if (d != 0) c.bgSpeed = clamp(c.bgSpeed + d, 0, 12);
            d = stepper("Window opacity", c.uiAlpha + "%", lx, y0 + 14 + RS * 3, half, RH, null);
            if (d != 0) c.uiAlpha = clamp(c.uiAlpha + d * 5, 40, 100);
            text("The window itself is the preview.", lx + 4, y0 + 14 + RS * 4 + 6, DIM);

            header("Top color", rx, y0);
            d = stepper("Red", String.valueOf(c.bgR1), rx, y0 + 14, half, RH, null);
            if (d != 0) c.bgR1 = clamp(c.bgR1 + d * 4, 0, 255);
            d = stepper("Green", String.valueOf(c.bgG1), rx, y0 + 14 + RS, half, RH, null);
            if (d != 0) c.bgG1 = clamp(c.bgG1 + d * 4, 0, 255);
            d = stepper("Blue", String.valueOf(c.bgB1), rx, y0 + 14 + RS * 2, half, RH, null);
            if (d != 0) c.bgB1 = clamp(c.bgB1 + d * 4, 0, 255);

            header("Bottom color", rx, y0 + 14 + RS * 3 + 2);
            int by = y0 + 14 + RS * 3 + 16;
            d = stepper("Red", String.valueOf(c.bgR2), rx, by, half, RH, null);
            if (d != 0) c.bgR2 = clamp(c.bgR2 + d * 4, 0, 255);
            d = stepper("Green", String.valueOf(c.bgG2), rx, by + RS, half, RH, null);
            if (d != 0) c.bgG2 = clamp(c.bgG2 + d * 4, 0, 255);
            d = stepper("Blue", String.valueOf(c.bgB2), rx, by + RS * 2, half, RH, null);
            if (d != 0) c.bgB2 = clamp(c.bgB2 + d * 4, 0, 255);
        } else if (themePage == 3) {
            header("Corner shape", lx, y0);
            d = stepper("Window radius", c.radiusWin + " px", lx, y0 + 14, half, RH, "How round the windows are, 0 to 40 pixels.");
            if (d != 0) c.radiusWin = clamp(c.radiusWin + d * 2, 0, 40);
            d = stepper("Button radius", c.radiusCtl + " px", lx, y0 + 14 + RS, half, RH, "How round buttons, cards and switches are, 0 to 20 pixels.");
            if (d != 0) c.radiusCtl = clamp(c.radiusCtl + d, 0, 20);
            d = stepper("Corner style", Shapes.STYLES[Math.floorMod(c.cornerStyle, Shapes.STYLES.length)], lx, y0 + 14 + RS * 2, half, RH,
                "Round = smooth curve, Chamfer = cut diagonal, Square = sharp.");
            if (d != 0) c.cornerStyle = Math.floorMod(c.cornerStyle + d, Shapes.STYLES.length);
            d = stepper("Outline thickness", c.outlineThick + " px", lx, y0 + 14 + RS * 3, half, RH, null);
            if (d != 0) c.outlineThick = clamp(c.outlineThick + d, 1, 4);
            if (button("Reset corners", lx, y0 + 14 + RS * 4, half, RH, false, "Back to the default corners.")) {
                c.radiusWin = 12; c.radiusCtl = 6; c.cornerStyle = 0; c.cornerMask = 15; c.outlineThick = 1;
            }

            header("Which corners are rounded", rx, y0);
            int q = (half - 4) / 2;
            String[] cn = {"Top left", "Top right", "Bottom left", "Bottom right"};
            int[] cb = {Shapes.TL, Shapes.TR, Shapes.BL, Shapes.BR};
            for (int i2 = 0; i2 < 4; i2++) {
                int bx = rx + (i2 % 2) * (q + 4), by2 = y0 + 14 + (i2 / 2) * RS;
                if (toggleRow(cn[i2], (c.cornerMask & cb[i2]) != 0, bx, by2, q, RH, "Turn this corner's shaping on or off.")) c.cornerMask ^= cb[i2];
            }
            text("Preview", rx + 4, y0 + 14 + RS * 2 + 4, DIM);
            Shapes.rect(g, rx, y0 + 14 + RS * 2 + 16, half, 52, c.radiusWin, c.cornerStyle, c.cornerMask, a(acc, 0x66));
            Shapes.outline(g, rx, y0 + 14 + RS * 2 + 16, half, 52, c.radiusWin, c.cornerStyle, c.cornerMask, Math.max(1, c.outlineThick), acc);
        } else {
            d = stepper("Tab layout", new String[]{"Left", "Top", "Right", "Bottom"}[Math.floorMod(c.tabLayout, 4)], lx, y0, half, RH, "Put the tabs on the left, top, right or bottom of the window.");
            if (d != 0) c.tabLayout = Math.floorMod(c.tabLayout + d, 4);
            d = stepper("Language", Lang.NAMES[Math.floorMod(c.lang, Lang.NAMES.length)], rx, y0 + RS * 3, half, RH, "Changes the menu language right away, no restart.");
            if (d != 0) c.lang = Math.floorMod(c.lang + d, Lang.NAMES.length);

            int[] scales = {0, 50, 60, 70, 80, 90, 100, 110, 120, 130, 140, 150};
            d = stepper("UI scale", c.uiScale == 0 ? "Auto" : c.uiScale + "%", lx, y0 + RS, half, RH,
                "Auto shrinks the menu to fit your screen. Pick a percentage to set it yourself.");
            if (d != 0) {
                int idx = 0;
                for (int i = 0; i < scales.length; i++) if (scales[i] == c.uiScale) idx = i;
                c.uiScale = scales[clamp(idx + d, 0, scales.length - 1)];
            }
            d = stepper("Window width", String.valueOf(MAIN.w), lx, y0 + RS * 2, half, RH, "You can also drag the bottom-right corner.");
            if (d != 0 && !MAIN.max) {
                MAIN.w = clamp(MAIN.w + d * 20, MIN_W, 2000);
                c.winW = MAIN.w;
            }
            d = stepper("Window height", String.valueOf(MAIN.h), lx, y0 + RS * 3, half, RH, null);
            if (d != 0 && !MAIN.max && !MAIN.min) {
                MAIN.h = clamp(MAIN.h + d * 20, MIN_H, 2000);
                c.winH = MAIN.h;
            }
            if (toggleRow("Blur game behind", c.blurBg, lx, y0 + RS * 4, half, RH, "Off keeps the game fully visible behind the windows.")) c.blurBg = !c.blurBg;

            if (button("Center window", rx, y0, half, RH, false, "Move the window to the middle of the screen.")) {
                MAIN.x = (lw - MAIN.w) / 2;
                MAIN.y = (lh - MAIN.h) / 2;
                clampWin(MAIN);
            }
            if (button("Maximize / restore", rx, y0 + RS, half, RH, false, "Fill the screen, or go back to the previous size.")) toggleMax(MAIN);
            if (button("Reset appearance", rx, y0 + RS * 2, half, RH, false, "Back to the default look.")) c.resetAppearance();

            text("Drag the title bar to move a window, even partly off screen.", lx + 4, y0 + RS * 5 + 6, LIGHT);
            text("Double-click the title bar to maximize. Mouse wheel scrolls.", lx + 4, y0 + RS * 5 + 18, LIGHT);
            text("Right-click a finder card to open its own window.", lx + 4, y0 + RS * 5 + 30, LIGHT);
        }
    }

    // ----- Presets -----

    private void syncWindowToConfig() {
        SnipConfig c = SnipClient.config;
        c.winSaved = true;
        if (!MAIN.max && !MAIN.min) {
            c.winX = MAIN.x;
            c.winY = MAIN.y;
            c.winW = MAIN.w;
            c.winH = MAIN.h;
        }
    }

    private static String fmtTime(long ms) {
        return new java.text.SimpleDateFormat("MMM d, HH:mm").format(new java.util.Date(ms));
    }

    private void tabPresets(float delta) {
        text("Name for the next save (optional)", cx + 2, cy, WHITE);
        cfgName.visible = true;
        cfgName.active = true;
        cfgName.setX(cx);
        cfgName.setY(cy + 14);
        cfgName.setWidth(cw);
        cfgName.render(g, mx, my, delta);

        int half = colW(2);
        int cardH = 84;
        for (int i = 0; i < ConfigStore.SLOTS; i++) {
            int n = i + 1;
            int x = colX(i % 2, 2);
            int y = cy + 40 + (i / 2) * (cardH + 8);
            ConfigStore.Slot slot = SLOTS[i];
            rrect(x, y, half, cardH, 0x1CFFFFFF);
            outline(x, y, half, cardH, a(acc, 0x44));
            text("\u00a7lPreset " + n, x + 8, y + 7, acc);
            if (slot != null && slot.exists()) {
                text(fit(slot.name(), half - 16), x + 8, y + 21, WHITE);
                text("saved " + fmtTime(slot.modified()), x + 8, y + 33, DIM);
            } else {
                text("Empty slot", x + 8, y + 21, DIM);
            }

            int bw = (half - 16 - 8) / 3;
            int by = y + cardH - 26;
            if (button("Save", x + 8, by, bw, 20, true, "Save everything in the menu into preset " + n + ".")) {
                syncWindowToConfig();
                String nm = cfgName.getValue().trim();
                if (ConfigStore.save(n, nm)) {
                    presetMsg = "Saved preset " + n + ".";
                    cfgName.setValue("");
                } else {
                    presetMsg = "Could not save preset " + n + ".";
                }
                refreshSlots();
            }
            if (button("Load", x + 8 + bw + 4, by, bw, 20, false, "Load preset " + n + " (settings, hotkeys, layout, everything).")) {
                if (ConfigStore.load(n)) {
                    presetMsg = "Loaded preset " + n + ".";
                    rebuildWidgets();
                } else {
                    presetMsg = "Preset " + n + " is empty.";
                }
                return;
            }
            boolean sure = confirmSlot == n && now - confirmAt < 3000;
            if (button(sure ? "Sure?" : "Delete", x + 8 + (bw + 4) * 2, by, bw, 20, sure, "Click twice to delete preset " + n + ".")) {
                if (sure) {
                    ConfigStore.delete(n);
                    presetMsg = "Deleted preset " + n + ".";
                    confirmSlot = -1;
                    refreshSlots();
                } else {
                    confirmSlot = n;
                    confirmAt = now;
                }
            }
        }
        text(fit(presetMsg, cw), cx + 2, cy + 40 + 2 * (cardH + 8) + 2, LIGHT);
    }

    // ---------- settings window ----------

    private void drawSettings() {
        if (settingsFinder == null) {
            SET.open = false;
            return;
        }
        Finder f = settingsFinder;
        cur = SET;
        tipText = "";
        windowFrame(SET);
        text("\u00a7l" + fit(f.title, SET.w - 50), SET.x + 10, SET.y + 7, WHITE);

        int x = SET.x + 10, w = SET.w - 20;
        int y = SET.y + 30;

        if (toggleRow("Enabled", f.enabled, x, y, w, RH, null)) f.enabled = !f.enabled;
        int d = stepper("Max distance (chunks)", String.valueOf(f.range), x, y + RS, w, RH,
            "How far from you this finder looks. Capped by your render distance.");
        if (d != 0) {
            f.range = clamp(f.range + d * 2, 2, 32);
            f.clear();
        }
        d = stepper("Threshold", String.valueOf(f.threshold), x, y + RS * 2, w, RH,
            "Lower finds more (and more false positives). Higher finds fewer.");
        if (d != 0) {
            int size = (d > 0 ? f.threshold >= 20 : f.threshold > 20) ? 5 : 1;
            f.threshold = clamp(f.threshold + d * size, 1, 500);
            f.refresh();
        }
        if (toggleRow("Tracer line", f.tracer, x, y + RS * 3, w, RH, "Draw a line to everything this finder flags.")) f.tracer = !f.tracer;

        text("Hotkey", x + 8, y + RS * 4 + 7, WHITE);
        keyButton("finder:" + f.id, x + w - 120, y + RS * 4, 120, RH);

        int ty = y + RS * 5 + 4;
        for (FormattedCharSequence line : font.split(Component.literal(f.description), w - 4)) {
            g.drawString(font, line, x + 2, ty, LIGHT);
            ty += 10;
        }
        footer(SET, "");
    }

    // ---------- lifecycle ----------

    @Override
    public boolean shouldCloseOnEsc() {
        return listening == null;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        syncWindowToConfig();
        SnipClient.config.save();
    }
}
