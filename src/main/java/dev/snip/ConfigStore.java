package dev.snip;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** Four preset slots. A preset is the whole config: every setting in the menu, hotkeys, window layout and all. */
public final class ConfigStore {
    private ConfigStore() {}

    public static final int SLOTS = 4;

    public record Slot(boolean exists, String name, long modified) {}

    private static Path file(int n) throws Exception {
        Path d = FabricLoader.getInstance().getConfigDir().resolve("snip-presets");
        Files.createDirectories(d);
        return d.resolve("slot" + n + ".json");
    }

    public static Slot info(int n) {
        try {
            Path p = file(n);
            if (!Files.exists(p)) return new Slot(false, "", 0);
            SnipConfig c = SnipConfig.fromJson(Files.readString(p));
            String name = (c != null && c.presetName != null && !c.presetName.isBlank()) ? c.presetName : "Preset " + n;
            return new Slot(true, name, Files.getLastModifiedTime(p).toMillis());
        } catch (Exception e) {
            return new Slot(false, "", 0);
        }
    }

    public static boolean save(int n, String name) {
        try {
            SnipClient.config.presetName = (name == null || name.isBlank()) ? "Preset " + n : name.trim();
            Files.writeString(file(n), SnipConfig.toJson(SnipClient.config));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean load(int n) {
        try {
            Path p = file(n);
            if (!Files.exists(p)) return false;
            SnipConfig c = SnipConfig.fromJson(Files.readString(p));
            if (c == null) return false;
            SnipClient.config = c;
            Finders.resetAll();
            Finders.applyConfig(c);
            Finders.ALL.forEach(Finder::clear);
            BlockSearch.reload(c);
            SnipScreen.resetPlacement();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void delete(int n) {
        try {
            Files.deleteIfExists(file(n));
        } catch (Exception ignored) {
        }
    }
}
