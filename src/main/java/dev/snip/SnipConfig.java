package dev.snip;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SnipConfig {
    public static class State {
        public boolean enabled;
        public int threshold;
        public boolean tracer = true;
        public int range = 32;
    }

    // general
    public boolean chatAlerts = true;
    public int budgetMs = 3;       // total scan time per tick, shared by everything that scans

    // visuals
    public boolean showBoxes = true;
    public int boxAlpha = 25;      // percent
    public boolean hud = true;
    public boolean tracers = true;
    public int tracerAlpha = 50;   // percent
    public int tracerWidth = 2;    // 1..5
    public int maxDraw = 2500;     // max boxes per source; every drawn box also gets a tracer

    // theme / window
    public int theme = 0;
    public int accentR = 230, accentG = 57, accentB = 70;
    public int uiAlpha = 95;       // percent
    public int corner = 2;         // 0..3
    public int winX = -1, winY = -1, winW = 520, winH = 300;

    // esp
    public boolean espEnabled = false;
    public boolean espTracers = true;
    public int espRange = 128;     // blocks
    public Map<String, Boolean> espCats = new HashMap<>();

    // block finder
    public boolean blockFinderEnabled = false;
    public boolean blockTracers = true;
    public int blockRange = 12;    // chunks
    public List<String> blocks = new ArrayList<>();

    // freecam
    public int freecamSpeed = 12;  // blocks per second

    // hotkeys: action id -> GLFW key code (-1 = unbound)
    public Map<String, Integer> binds = new HashMap<>();

    public Map<String, State> finders = new HashMap<>();

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("snip-client.json");
    }

    public boolean espOn(Esp.Cat c) {
        return espCats.getOrDefault(c.name(), true);
    }

    public void toggleEsp(Esp.Cat c) {
        espCats.put(c.name(), !espOn(c));
    }

    public int bindOf(String action) {
        Integer k = binds.get(action);
        return k != null ? k : Hotkeys.defaultKey(action);
    }

    public int accentRgb() {
        return 0xFF000000 | (accentR << 16) | (accentG << 8) | accentB;
    }

    public void syncFinders() {
        finders.clear();
        for (Finder f : Finders.ALL) {
            State s = new State();
            s.enabled = f.enabled;
            s.threshold = f.threshold;
            s.tracer = f.tracer;
            s.range = f.range;
            finders.put(f.id, s);
        }
    }

    public void resetSettings() {
        SnipConfig d = new SnipConfig();
        chatAlerts = d.chatAlerts; budgetMs = d.budgetMs;
        showBoxes = d.showBoxes; boxAlpha = d.boxAlpha; hud = d.hud;
        tracers = d.tracers; tracerAlpha = d.tracerAlpha; tracerWidth = d.tracerWidth; maxDraw = d.maxDraw;
        theme = d.theme; accentR = d.accentR; accentG = d.accentG; accentB = d.accentB;
        uiAlpha = d.uiAlpha; corner = d.corner;
        espEnabled = d.espEnabled; espTracers = d.espTracers; espRange = d.espRange; espCats = new HashMap<>();
        blockFinderEnabled = d.blockFinderEnabled; blockTracers = d.blockTracers; blockRange = d.blockRange;
        freecamSpeed = d.freecamSpeed; binds = new HashMap<>();
    }

    public static String toJson(SnipConfig c) {
        c.syncFinders();
        return GSON.toJson(c);
    }

    public static SnipConfig fromJson(String json) {
        try {
            SnipConfig c = GSON.fromJson(json, SnipConfig.class);
            if (c == null) return null;
            if (c.finders == null) c.finders = new HashMap<>();
            if (c.espCats == null) c.espCats = new HashMap<>();
            if (c.binds == null) c.binds = new HashMap<>();
            if (c.blocks == null) c.blocks = new ArrayList<>();
            return c;
        } catch (Exception e) {
            return null;
        }
    }

    public static SnipConfig load() {
        try {
            Path p = path();
            if (Files.exists(p)) {
                SnipConfig c = fromJson(Files.readString(p));
                if (c != null) return c;
            }
        } catch (Exception e) {
            System.err.println("[SniP] Could not read config, using defaults: " + e);
        }
        return new SnipConfig();
    }

    public void save() {
        try {
            Files.writeString(path(), toJson(this));
        } catch (Exception e) {
            System.err.println("[SniP] Could not save config: " + e);
        }
    }
}
