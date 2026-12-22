package dev.snip;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Hit marker, hit/kill sounds, low health warning, damage tint, TNT timers and pickup popups. */
public final class Feedback {
    private Feedback() {}

    // ---------- combat ----------

    private static Entity pending;
    private static float pendingHp;
    private static int pendingTicks;
    private static boolean wasAttack;
    private static long hitAt, killAt;
    private static long dmgAt;
    private static float lastHp = -1;
    private static int warnCooldown;
    private static boolean lowNow;

    public static void tick(Minecraft mc, SnipConfig cfg) {
        if (mc.player == null || mc.level == null) {
            pending = null;
            lastHp = -1;
            prev = null;
            return;
        }
        boolean attack = mc.options.keyAttack.isDown() && mc.screen == null;
        if (attack && !wasAttack && mc.hitResult instanceof EntityHitResult eh && eh.getEntity() instanceof LivingEntity le) {
            pending = le;
            pendingHp = le.getHealth();
            pendingTicks = 0;
        }
        wasAttack = attack;

        if (pending instanceof LivingEntity le) {
            pendingTicks++;
            boolean dead = le.isDeadOrDying() || le.getHealth() <= 0;
            if (dead) {
                killAt = hitAt = System.currentTimeMillis();
                Sounds.play(Sounds.KILL);
                pending = null;
            } else if (le.getHealth() < pendingHp - 0.01f) {
                hitAt = System.currentTimeMillis();
                Sounds.play(Sounds.HIT);
                pendingHp = le.getHealth();
                if (pendingTicks > 8) pending = null;
            } else if (pendingTicks > 8) {
                pending = null;
            }
        }

        // damage tint and low health
        float hp = mc.player.getHealth();
        if (lastHp >= 0 && hp < lastHp - 0.01f) dmgAt = System.currentTimeMillis();
        lastHp = hp;

        lowNow = cfg.lowHp && hp > 0 && hp <= cfg.lowHpAt && !mc.player.isCreative() && !mc.player.isSpectator();
        if (warnCooldown > 0) warnCooldown--;
        if (lowNow && warnCooldown == 0) {
            Sounds.play(Sounds.WARN);
            warnCooldown = 36;
        }

        pickups(mc, cfg);
    }

    // ---------- pickups ----------

    public record Pick(ItemStack stack, int count, long at) {}

    public static final List<Pick> PICKS = new ArrayList<>();
    private static Map<String, int[]> prev;

