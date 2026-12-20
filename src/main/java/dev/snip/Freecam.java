package dev.snip;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;

/**
 * Camera-only flight. The camera detaches onto a client-side stand-in entity and flies through walls;
 * your real character stays where it is, and movement/click input is blocked while it is active.
 */
public final class Freecam {
    private Freecam() {}

    private static RemotePlayer cam;
    private static double x, y, z;
    private static long lastNanos;

    public static boolean active() { return cam != null; }

    public static void toggle(Minecraft mc) {
        if (cam != null) stop(mc);
        else start(mc);
    }

    private static void start(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;
        cam = new RemotePlayer(mc.level, p.getGameProfile());
        x = p.getX();
        y = p.getY();
        z = p.getZ();
        apply(p);
        mc.setCameraEntity(cam);
        lastNanos = System.nanoTime();
    }

    public static void stop(Minecraft mc) {
        if (cam == null) return;
        cam = null;
        if (mc.player != null) mc.setCameraEntity(mc.player);
    }

    /** Called at the start of every tick: stop the real player from reacting to movement and click keys. */
    public static void suppressInput(Minecraft mc) {
        if (cam == null) return;
        mc.options.keyUp.setDown(false);
        mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keyJump.setDown(false);
        mc.options.keyShift.setDown(false);
        mc.options.keySprint.setDown(false);
        mc.options.keyAttack.setDown(false);
        mc.options.keyUse.setDown(false);
        mc.options.keyPickItem.setDown(false);
        while (mc.options.keyAttack.consumeClick()) { }
        while (mc.options.keyUse.consumeClick()) { }
        while (mc.options.keyPickItem.consumeClick()) { }
    }

    private static boolean down(Minecraft mc, KeyMapping km) {
        InputConstants.Key k = km.getKey();
        if (k.getType() != InputConstants.Type.KEYSYM) return false;
        return InputConstants.isKeyDown(mc.getWindow(), k.getValue());
    }

    /** Called every rendered frame. */
    public static void frame(Minecraft mc, SnipConfig cfg) {
        if (cam == null) return;
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || cam.level() != mc.level) {
            stop(mc);
            return;
        }

        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - lastNanos) / 1_000_000_000.0);
        lastNanos = now;

        if (mc.screen == null) {
            double yaw = Math.toRadians(p.getYRot());
            double fx = -Math.sin(yaw), fz = Math.cos(yaw);   // forward
            double rx = -Math.cos(yaw), rz = -Math.sin(yaw);  // right

            double mx = 0, mz = 0, my = 0;
            if (down(mc, mc.options.keyUp)) { mx += fx; mz += fz; }
            if (down(mc, mc.options.keyDown)) { mx -= fx; mz -= fz; }
            if (down(mc, mc.options.keyRight)) { mx += rx; mz += rz; }
            if (down(mc, mc.options.keyLeft)) { mx -= rx; mz -= rz; }
            double len = Math.sqrt(mx * mx + mz * mz);
            if (len > 0) { mx /= len; mz /= len; }
            if (down(mc, mc.options.keyJump)) my += 1;
            if (down(mc, mc.options.keyShift)) my -= 1;

            double speed = cfg.freecamSpeed * (down(mc, mc.options.keySprint) ? 3.0 : 1.0);
            x += mx * speed * dt;
            y += my * speed * dt;
            z += mz * speed * dt;
        }
        apply(p);
    }

    private static void apply(LocalPlayer p) {
        cam.setPos(x, y, z);
        cam.xo = x;
        cam.yo = y;
        cam.zo = z;
        cam.setYRot(p.getYRot());
        cam.setXRot(p.getXRot());
        cam.yRotO = p.getYRot();
        cam.xRotO = p.getXRot();
        cam.setYHeadRot(p.getYRot());
        cam.yHeadRotO = p.getYRot();
    }
}
