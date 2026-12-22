package dev.snip;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;

/**
 * Emotes performed with ordinary player actions (arm swings, head turns, sneaking, jumping), so other
 * players see them too. Open the wheel with its hotkey (hold, move toward an emote, release).
 */
public final class Emotes {
    private Emotes() {}

    public static final String[] NAMES = {"Wave", "Spin", "Nod", "Shake", "Bow", "Dance", "Jump", "Cheer"};
    private static final int[] LENGTH = {26, 20, 22, 24, 26, 30, 6, 22};

    private static int active = -1, t;
    private static float baseYaw, basePitch;
    private static long startMs;

    public static boolean running() { return active >= 0; }

    public static void start(Minecraft mc, int index) {
        if (mc.player == null || index < 0 || index >= NAMES.length) return;
        stop(mc);
        active = index;
        t = 0;
        startMs = System.currentTimeMillis();
        baseYaw = mc.player.getYRot();
        basePitch = mc.player.getXRot();
    }

    public static void stop(Minecraft mc) {
        if (active >= 0 && mc.player != null) {
            mc.options.keyShift.setDown(false);
            mc.options.keyJump.setDown(false);
        }
        active = -1;
    }

    private static double ease(double x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }

    /** Called every frame, so head and body turns are smooth instead of stepping 20 times a second. */
    public static void frame(Minecraft mc, SnipConfig cfg) {
        if (active < 0 || mc.player == null || !cfg.emotesOn || mc.screen != null) return;
        var p = mc.player;
        double k = Math.max(0, Math.min(1, (System.currentTimeMillis() - startMs) / (LENGTH[active] * 50.0)));
        float yaw = Float.NaN, pitch = Float.NaN;
        switch (active) {
            case 1 -> yaw = (float) (baseYaw + 360.0 * ease(k)); // spin, eased in and out
            case 2 -> pitch = (float) (basePitch + 26 * Math.sin(k * Math.PI * 4));
            case 3 -> yaw = (float) (baseYaw + 34 * Math.sin(k * Math.PI * 4));
            case 4 -> {
                double e = k < 0.4 ? ease(k / 0.4) : (k < 0.65 ? 1 : 1 - ease((k - 0.65) / 0.35));
                pitch = (float) (basePitch + 62 * e);
            }
            case 5 -> yaw = (float) (baseYaw + 25 * Math.sin(k * Math.PI * 6));
            default -> { }
        }
        if (!Float.isNaN(yaw)) {
            p.setYRot(yaw);
            p.yRotO = yaw;
        }
        if (!Float.isNaN(pitch)) {
            p.setXRot(pitch);
            p.xRotO = pitch;
        }
    }

    public static void tick(Minecraft mc, SnipConfig cfg) {
        if (active < 0) return;
        if (mc.player == null || !cfg.emotesOn || mc.screen != null) {
            stop(mc);
            return;
        }
        var p = mc.player;
        int len = LENGTH[active];
        double k = t / (double) len;
        switch (active) {
            case 0 -> { // wave
                if (t % 6 == 0) p.swing(InteractionHand.MAIN_HAND);
            }
            case 1, 2, 3, 4 -> { } // turned smoothly every frame, see frame()
            case 5 -> { // dance
                mc.options.keyShift.setDown((t / 3) % 2 == 0);
            }
            case 6 -> mc.options.keyJump.setDown(t < 2); // jump
            case 7 -> { // cheer
                mc.options.keyJump.setDown(t % 11 < 2);
                if (t % 4 == 0) p.swing(InteractionHand.MAIN_HAND);
            }
            default -> { }
        }
        if (++t >= len) {
            if (active == 4 || active == 2) {
                p.setXRot(basePitch);
            }
            stop(mc);
        }
    }
}
