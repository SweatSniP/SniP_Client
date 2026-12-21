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

    /** Called every frame. Changes the FOV option while the zoom key is held and puts it back afterwards. */
    public static void zoomFrame(Minecraft mc, SnipConfig cfg) {
        boolean want = cfg.zoomEnabled && zoomHeld && mc.player != null && mc.screen == null;
        if (want && !zooming) {
            savedFov = mc.options.fov().get();
            zooming = true;
            zoomNow = 1.0;
        }
        if (!zooming) return;

        double target = want ? Math.max(1.0, cfg.zoomStrength / 10.0) : 1.0;
        zoomNow = cfg.zoomSmooth ? zoomNow + (target - zoomNow) * 0.35 : target;

        if (!want && Math.abs(zoomNow - 1.0) < 0.02) {
            restoreFov(mc);
            return;
        }
        int fov = (int) Math.round(savedFov / zoomNow);
        mc.options.fov().set(Math.max(30, Math.min(110, fov)));
    }

    /** Mouse wheel while zooming changes the zoom strength. Returns true if it was used. */
    public static boolean scroll(SnipConfig cfg, double amount) {
        if (!zooming || !zoomHeld || !cfg.zoomScroll) return false;
        cfg.zoomStrength = Math.max(15, Math.min(120, cfg.zoomStrength + (amount > 0 ? 5 : -5)));
        return true;
    }

    private static void restoreFov(Minecraft mc) {
        if (savedFov > 0 && mc.options != null) mc.options.fov().set(savedFov);
        savedFov = -1;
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