    private static void pickups(Minecraft mc, SnipConfig cfg) {
        if (mc.screen != null) {
            prev = null;
            return;
        }
        Map<String, int[]> now = new HashMap<>();
        Map<String, ItemStack> sample = new HashMap<>();
        var inv = mc.player.getInventory();
        int size = Math.min(41, inv.getContainerSize());
        for (int i = 0; i < size; i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) continue;
            String k = st.getItem().toString() + "|" + st.getHoverName().getString();
            now.computeIfAbsent(k, kk -> new int[1])[0] += st.getCount();
            sample.putIfAbsent(k, st);
        }
        if (prev != null) {
            for (Map.Entry<String, int[]> e : now.entrySet()) {
                int before = prev.containsKey(e.getKey()) ? prev.get(e.getKey())[0] : 0;
                int gain = e.getValue()[0] - before;
                if (gain > 0) addPick(sample.get(e.getKey()), gain, cfg);
            }
        }
        prev = now;
        long t = System.currentTimeMillis();
        PICKS.removeIf(p -> t - p.at() > 2800);
    }

    private static void addPick(ItemStack st, int gain, SnipConfig cfg) {
        long t = System.currentTimeMillis();
        for (int i = 0; i < PICKS.size(); i++) {
            Pick p = PICKS.get(i);
            if (ItemStack.isSameItemSameComponents(p.stack(), st) && t - p.at() < 2500) {
                PICKS.set(i, new Pick(p.stack(), p.count() + gain, t));
                return;
            }
        }
        ItemStack one = st.copy();
        one.setCount(1);
        PICKS.add(new Pick(one, gain, t));
        if (PICKS.size() > 6) PICKS.remove(0);
        Sounds.play(Sounds.PICK);
    }

    // ---------- screen overlays ----------

    public static void render(GuiGraphics g, Minecraft mc, SnipConfig cfg, DeltaTracker tracker) {
        int w = g.guiWidth(), h = g.guiHeight();
        long now = System.currentTimeMillis();

        // damage tint: whole screen flashes for a moment
        if (cfg.dmgTint && dmgAt > 0 && now - dmgAt < cfg.dmgTime) {
            double k = 1 - (now - dmgAt) / (double) cfg.dmgTime;
            int a = (int) (255 * cfg.dmgAlpha / 100.0 * k * k);
            if (a > 1) g.fill(0, 0, w, h, (a << 24) | (cfg.dmgColor & 0xFFFFFF));
        }

        // low health: red glow at the edges that pulses
        if (lowNow) {
            double pulse = 0.55 + 0.45 * Math.sin(now / 180.0);
            int a = (int) (110 * pulse);
            int band = Math.max(10, h / 6);
            int edge = (a << 24) | 0xFF0000;
            g.fillGradient(0, 0, w, band, edge, 0x00FF0000);
            g.fillGradient(0, h - band, w, h, 0x00FF0000, edge);
        }

        // hit marker around the crosshair
        if (cfg.hitMarker && hitAt > 0 && now - hitAt < cfg.hmTime) {
            boolean kill = now - killAt < cfg.hmTime && killAt == hitAt;
            double k = 1 - (now - hitAt) / (double) cfg.hmTime;
            int a = (int) (255 * Math.min(1, k * 1.6));
            int col = (a << 24) | ((kill ? cfg.hmKillColor : cfg.hmColor) & 0xFFFFFF);
            marker(g, w / 2, h / 2, cfg.hmSize + (int) ((1 - k) * 3), cfg.hmStyle, col);
        }

        // TNT countdowns, first person only
        if (cfg.tntTimer && mc.level != null && mc.options.getCameraType().isFirstPerson() && !Freecam.active()) {
            tnt(g, mc, w, h, tracker.getGameTimeDeltaPartialTick(false));
        }
    }

    private static void marker(GuiGraphics g, int cx, int cy, int s, int style, int col) {
        int gap = 3;
        if (style == 1) { // plus
            g.fill(cx - gap - s, cy, cx - gap, cy + 1, col);
            g.fill(cx + gap + 1, cy, cx + gap + 1 + s, cy + 1, col);
            g.fill(cx, cy - gap - s, cx + 1, cy - gap, col);
            g.fill(cx, cy + gap + 1, cx + 1, cy + gap + 1 + s, col);
        } else if (style == 2) { // ring of four dots
            for (int i = 0; i < 4; i++) {
                int dx = (i % 2 == 0 ? -1 : 1) * (gap + s / 2), dy = (i < 2 ? -1 : 1) * (gap + s / 2);
                g.fill(cx + dx - 1, cy + dy - 1, cx + dx + 1, cy + dy + 1, col);
            }
        } else { // diagonal X
            for (int d = 0; d < s; d++) {
                int o = gap + d;
                g.fill(cx - o - 1, cy - o - 1, cx - o, cy - o, col);
                g.fill(cx + o, cy - o - 1, cx + o + 1, cy - o, col);
                g.fill(cx - o - 1, cy + o, cx - o, cy + o + 1, col);
                g.fill(cx + o, cy + o, cx + o + 1, cy + o + 1, col);
            }
        }
    }

    // ---------- TNT ----------

    private static void tnt(GuiGraphics g, Minecraft mc, int w, int h, float pt) {
        var player = mc.player;
        Vec3 eye = player.getEyePosition(pt);
        double yaw = Math.toRadians(player.getViewYRot(pt)), pitch = Math.toRadians(player.getViewXRot(pt));
        // camera basis
        double fx = -Math.sin(yaw) * Math.cos(pitch), fy = -Math.sin(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
        double rx = -Math.cos(yaw), ry = 0, rz = -Math.sin(yaw);
        double ux = ry * fz - rz * fy, uy = rz * fx - rx * fz, uz = rx * fy - ry * fx;
        double tanH = Math.tan(Math.toRadians(mc.options.fov().get()) / 2.0);
        double aspect = w / (double) h;
        int shown = 0;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof PrimedTnt tnt)) continue;
            Vec3 p = new Vec3(Mth.lerp(pt, e.xo, e.getX()), Mth.lerp(pt, e.yo, e.getY()) + 1.3, Mth.lerp(pt, e.zo, e.getZ()));
            double dx = p.x - eye.x, dy = p.y - eye.y, dz = p.z - eye.z;
            double depth = dx * fx + dy * fy + dz * fz;
            if (depth < 0.3 || depth > 96) continue;
            double sx = (dx * rx + dy * ry + dz * rz) / depth / (tanH * aspect);
            double sy = (dx * ux + dy * uy + dz * uz) / depth / tanH;
            int px = (int) (w / 2.0 * (1 + sx)), py = (int) (h / 2.0 * (1 - sy));
            if (px < -40 || px > w + 40 || py < -20 || py > h + 20) continue;
            double secs = (tnt.getFuse() - pt) / 20.0;
            String s = String.format(Locale.ROOT, "%.1fs", Math.max(0, secs));
            int col = secs < 1 ? 0xFFFF4444 : (secs < 2 ? 0xFFFFAA33 : 0xFFFFFF55);
            float scale = (float) Math.max(0.8, Math.min(2.2, 9 / depth + 0.6));
            g.pose().pushMatrix();
            g.pose().translate(px, py);
            g.pose().scale(scale, scale);
            int tw = mc.font.width(s);
            g.fill(-tw / 2 - 2, -2, tw / 2 + 2, 10, 0x88000000);
            g.drawString(mc.font, s, -tw / 2, 0, col, true);
            g.pose().popMatrix();
            if (++shown > 24) break;
        }
    }
}
