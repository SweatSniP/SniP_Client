package dev.snip;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** Small quality-of-life modules: fullbright, zoom, death position, screenshots. */
public final class Modules {
    private Modules() {}

    public static boolean zoomHeld;
    /** Set when the exact-zoom hook in GameRenderer is active; then the FOV option is left alone. */
    public static boolean fovMixinSeen;

    public static double zoomFactor() {
        return zooming ? zoomNow : 1.0;
    }

    private static boolean addedNv;
    private static boolean zooming;
    private static int savedFov = -1;
    private static double zoomNow = 1.0;
    private static boolean wasDead;

    public static void register() {
        // never leave the game with a changed field of view
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> restoreFov(mc));
    }

    public static void tick(Minecraft mc, SnipConfig cfg) {
        if (mc.player == null || mc.level == null) {
            addedNv = false;
            return;
        }
        fullbright(mc, cfg);
        death(mc, cfg);
    }

    // ---------- fullbright ----------

    private static void fullbright(Minecraft mc, SnipConfig cfg) {
        boolean has = mc.player.hasEffect(MobEffects.NIGHT_VISION);
        if (cfg.fullbright) {
            if (!has) {
                mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, MobEffectInstance.INFINITE_DURATION, 0, false, false));
                addedNv = true;
            }
        } else if (addedNv) {
            if (has) mc.player.removeEffect(MobEffects.NIGHT_VISION);
            addedNv = false;
        }
    }

    // ---------- zoom ----------

    private static int lastSlot = -1;
    private static double savedSens = -1;
    private static java.lang.reflect.Field fovField;
    private static boolean fovReflectFailed;

    /**
     * Called every frame. While the zoom key is held the mouse wheel changes the zoom (the hotbar slot is put
     * back every frame, so you do not scroll through your hotbar). The FOV option is changed directly, and put
     * back when you let go.
     */
    public static void zoomFrame(Minecraft mc, SnipConfig cfg) {
        boolean want = cfg.zoomEnabled && zoomHeld && mc.player != null && mc.screen == null;
        if (want && !zooming) {
            savedFov = mc.options.fov().get();
            try { savedSens = mc.options.sensitivity().get(); } catch (Throwable t) { savedSens = -1; }
            zooming = true;
            zoomNow = 1.0;
            lastSlot = mc.player.getInventory().getSelectedSlot();
        }
        if (!zooming) return;

        if (want && cfg.zoomScroll) {
            int cur = mc.player.getInventory().getSelectedSlot();
            if (cur != lastSlot) {
                int delta = ((cur - lastSlot) % 9 + 13) % 9 - 4; // shortest way round the hotbar, -4..4
                // scrolling up moves to a lower slot in vanilla, and zooms in here
                cfg.zoomStrength = (int) Math.max(11, Math.min(MAX_ZOOM, Math.round(cfg.zoomStrength * Math.pow(1.16, -delta))));
                mc.player.getInventory().setSelectedSlot(lastSlot);
            }
        } else if (want) {
            lastSlot = mc.player.getInventory().getSelectedSlot();
        }

        double target = want ? Math.max(1.0, cfg.zoomStrength / 10.0) : 1.0;
        zoomNow = cfg.zoomSmooth ? zoomNow + (target - zoomNow) * 0.3 : target;

        if (!want && Math.abs(zoomNow - 1.0) < 0.03) {
            restoreFov(mc);
            return;
        }
        if (!fovMixinSeen) {
            int fov = (int) Math.round(savedFov / zoomNow);
            setFov(mc, Math.max(1, Math.min(110, fov)));
        }
        if (cfg.zoomSens && savedSens > 0) {
            try { mc.options.sensitivity().set(Math.max(0.01, savedSens / Math.sqrt(zoomNow))); } catch (Throwable ignored) { }
        }
    }

    public static final int MAX_ZOOM = 1000;

    /** The option normally refuses a field of view under 30, so below that the stored value is written directly. */
    private static void setFov(Minecraft mc, int fov) {
        if (fov >= 30 || fovReflectFailed) {
            mc.options.fov().set(Math.max(30, fov));
            return;
        }
        try {
            if (fovField == null) {
                mc.options.fov().set(31);
                for (java.lang.reflect.Field f : mc.options.fov().getClass().getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType() != Object.class) continue;
                    f.setAccessible(true);
                    Object v = f.get(mc.options.fov());
                    if (v instanceof Integer i && i == 31) { fovField = f; break; }
                }
                if (fovField == null) { fovReflectFailed = true; mc.options.fov().set(30); return; }
            }
            fovField.set(mc.options.fov(), fov);
        } catch (Throwable t) {
            fovReflectFailed = true;
            mc.options.fov().set(30);
        }
    }

    /** Kept for older callers. The wheel is handled in zoomFrame now. */
    public static boolean scroll(SnipConfig cfg, double amount) {
        return false;
    }

    private static void restoreFov(Minecraft mc) {
        try {
            if (savedFov > 0 && mc.options != null) {
                if (fovField != null && !fovReflectFailed) {
                    try { fovField.set(mc.options.fov(), 31); } catch (Throwable ignored) { }
                }
                mc.options.fov().set(savedFov);
            }
            if (savedSens > 0 && mc.options != null) mc.options.sensitivity().set(savedSens);
        } catch (Throwable ignored) { }
        savedFov = -1;
        savedSens = -1;
        lastSlot = -1;
        zooming = false;
        zoomNow = 1.0;
    }

    // ---------- death position ----------

    private static void death(Minecraft mc, SnipConfig cfg) {
        boolean dead = mc.player.isDeadOrDying() || mc.player.getHealth() <= 0f;
        if (dead && !wasDead && cfg.deathPos) {
            cfg.deathX = mc.player.getX();
            cfg.deathY = mc.player.getY();
            cfg.deathZ = mc.player.getZ();
            cfg.deathDim = dimName(mc);
            cfg.hasDeath = true;
            if (cfg.deathChat) {
                mc.player.displayClientMessage(Component.literal(String.format("[SniP] You died at %d, %d, %d (%s)",
                    (int) cfg.deathX, (int) cfg.deathY, (int) cfg.deathZ, cfg.deathDim)), false);
            }
            if (cfg.shotOnDeath) screenshot(mc);
        }
        wasDead = dead;
    }

    /** "overworld", "the_nether" or "the_end" (parsed from the key's text so it does not depend on mappings). */
    public static String dimName(Minecraft mc) {
        String t = String.valueOf(mc.level.dimension());
        int i = t.lastIndexOf('/');
        if (i >= 0) t = t.substring(i + 1);
        t = t.replace("]", "").trim();
        int c = t.indexOf(':');
        return c >= 0 ? t.substring(c + 1) : t;
    }

    /** True if the saved death point is in the dimension the player is in right now. */
    public static boolean deathHere(Minecraft mc, SnipConfig cfg) {
        return cfg.hasDeath && mc.level != null && cfg.deathDim.equals(dimName(mc));
    }

    // ---------- screenshots ----------

    public static void screenshot(Minecraft mc) {
        Screenshot.grab(mc.gameDirectory, mc.getMainRenderTarget(),
            msg -> mc.execute(() -> mc.gui.getChat().addMessage(msg)));
    }
}
