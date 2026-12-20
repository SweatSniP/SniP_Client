package dev.snip;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** Named configs, stored as files in config/snip-configs/. */
public final class ConfigStore {
    private ConfigStore() {}

    private static Path dir() throws Exception {
        Path d = FabricLoader.getInstance().getConfigDir().resolve("snip-configs");
        Files.createDirectories(d);
        return d;
    }

    private static String clean(String name) {
        return name.trim().replaceAll("[^A-Za-z0-9 _-]", "");
    }

    public static List<String> list() {
        try (Stream<Path> s = Files.list(dir())) {
            return s.map(p -> p.getFileName().toString())
                .filter(n -> n.endsWith(".json"))
                .map(n -> n.substring(0, n.length() - 5))
                .sorted()
                .toList();
        } catch (Exception e) {
            return List.of();
        }
    }

    public static boolean save(String rawName) {
        String name = clean(rawName);
        if (name.isEmpty()) return false;
        try {
            Files.writeString(dir().resolve(name + ".json"), SnipConfig.toJson(SnipClient.config));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean load(String name) {
        try {
            SnipConfig c = SnipConfig.fromJson(Files.readString(dir().resolve(name + ".json")));
            if (c == null) return false;
            SnipClient.config = c;
            Finders.applyConfig(c);
            BlockSearch.reload(c);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void delete(String name) {
        try {
            Files.deleteIfExists(dir().resolve(name + ".json"));
        } catch (Exception ignored) {
        }
    }
}
