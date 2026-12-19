package dev.snip;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public class SnipConfig {
    public static class State {
        public boolean enabled;
        public int threshold;
        public boolean tracer = true;
    }

    // general
    public boolean chatAlerts = true;
    public int range = 32;       // chunks
    public int budgetMs = 3;     // total scan time per tick, shared by enabled finders

    // visuals
    public boolean showBoxes = true;
    public int boxAlpha = 25;    // percent
    public boolean hud = true;
    public int accent = 0;

    // tracers
    public boolean tracers = true;
    public int tracerCount = 4;
    public int tracerAlpha = 50; // percent
    public int tracerWidth = 2;  // 1..5

    // esp
    public boolean espEnabled = false;
    public int espRange = 128;   // blocks
    public Map<String, Boolean> espCats = new HashMap<>();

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

    public void reset() {
        SnipConfig d = new SnipConfig();
        chatAlerts = d.chatAlerts; range = d.range; budgetMs = d.budgetMs;
        showBoxes = d.showBoxes; boxAlpha = d.boxAlpha; hud = d.hud; accent = d.accent;
        tracers = d.tracers; tracerCount = d.tracerCount; tracerAlpha = d.tracerAlpha; tracerWidth = d.tracerWidth;
        espEnabled = d.espEnabled; espRange = d.espRange; espCats = new HashMap<>();
    }

    public static SnipConfig load() {
        try {
            Path p = path();
            if (Files.exists(p)) {
                SnipConfig c = GSON.fromJson(Files.readString(p), SnipConfig.class);
                if (c != null) {
                    if (c.finders == null) c.finders = new HashMap<>();
                    if (c.espCats == null) c.espCats = new HashMap<>();
                    return c;
                }
            }
        } catch (Exception e) {
            System.err.println("[SniP] Could not read config, using defaults: " + e);
        }
        return new SnipConfig();
    }

    public void save() {
        try {
            finders.clear();
            for (Finder f : Finders.ALL) {
                State s = new State();
                s.enabled = f.enabled;
                s.threshold = f.threshold;
                s.tracer = f.tracer;
                finders.put(f.id, s);
            }
            Files.writeString(path(), GSON.toJson(this));
        } catch (Exception e) {
            System.err.println("[SniP] Could not save config: " + e);
        }
    }
}
