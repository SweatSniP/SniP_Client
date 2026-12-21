package dev.snip;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Route recorder. Records the path you walk (position and where you look, every tick), saves it in one of
 * three slots, and replays it as a line plus a moving marker. It records your path, not the world.
 */
public final class Routes {
    private Routes() {}

    public static final int SLOTS = 3;
    private static final Gson GSON = new Gson();
    private static final int MAX = 20 * 60 * 10; // 10 minutes

    public static final List<double[]> current = new ArrayList<>();   // x, y, z, yaw, pitch
    private static boolean recording, playing;
    private static double playPos;
    private static String dim = "";
    public static String status = "";

    public static boolean recording() { return recording; }
    public static boolean playing() { return playing; }
    public static double playIndex() { return playPos; }

    public static void startRecording(Minecraft mc) {
        current.clear();
        playing = false;
        recording = true;
        dim = mc.level == null ? "" : Modules.dimName(mc);
        status = "Recording...";
    }

    public static void stopRecording() {
        recording = false;
        status = "Recorded " + current.size() / 20 + "s";
    }

    public static void play() {
        if (current.size() < 2) {
            status = "Nothing recorded";
            return;
        }
        recording = false;
        playing = true;
        playPos = 0;
        status = "Playing";
    }

    public static void stopPlaying() {
        playing = false;
    }

    public static void clear() {
        current.clear();
        recording = false;
        playing = false;
        status = "Cleared";
    }

    public static void tick(Minecraft mc, SnipConfig cfg) {
        if (mc.player == null) return;
        if (recording && current.size() < MAX) {
            current.add(new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYRot(), mc.player.getXRot()});
        } else if (recording) {
            stopRecording();
        }
        if (playing) {
            playPos += Math.max(1, cfg.routeSpeed);
            if (playPos >= current.size() - 1) {
                playing = false;
                status = "Finished";
            }
        }
    }

    /** Position of the replay marker, or null. */
    public static double[] marker() {
        if (!playing || current.size() < 2) return null;
        int i = (int) Math.min(current.size() - 2, playPos);
        double f = playPos - i;
        double[] a = current.get(i), b = current.get(i + 1);
        return new double[]{a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f};
    }

    private static Path file(int slot) {
        return FabricLoader.getInstance().getConfigDir().resolve("snip-route-" + slot + ".json");
    }

    public static boolean hasSlot(int slot) {
        return Files.exists(file(slot));
    }

    public static void save(int slot) {
        try {
            Files.writeString(file(slot), GSON.toJson(current));
            status = "Saved to slot " + slot;
        } catch (Exception e) {
            status = "Could not save";
        }
    }

    public static void load(int slot) {
        try {
            double[][] arr = GSON.fromJson(Files.readString(file(slot)), double[][].class);
            current.clear();
            for (double[] d : arr) current.add(d);
            recording = false;
            playing = false;
            status = "Loaded slot " + slot + " (" + current.size() / 20 + "s)";
        } catch (Exception e) {
            status = "Slot " + slot + " is empty";
        }
    }
}
