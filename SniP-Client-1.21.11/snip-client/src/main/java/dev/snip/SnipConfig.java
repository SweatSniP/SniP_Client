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
    }

    public boolean chatAlerts = true;
    public int range = 32;
    public Map<String, State> finders = new HashMap<>();

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("snip-client.json");
    }

    public static SnipConfig load() {
        try {
            Path p = path();
            if (Files.exists(p)) {
                SnipConfig c = GSON.fromJson(Files.readString(p), SnipConfig.class);
                if (c != null) {
                    if (c.finders == null) c.finders = new HashMap<>();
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
                finders.put(f.id, s);
            }
            Files.writeString(path(), GSON.toJson(this));
        } catch (Exception e) {
            System.err.println("[SniP] Could not save config: " + e);
        }
    }
}
