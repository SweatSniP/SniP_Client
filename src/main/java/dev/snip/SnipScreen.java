package dev.snip;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * SniP's window GUI. It is drawn in immediate mode: every frame each control draws itself and reports
 * whether it was clicked. Mouse state is read from the game's mouse handler, so windows can be dragged
 * and no Screen mouse-event overrides are needed. Only the two text boxes are vanilla widgets.
 */
public class SnipScreen extends Screen {
    private static final String[] TABS = {"Finders", "Blocks", "ESP", "Camera", "Visuals", "Hotkeys", "Theme", "Config"};
    private static final int T_FINDERS = 0, T_BLOCKS = 1, T_ESP = 2, T_CAMERA = 3, T_VISUALS = 4,
        T_HOTKEYS = 5, T_THEME = 6, T_CONFIG = 7;

    private static final int[][] THEMES = {
        {0x121424, 0x0A0B14}, {0x181818, 0x090909}, {0x0F1B2B, 0x081019}, {0x1A1230, 0x0D0818}
    };
    private static final String[] THEME_NAMES = {"Midnight", "Obsidian", "Ocean", "Violet"};
    private static final int[][] PRESET_ACCENTS = {
        {230, 57, 70}, {255, 140, 26}, {46, 196, 182}, {142, 92, 247}, {61, 220, 132}, {78, 168, 255}
    };

    private static final int WHITE = 0xFFFFFFFF;
    private static final int LIGHT = 0xFFB8BCCB;
    private static final int DIM = 0xFF868BA0;

    private static final class Win {
        int x, y, w, h;
        boolean open;
        final String title;
        Win(String title) { this.title = title; }
    }

    private static final Win MAIN = new Win("SniP Client");
    private static final Win SET = new Win("Settings");
    private static final List<Win> ORDER = new ArrayList<>(List.of(MAIN, SET)); // last = on top

    private static boolean placed;
    private static int tab = T_FINDERS;
    private static Finder settingsFinder;
    private static String listening;
    private static String searchText = "";
    private static String cfgNameText = "";
    private static int blockPage;
    private static boolean selectedOnly;
    private static int cfgPage;
    private static List<String> cfgList = List.of();

    private record BlockEntry(Block block, String key, String lower, ItemStack stack) {}
    private static List<BlockEntry> allBlocks;
    private static List<BlockEntry> filtered = List.of();
    private static String filterKey = "";

    // per-frame state
    private GuiGraphics g;
    private int mx, my;
    private boolean lClick, rClick, prevL, prevR;
    private Win clickWin, hoverWin, cur, dragWin;
    private int dragDX, dragDY;
    private String tipText = "";
    private EditBox search, cfgName;

    public SnipScreen() {
        super(Component.literal("SniP Client"));
    }

    // ---------- setup ----------

    @Override
    protected void init() {
        SnipConfig c = SnipClient.config;
        MAIN.w = Math.max(460, Math.min(c.winW, width - 8));
        MAIN.h = Math.max(240, Math.min(c.winH, height - 8));
        SET.w = 236;
        SET.h = 196;
        if (!placed) {
            MAIN.x = c.winX >= 0 ? c.winX : (width - MAIN.w) / 2;
            MAIN.y = c.winY >= 0 ? c.winY : (height - MAIN.h) / 2;
            SET.x = Math.min(MAIN.x + MAIN.w + 6, width - SET.w - 4);
            SET.y = MAIN.y;
            placed = true;
        }
        clampWin(MAIN);
        clampWin(SET);
        MAIN.open = true;

        search = new EditBox(font, 0, 0, 170, 16, Component.literal("Search"));
        search.setHint(Component.literal("Search blocks..."));
        search.setMaxLength(40);
        search.setValue(searchText);
        search.setResponder(s -> {
            searchText = s;
            blockPage = 0;
        });
        addWidget(search);

        cfgName = new EditBox(font, 0, 0, 200, 16, Component.literal("Config name"));
        cfgName.setHint(Component.literal("Config name..."));
        cfgName.setMaxLength(24);
        cfgName.setValue(cfgNameText);
        cfgName.setResponder(s -> cfgNameText = s);
        addWidget(cfgName);

        Minecraft mc = Minecraft.getInstance();
        prevL = mc.mouseHandler.isLeftPressed();
        prevR = mc.mouseHandler.isRightPressed();
        cfgList = ConfigStore.list();
    }

