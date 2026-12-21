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

    public static boolean running() { return active >= 0; }

    public static void start(Minecraft mc, int index) {
        if (mc.player == null || index < 0 || index >= NAMES.length) return;
        stop(mc);
        active = index;
        t = 0;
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
            case 1 -> p.setYRot(p.getYRot() + 18f); // spin
            case 2 -> p.setXRot((float) (basePitch + 26 * Math.sin(k * Math.PI * 4))); // nod
            case 3 -> p.setYRot((float) (baseYaw + 34 * Math.sin(k * Math.PI * 4))); // shake head
            case 4 -> { // bow
                double e = k < 0.4 ? k / 0.4 : (k < 0.65 ? 1 : 1 - (k - 0.65) / 0.35);
                p.setXRot((float) (basePitch + 62 * Math.max(0, Math.min(1, e))));
            }
            case 5 -> { // dance
                mc.options.keyShift.setDown((t / 3) % 2 == 0);
                p.setYRot((float) (baseYaw + 25 * Math.sin(k * Math.PI * 6)));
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