    private void clampWin(Win w) {
        w.x = Math.max(0, Math.min(w.x, width - w.w));
        w.y = Math.max(0, Math.min(w.y, height - w.h));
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

    private boolean hov(int x, int y, int w, int h) {
        return cur != null && cur == hoverWin && in(mx, my, x, y, w, h);
    }

    private boolean clk(int x, int y, int w, int h) {
        return lClick && cur != null && cur == clickWin && in(mx, my, x, y, w, h);
    }

    private boolean rclk(int x, int y, int w, int h) {
        return rClick && cur != null && cur == clickWin && in(mx, my, x, y, w, h);
    }

    private void setTip(String t) {
        tipText = t;
    }

    private void text(String s, int x, int y, int color) {
        g.drawString(font, s, x, y, color);
    }

    private void ctext(String s, int cx, int y, int color) {
        g.drawCenteredString(font, Component.literal(s), cx, y, color);
    }

    private String fit(String s, int maxW) {
        if (font.width(s) <= maxW) return s;
        String t = s;
        while (t.length() > 1 && font.width(t + "..") > maxW) t = t.substring(0, t.length() - 1);
        return t + "..";
    }

    private int corner() {
        return clamp(SnipClient.config.corner, 0, 3);
    }

    /** Filled rectangle with stepped (rounded) corners. */
    private void rrect(int x, int y, int w, int h, int color) {
        int r = Math.min(corner(), Math.min(w, h) / 2);
        if (r <= 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        for (int i = 0; i < r; i++) {
            int inset = r - i;
            g.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            g.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, color);
        }
        g.fill(x, y + r, x + w, y + h - r, color);
    }

    private void outline(int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    private void sw(int x, int y, boolean on) {
        int acc = SnipClient.config.accentRgb();
        rrect(x, y, 24, 12, on ? acc : 0xFF3A3D4A);
        rrect(on ? x + 13 : x + 1, y + 1, 10, 10, WHITE);
    }

    private boolean toggleRow(String label, boolean on, int x, int y, int w, int h, String tip) {
        boolean over = hov(x, y, w, h);
        rrect(x, y, w, h, over ? 0x30FFFFFF : 0x1CFFFFFF);
        sw(x + 6, y + (h - 12) / 2, on);
        text(fit(label, w - 42), x + 36, y + (h - 8) / 2, on ? WHITE : LIGHT);
        if (over && tip != null) setTip(tip);
        return clk(x, y, w, h);
    }

    /** Returns -1, 0 or +1 depending on which arrow was clicked. */
    private int stepper(String label, String value, int x, int y, int w, int h, String tip) {
        int acc = SnipClient.config.accentRgb();
        boolean over = hov(x, y, w, h);
        rrect(x, y, w, h, over ? 0x30FFFFFF : 0x1CFFFFFF);
        int ty = y + (h - 8) / 2;
        text(fit(label, w - 128), x + 8, ty, WHITE);
        int lx = x + w - 100, rx = x + w - 24;
        boolean hl = hov(lx, y + 2, 18, h - 4), hr = hov(rx, y + 2, 18, h - 4);
        rrect(lx, y + 2, 18, h - 4, hl ? a(acc, 0x99) : 0x26FFFFFF);
        rrect(rx, y + 2, 18, h - 4, hr ? a(acc, 0x99) : 0x26FFFFFF);
        ctext("<", lx + 9, ty, WHITE);
        ctext(">", rx + 9, ty, WHITE);
        ctext(value, (lx + 18 + rx) / 2, ty, WHITE);
        if (over && tip != null) setTip(tip);
        if (clk(lx, y + 2, 18, h - 4)) return -1;
        if (clk(rx, y + 2, 18, h - 4)) return 1;
        return 0;
    }

    private boolean button(String label, int x, int y, int w, int h, boolean highlight, String tip) {
        int acc = SnipClient.config.accentRgb();
        boolean over = hov(x, y, w, h);
        rrect(x, y, w, h, highlight ? a(acc, over ? 0xCC : 0x99) : (over ? 0x40FFFFFF : 0x26FFFFFF));
        ctext(fit(label, w - 6), x + w / 2, y + (h - 8) / 2, WHITE);
        if (over && tip != null) setTip(tip);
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

    // ---------- frame ----------

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float delta) {
        super.render(gg, mouseX, mouseY, delta);
        this.g = gg;
        this.mx = mouseX;
        this.my = mouseY;
        Minecraft mc = Minecraft.getInstance();

        boolean l = mc.mouseHandler.isLeftPressed();
        boolean r = mc.mouseHandler.isRightPressed();
        lClick = l && !prevL;
        rClick = r && !prevR;
        prevL = l;
        prevR = r;

        hoverWin = topAt(mx, my);
        clickWin = (lClick || rClick) ? hoverWin : null;
        if (clickWin != null) {
            front(clickWin);
            if (lClick && in(mx, my, clickWin.x, clickWin.y, clickWin.w - 24, 22)) {
                dragWin = clickWin;
                dragDX = mx - clickWin.x;
                dragDY = my - clickWin.y;
            }
        }
        if (!l) dragWin = null;
        if (dragWin != null) {
            dragWin.x = mx - dragDX;
            dragWin.y = my - dragDY;
            clampWin(dragWin);
        }

        if (listening != null) pollBind(mc);

        search.visible = false;
        search.active = false;
        cfgName.visible = false;
        cfgName.active = false;

        for (Win w : new ArrayList<>(ORDER)) {
            if (!w.open) continue;
            if (w == MAIN) drawMain(delta);
            else drawSettings();
        }
    }

    private void pollBind(Minecraft mc) {
        for (int k = 32; k <= 348; k++) {
            if (!InputConstants.isKeyDown(mc.getWindow(), k)) continue;
            if (k == 256) {
                listening = null;
            } else if (k == 259 || k == 261) {
                SnipClient.config.binds.put(listening, -1);
                listening = null;
            } else {
                SnipClient.config.binds.put(listening, k);
                listening = null;
            }
            return;
        }
    }

    private void windowFrame(Win w, String title) {
        SnipConfig c = SnipClient.config;
        int acc = c.accentRgb();
        int[] th = THEMES[Math.floorMod(c.theme, THEMES.length)];
        int bgA = c.uiAlpha * 255 / 100;
        g.fill(w.x - 1, w.y - 1, w.x + w.w + 1, w.y + w.h + 1, 0x88000000);
        g.fillGradient(w.x, w.y, w.x + w.w, w.y + w.h, a(th[0], bgA), a(th[1], bgA));
        g.fillGradient(w.x, w.y, w.x + w.w, w.y + 22, a(acc, 0x99), a(acc, 0x18));
        outline(w.x, w.y, w.w, w.h, a(acc, 0xAA));
        text("\u00a7l" + title, w.x + 10, w.y + 7, WHITE);

        boolean ch = hov(w.x + w.w - 20, w.y + 4, 14, 14);
        text("x", w.x + w.w - 16, w.y + 7, ch ? 0xFFFF5555 : DIM);
        if (clk(w.x + w.w - 20, w.y + 4, 14, 14)) {
            if (w == MAIN) onClose();
            else w.open = false;
        }
    }

    private void footer(Win w, String fallback) {
        text(fit(tipText.isEmpty() ? fallback : tipText, w.w - 20), w.x + 10, w.y + w.h - 13, DIM);
    }

    // ---------- main window ----------

    private void drawMain(float delta) {
        SnipConfig c = SnipClient.config;
        cur = MAIN;
        tipText = "";
        int acc = c.accentRgb();
        int x = MAIN.x, y = MAIN.y, w = MAIN.w, h = MAIN.h;

        windowFrame(MAIN, "SniP Client");
        text("v2.0  |  1.21.11", x + 10 + font.width("SniP Client") + 14, y + 7, DIM);

        int tabY = y + 26;
        int tabW = (w - 16) / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            int tx = x + 8 + i * tabW;
            boolean sel = i == tab;
            boolean over = hov(tx, tabY, tabW - 2, 20);
            rrect(tx, tabY, tabW - 2, 20, sel ? a(acc, 0x55) : (over ? 0x28FFFFFF : 0x14FFFFFF));
            if (sel) g.fill(tx + 4, tabY + 18, tx + tabW - 6, tabY + 20, acc);
            ctext(TABS[i], tx + (tabW - 2) / 2, tabY + 6, sel ? WHITE : LIGHT);
            if (clk(tx, tabY, tabW - 2, 20) && tab != i) {
                tab = i;
                listening = null;
                search.setFocused(false);
                cfgName.setFocused(false);
                if (i == T_CONFIG) cfgList = ConfigStore.list();
            }
        }

        int cx = x + 10, cy = y + 52, cw = w - 20, ch = h - 52 - 18;
        switch (tab) {
            case T_FINDERS -> tabFinders(cx, cy, cw, ch);
            case T_BLOCKS -> tabBlocks(cx, cy, cw, ch, delta);
            case T_ESP -> tabEsp(cx, cy, cw);
            case T_CAMERA -> tabCamera(cx, cy, cw);
            case T_VISUALS -> tabVisuals(cx, cy, cw);
            case T_HOTKEYS -> tabHotkeys(cx, cy, cw);
            case T_THEME -> tabTheme(cx, cy, cw);
            case T_CONFIG -> tabConfig(cx, cy, cw, ch, delta);
            default -> { }
        }

        footer(MAIN, "Left click toggles a finder, right click (or the = button) opens its settings.");
    }

    // ----- Finders -----

    private void tabFinders(int cx, int cy, int cw, int ch) {
        int acc = SnipClient.config.accentRgb();
        int gap = 8;
        int cardW = (cw - gap) / 2;
        int cardH = 40;
        for (int i = 0; i < Finders.ALL.size(); i++) {
            Finder f = Finders.ALL.get(i);
            int x = cx + (i % 2) * (cardW + gap);
            int y = cy + (i / 2) * (cardH + 6);
            boolean over = hov(x, y, cardW, cardH);
            rrect(x, y, cardW, cardH, over ? 0x30FFFFFF : 0x1CFFFFFF);
            g.fill(x, y + 4, x + 3, y + cardH - 4, 0xFF000000 | (f.r << 16) | (f.g << 8) | f.b);
            sw(x + 12, y + 8, f.enabled);
            text(fit(f.title, cardW - 90), x + 44, y + 8, f.enabled ? WHITE : LIGHT);
            text(f.found() + " found  |  " + f.range + " chunks", x + 44, y + 22, DIM);

            int gx = x + cardW - 24, gy = y + 11;
            boolean gh = hov(gx, gy, 18, 18);
            rrect(gx, gy, 18, 18, gh ? a(acc, 0x99) : 0x26FFFFFF);
            g.fill(gx + 4, gy + 5, gx + 14, gy + 6, WHITE);
            g.fill(gx + 4, gy + 8, gx + 14, gy + 9, WHITE);
            g.fill(gx + 4, gy + 11, gx + 14, gy + 12, WHITE);

            if (over) setTip(f.description);
            if (clk(gx, gy, 18, 18) || rclk(x, y, cardW, cardH)) {
                openSettings(f);
            } else if (clk(x, y, cardW, cardH)) {
                f.enabled = !f.enabled;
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

    private void tabBlocks(int cx, int cy, int cw, int ch, float delta) {
        SnipConfig c = SnipClient.config;
        int acc = c.accentRgb();

        // row 1
        if (toggleRow("Block Finder", c.blockFinderEnabled, cx, cy, 130, 20,
            "Outline and trace every selected block that is in loaded chunks.")) {
            c.blockFinderEnabled = !c.blockFinderEnabled;
            BlockSearch.clear();
        }
        if (toggleRow("Tracers", c.blockTracers, cx + 134, cy, 100, 20, "Draw a line to each selected block.")) {
            c.blockTracers = !c.blockTracers;
        }
        int d = stepper("Max distance (chunks)", String.valueOf(c.blockRange), cx + 238, cy, 190, 20,
            "How far around you to look for the selected blocks.");
        if (d != 0) {
            c.blockRange = clamp(c.blockRange + d * 2, 2, 32);
            BlockSearch.clear();
        }
        int clearX = cx + 432;
        if (cw - 432 >= 40 && button("Clear", clearX, cy, cw - 432, 20, false, "Unselect every block.")) {
            c.blocks.clear();
            BlockSearch.reload(c);
        }

        // row 2: search, selected-only, pager
        int row2 = cy + 26;
        search.visible = true;
        search.active = true;
        search.setX(cx);
        search.setY(row2 + 2);
        search.setWidth(170);
        search.render(g, mx, my, delta);

        if (toggleRow("Selected only", selectedOnly, cx + 176, row2, 120, 20, "Show only the blocks you picked.")) {
            selectedOnly = !selectedOnly;
            blockPage = 0;
        }

        // grid
        int gy = row2 + 26;
        int cell = 24;
        int cols = Math.max(1, cw / (cell + 2));
        int rowsN = Math.max(1, (ch - 26 - 26 - 14) / (cell + 2));
        int perPage = cols * rowsN;
        List<BlockEntry> list = filteredBlocks(c);
        int pages = Math.max(1, (list.size() + perPage - 1) / perPage);
        blockPage = clamp(blockPage, 0, pages - 1);

        // pager (right side of row 2)
        int pr = cx + cw;
        if (button(">", pr - 22, row2, 22, 20, false, null)) blockPage = Math.min(pages - 1, blockPage + 1);
        ctext((blockPage + 1) + " / " + pages, pr - 22 - 30, row2 + 6, WHITE);
        if (button("<", pr - 22 - 60 - 22, row2, 22, 20, false, null)) blockPage = Math.max(0, blockPage - 1);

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
            if (!be.stack().isEmpty()) g.renderItem(be.stack(), px + 4, py + 4);
            else ctext("?", px + cell / 2, py + 8, LIGHT);
            if (over) setTip(be.key());
            if (clk(px, py, cell, cell)) {
                if (sel) c.blocks.remove(be.key());
                else c.blocks.add(be.key());
                BlockSearch.reload(c);
            }
        }
        int sy = gy + rowsN * (cell + 2) + 1;
        text(c.blocks.size() + " selected  |  showing " + list.size() + " blocks  |  "
            + BlockSearch.visible().size() + " found nearby", cx, sy, DIM);
    }

    // ----- ESP -----

    private void tabEsp(int cx, int cy, int cw) {
        SnipConfig c = SnipClient.config;
        int half = (cw - 8) / 2;
        if (toggleRow("ESP (block outlines)", c.espEnabled, cx, cy, half, 22,
            "Exact outlines for storage, spawners, beds and more, through walls.")) {
            c.espEnabled = !c.espEnabled;
        }
        if (toggleRow("ESP tracers", c.espTracers, cx + half + 8, cy, half, 22, "Draw a line to every outlined block.")) {
            c.espTracers = !c.espTracers;
        }
        int d = stepper("ESP max distance (blocks)", String.valueOf(c.espRange), cx, cy + 26, cw, 22,
            "How far away blocks are outlined.");
        if (d != 0) c.espRange = clamp(c.espRange + d * 16, 16, 256);

        Esp.Cat[] cats = Esp.Cat.values();
        for (int i = 0; i < cats.length; i++) {
            Esp.Cat cat = cats[i];
            int x = cx + (i % 2) * (half + 8);
            int y = cy + 56 + (i / 2) * 26;
            if (toggleRow(cat.label, c.espOn(cat), x, y, half, 22, "Show " + cat.label.toLowerCase(Locale.ROOT) + " in ESP.")) {
                c.toggleEsp(cat);
            }
            g.fill(x + half - 10, y + 5, x + half - 4, y + 17, 0xFF000000 | (cat.r << 16) | (cat.g << 8) | cat.b);
        }
    }

    // ----- Camera -----

    private void tabCamera(int cx, int cy, int cw) {
        SnipConfig c = SnipClient.config;
        Minecraft mc = Minecraft.getInstance();
        if (toggleRow("Freecam (camera flies through walls)", Freecam.active(), cx, cy, cw, 22,
            "Your character stays put. Only the camera moves.")) {
            Freecam.toggle(mc);
        }
        int d = stepper("Freecam speed (blocks/sec)", String.valueOf(c.freecamSpeed), cx, cy + 26, cw, 22,
            "Hold your sprint key to move 3x faster.");
        if (d != 0) c.freecamSpeed = clamp(c.freecamSpeed + d * 2, 2, 80);

        text("Freecam hotkey", cx + 8, cy + 58 + 6, WHITE);
        keyButton("freecam", cx + cw - 140, cy + 58, 140, 22);

        String[] lines = {
            "While freecam is on:",
            "- WASD / Space / Shift move the camera, mouse looks around.",
            "- Your real character does not move, attack or interact.",
            "- You only see chunks the server already sent you.",
            "Turn it off with the same hotkey (or the switch above)."
        };
        for (int i = 0; i < lines.length; i++) {
            text(lines[i], cx + 8, cy + 94 + i * 12, i == 0 ? WHITE : LIGHT);
        }
    }

    // ----- Visuals -----

    private void tabVisuals(int cx, int cy, int cw) {
        SnipConfig c = SnipClient.config;
        int half = (cw - 8) / 2;
        int rx = cx + half + 8;
        int h = 22;

        if (toggleRow("Finder boxes", c.showBoxes, cx, cy, half, h, "Colored boxes around flagged chunks.")) c.showBoxes = !c.showBoxes;
        if (toggleRow("Tracer lines", c.tracers, cx, cy + 26, half, h, "Lines from you to every box that is drawn.")) c.tracers = !c.tracers;
        if (toggleRow("HUD nearest-find line", c.hud, cx, cy + 52, half, h, "Closest find at the top-left of your screen.")) c.hud = !c.hud;
        if (toggleRow("Chat alerts", c.chatAlerts, cx, cy + 78, half, h, "Coordinates in chat when a finder flags something.")) c.chatAlerts = !c.chatAlerts;

        int d;
        d = stepper("Box opacity", c.boxAlpha + "%", rx, cy, half, h, "How strong the box fill is.");
        if (d != 0) c.boxAlpha = clamp(c.boxAlpha + d * 5, 5, 80);
        d = stepper("Tracer opacity", c.tracerAlpha + "%", rx, cy + 26, half, h, "How see-through the lines are.");
        if (d != 0) c.tracerAlpha = clamp(c.tracerAlpha + d * 10, 10, 100);
        d = stepper("Tracer width", String.valueOf(c.tracerWidth), rx, cy + 52, half, h, "Line thickness.");
        if (d != 0) c.tracerWidth = clamp(c.tracerWidth + d, 1, 5);
        d = stepper("Max boxes per source", String.valueOf(c.maxDraw), rx, cy + 78, half, h,
            "Boxes and tracers drawn per finder/ESP/block search. Lower if FPS drops.");
        if (d != 0) c.maxDraw = clamp(c.maxDraw + d * 500, 500, 8000);
        d = stepper("Scan speed (ms/tick)", c.budgetMs + " ms", rx, cy + 104, half, h,
            "Time spent scanning chunks each tick. Higher finds things faster but costs FPS.");
        if (d != 0) c.budgetMs = clamp(c.budgetMs + d, 1, 8);

        text("Boxes and tracers go through walls. Tracers are drawn to every box that is drawn.", cx + 8, cy + 140, LIGHT);
    }

    // ----- Hotkeys -----

    private void tabHotkeys(int cx, int cy, int cw) {
        int half = (cw - 8) / 2;
        int n = Hotkeys.ACTIONS.size();
        int perCol = (n + 1) / 2;
        for (int i = 0; i < n; i++) {
            Hotkeys.Action act = Hotkeys.ACTIONS.get(i);
            int col = i / perCol;
            int row = i % perCol;
            int x = cx + col * (half + 8);
            int y = cy + row * 26;
            rrect(x, y, half, 22, 0x1CFFFFFF);
            text(fit(act.label(), half - 108), x + 8, y + 7, WHITE);
            keyButton(act.id(), x + half - 98, y + 1, 96, 20);
        }
        text("Click a key box, then press the key you want. Backspace clears it.", cx + 8, cy + perCol * 26 + 4, LIGHT);
    }

    // ----- Theme -----

    private void tabTheme(int cx, int cy, int cw) {
        SnipConfig c = SnipClient.config;
        int half = (cw - 8) / 2;

        text("Theme", cx + 4, cy + 6, WHITE);
        for (int i = 0; i < THEME_NAMES.length; i++) {
            if (button(THEME_NAMES[i], cx + 70 + i * 78, cy, 74, 20, c.theme == i, null)) c.theme = i;
        }
        text("Accent", cx + 4, cy + 32, WHITE);
        for (int i = 0; i < PRESET_ACCENTS.length; i++) {
            int[] p = PRESET_ACCENTS[i];
            int sx = cx + 70 + i * 30;
            int col = 0xFF000000 | (p[0] << 16) | (p[1] << 8) | p[2];
            boolean over = hov(sx, cy + 26, 26, 20);
            rrect(sx, cy + 26, 26, 20, col);
            if (over) outline(sx, cy + 26, 26, 20, WHITE);
            if (clk(sx, cy + 26, 26, 20)) {
                c.accentR = p[0];
                c.accentG = p[1];
                c.accentB = p[2];
            }
        }

        int y = cy + 54;
        int d;
        d = stepper("Accent red", String.valueOf(c.accentR), cx, y, half, 22, "Fine-tune the accent color.");
        if (d != 0) c.accentR = clamp(c.accentR + d * 5, 0, 255);
        d = stepper("Accent green", String.valueOf(c.accentG), cx, y + 26, half, 22, null);
        if (d != 0) c.accentG = clamp(c.accentG + d * 5, 0, 255);
        d = stepper("Accent blue", String.valueOf(c.accentB), cx, y + 52, half, 22, null);
        if (d != 0) c.accentB = clamp(c.accentB + d * 5, 0, 255);
        d = stepper("Window opacity", c.uiAlpha + "%", cx, y + 78, half, 22, "How see-through the windows are.");
        if (d != 0) c.uiAlpha = clamp(c.uiAlpha + d * 5, 40, 100);

        int rx = cx + half + 8;
        d = stepper("Corner roundness", String.valueOf(c.corner), rx, y, half, 22, "0 = square corners.");
        if (d != 0) c.corner = clamp(c.corner + d, 0, 3);
        d = stepper("Window width", String.valueOf(c.winW), rx, y + 26, half, 22, "Takes effect when you reopen the window.");
        if (d != 0) c.winW = clamp(c.winW + d * 20, 460, 700);
        d = stepper("Window height", String.valueOf(c.winH), rx, y + 52, half, 22, "Takes effect when you reopen the window.");
        if (d != 0) c.winH = clamp(c.winH + d * 20, 240, 420);
        if (button("Reset appearance", rx, y + 78, half, 22, false, "Back to the default theme and accent.")) {
            c.theme = 0;
            c.accentR = 230;
            c.accentG = 57;
            c.accentB = 70;
            c.uiAlpha = 95;
            c.corner = 2;
            c.winW = 520;
            c.winH = 300;
        }
        text("Drag a window by its title bar to move it. Positions are saved.", cx + 4, y + 108, LIGHT);
    }

    // ----- Config -----

    private void tabConfig(int cx, int cy, int cw, int ch, float delta) {
        SnipConfig c = SnipClient.config;
        text("Save config", cx + 2, cy, WHITE);
        cfgName.visible = true;
        cfgName.active = true;
        cfgName.setX(cx);
        cfgName.setY(cy + 14);
        cfgName.setWidth(cw - 96);
        cfgName.render(g, mx, my, delta);
        if (button("Save", cx + cw - 90, cy + 12, 90, 20, true, "Save every setting under this name.")) {
            String n = cfgName.getValue().trim();
            if (!n.isEmpty() && ConfigStore.save(n)) {
                cfgName.setValue("");
                cfgList = ConfigStore.list();
            }
        }

        text("Your configs", cx + 2, cy + 42, WHITE);
        int perPage = 5;
        int pages = Math.max(1, (cfgList.size() + perPage - 1) / perPage);
        cfgPage = clamp(cfgPage, 0, pages - 1);
        if (pages > 1) {
            if (button("<", cx + cw - 70, cy + 38, 22, 16, false, null)) cfgPage = Math.max(0, cfgPage - 1);
            ctext((cfgPage + 1) + "/" + pages, cx + cw - 35, cy + 42, WHITE);
            if (button(">", cx + cw - 22, cy + 38, 22, 16, false, null)) cfgPage = Math.min(pages - 1, cfgPage + 1);
        }

        int start = cfgPage * perPage;
        int end = Math.min(cfgList.size(), start + perPage);
        if (cfgList.isEmpty()) text("No saved configs yet. Type a name above and press Save.", cx + 6, cy + 64, LIGHT);
        for (int i = start; i < end; i++) {
            String name = cfgList.get(i);
            int y = cy + 58 + (i - start) * 28;
            rrect(cx, y, cw, 24, 0x1CFFFFFF);
            text(fit(name, cw - 270), cx + 10, y + 8, WHITE);
            int bx = cx + cw - 258;
            if (button("Load", bx, y + 3, 76, 18, false, "Replace the current settings with this config.")) {
                ConfigStore.load(name);
                c = SnipClient.config;
            }
            if (button("Update", bx + 82, y + 3, 76, 18, false, "Overwrite this config with the current settings.")) {
                ConfigStore.save(name);
            }
            if (button("Delete", bx + 164, y + 3, 76, 18, false, "Delete this config.")) {
                ConfigStore.delete(name);
                cfgList = ConfigStore.list();
            }
        }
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
        windowFrame(SET, f.title);

        int x = SET.x + 10, w = SET.w - 20;
        int y = SET.y + 30;

        if (toggleRow("Enabled", f.enabled, x, y, w, 22, null)) f.enabled = !f.enabled;
        int d = stepper("Max distance (chunks)", String.valueOf(f.range), x, y + 26, w, 22,
            "How far from you this finder looks. Capped by your render distance.");
        if (d != 0) {
            f.range = clamp(f.range + d * 2, 2, 32);
            f.clear();
        }
        d = stepper("Threshold", String.valueOf(f.threshold), x, y + 52, w, 22,
            "Lower finds more (and more false positives). Higher finds fewer.");
        if (d != 0) {
            int size = (d > 0 ? f.threshold >= 20 : f.threshold > 20) ? 5 : 1;
            f.threshold = clamp(f.threshold + d * size, 1, 500);
            f.refresh();
        }
        if (toggleRow("Tracer line", f.tracer, x, y + 78, w, 22, "Draw a line to everything this finder flags.")) f.tracer = !f.tracer;

        text("Hotkey", x + 8, y + 108 + 6, WHITE);
        keyButton("finder:" + f.id, x + w - 120, y + 108, 120, 22);

        int ty = y + 138;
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
        SnipConfig c = SnipClient.config;
        c.winX = MAIN.x;
        c.winY = MAIN.y;
        c.save();
    }
}
