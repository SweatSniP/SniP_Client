package dev.snip;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 3D cosmetics built from coloured boxes: hats, face items, shoulder pets, capes and auras.
 * They are drawn by your own game, so only you see them (in third person or freecam).
 */
public final class Cosmetics3D {
    private Cosmetics3D() {}

    public static final String[] HATS = {"None", "Crown", "Devil horns", "Cat ears", "Top hat", "Halo", "Wizard hat", "Bunny ears"};
    public static final String[] FACES = {"None", "Sunglasses", "Ninja mask", "Eye patch", "Moustache", "Goggles"};
    public static final String[] PETS = {"None", "Cat", "Parrot", "Slime", "Fox"};
    public static final String[] CAPES = {"None", "Solid", "Stripes", "Fade", "Rainbow"};
    public static final String[] RINGS = {"None", "Foot ring", "Double halo", "Orbiting crystals", "Spiral"};

    /** A set of right handed axes: L (left), U (up), F (forward), made from a yaw and pitch in degrees. */
    private static final class Frame {
        final Vec3 base, L, U, F;

        Frame(Vec3 base, double yawDeg, double pitchDeg) {
            this.base = base;
            double y = Math.toRadians(yawDeg), p = Math.toRadians(pitchDeg);
            F = new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
            L = new Vec3(Math.cos(y), 0, Math.sin(y));
            U = F.cross(L);
        }

        /** Point at (right, up, forward) from the base. */
        Vec3 at(double right, double up, double fwd) {
            return new Vec3(base.x - L.x * right + U.x * up + F.x * fwd,
                base.y - L.y * right + U.y * up + F.y * fwd,
                base.z - L.z * right + U.z * up + F.z * fwd);
        }

        void box(double right, double up, double fwd, double hr, double hu, double hf, int rgb, float a) {
            SolidRenderer.obox(at(right, up, fwd), L, U, F, hr, hu, hf,
                ((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, a, true);
        }
    }

    public static void draw(Minecraft mc, SnipConfig cfg, float pt) {
        Player p = mc.player;
        if (p == null || p.isSpectator()) return;
        if (mc.options.getCameraType().isFirstPerson() && !Freecam.active()) return;

        double x = Mth.lerp(pt, p.xo, p.getX()), y = Mth.lerp(pt, p.yo, p.getY()), z = Mth.lerp(pt, p.zo, p.getZ());
        double bodyYaw = Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot);
        double headYaw = Mth.rotLerp(pt, p.yHeadRotO, p.yHeadRot);
        double headPitch = Mth.lerp(pt, p.xRotO, p.getXRot());
        double eye = p.getEyeHeight();
        double time = (p.tickCount + pt);
        int A = cfg.cosColA & 0xFFFFFF, B = cfg.cosColB & 0xFFFFFF;

        Frame head = new Frame(new Vec3(x, y + eye, z), headYaw, headPitch);
        hat(cfg.cosHat, head, new Vec3(x, y + eye, z), time, A, B);
        face(cfg.cosFace, head, A, B);

        Frame body = new Frame(new Vec3(x, y, z), bodyYaw, 0);
        if (cfg.cosPet > 0) pet(cfg.cosPet, body, eye, cfg.cosPetSide == 0 ? 1 : -1, time, A, B);
        if (cfg.cosCape > 0) cape(cfg.cosCape, p, body, eye, time, A, B);
        if (cfg.cosRing > 0) ring(cfg.cosRing, new Vec3(x, y, z), p.getBbHeight(), time, A, B);
    }

    // ---------- hats ----------

    private static void hat(int id, Frame h, Vec3 headPos, double time, int A, int B) {
        switch (id) {
            case 1 -> { // crown
                for (int s = -1; s <= 1; s += 2) {
                    h.box(0, 0.30, s * 0.26, 0.26, 0.05, 0.015, A, 1f);
                    h.box(s * 0.26, 0.30, 0, 0.015, 0.05, 0.26, A, 1f);
                }
                for (int i = -1; i <= 1; i++) {
                    for (int j = -1; j <= 1; j++) {
                        if (i == 0 && j == 0) continue;
                        h.box(i * 0.235, 0.39, j * 0.235, 0.03, 0.06, 0.03, A, 1f);
                    }
                }
                h.box(0, 0.30, 0.268, 0.03, 0.03, 0.006, B, 1f);
            }
            case 2 -> { // devil horns
                for (int s = -1; s <= 1; s += 2) {
                    h.box(s * 0.20, 0.29, 0, 0.055, 0.04, 0.055, A, 1f);
                    h.box(s * 0.25, 0.38, 0, 0.045, 0.05, 0.045, A, 1f);
                    h.box(s * 0.30, 0.47, 0, 0.035, 0.05, 0.035, A, 1f);
                    h.box(s * 0.33, 0.55, 0, 0.022, 0.04, 0.022, B, 1f);
                }
            }
            case 3 -> { // cat ears
                for (int s = -1; s <= 1; s += 2) {
                    h.box(s * 0.17, 0.30, 0.02, 0.07, 0.05, 0.03, A, 1f);
                    h.box(s * 0.17, 0.375, 0.02, 0.045, 0.035, 0.03, A, 1f);
                    h.box(s * 0.17, 0.305, 0.052, 0.04, 0.04, 0.004, B, 1f);
                }
            }
            case 4 -> { // top hat
                h.box(0, 0.275, 0, 0.38, 0.015, 0.38, A, 1f);
                h.box(0, 0.45, 0, 0.24, 0.16, 0.24, A, 1f);
                h.box(0, 0.33, 0, 0.246, 0.03, 0.246, B, 1f);
            }
            case 5 -> { // halo, flat and slowly turning
                Frame flat = new Frame(headPos.add(0, 0.55, 0), 0, 0);
                for (int i = 0; i < 14; i++) {
                    double a = time * 0.04 + i * Math.PI * 2 / 14;
                    Frame seg = new Frame(flat.at(Math.cos(a) * 0.34, 0, Math.sin(a) * 0.34), Math.toDegrees(a) + 90, 0);
                    seg.box(0, 0, 0, 0.065, 0.014, 0.022, A, 0.95f);
                }
            }
            case 6 -> { // wizard hat
                h.box(0, 0.275, 0, 0.38, 0.012, 0.38, A, 1f);
                h.box(0, 0.36, 0, 0.25, 0.08, 0.25, A, 1f);
                h.box(0, 0.285, 0, 0.256, 0.02, 0.256, B, 1f);
                h.box(0, 0.48, 0.01, 0.18, 0.045, 0.18, A, 1f);
                h.box(0, 0.58, 0.03, 0.12, 0.055, 0.12, A, 1f);
                h.box(0, 0.68, 0.06, 0.07, 0.055, 0.07, A, 1f);
                h.box(0, 0.77, 0.10, 0.035, 0.04, 0.035, B, 1f);
            }
            case 7 -> { // bunny ears
                for (int s = -1; s <= 1; s += 2) {
                    h.box(s * 0.12, 0.58, 0, 0.05, 0.28, 0.02, A, 1f);
                    h.box(s * 0.12, 0.58, 0.021, 0.027, 0.22, 0.003, B, 1f);
                }
            }
            default -> { }
        }
    }

    // ---------- face ----------

    private static void face(int id, Frame h, int A, int B) {
        int dark = 0x15151F;
        switch (id) {
            case 1 -> { // sunglasses
                for (int s = -1; s <= 1; s += 2) {
                    h.box(s * 0.125, 0.04, 0.256, 0.1, 0.06, 0.01, dark, 1f);
                    h.box(s * 0.255, 0.075, 0.12, 0.008, 0.012, 0.14, A, 1f);
                }
                h.box(0, 0.075, 0.256, 0.03, 0.014, 0.01, A, 1f);
                h.box(0, 0.10, 0.256, 0.23, 0.012, 0.01, A, 1f);
            }
            case 2 -> { // ninja mask over nose and mouth
                h.box(0, -0.11, 0.004, 0.258, 0.115, 0.258, A, 1f);
                h.box(0, -0.01, 0.004, 0.259, 0.012, 0.259, B, 1f);
            }
            case 3 -> { // eye patch
                h.box(0.125, 0.04, 0.256, 0.065, 0.06, 0.01, dark, 1f);
                h.box(0, 0.10, 0, 0.259, 0.012, 0.259, dark, 1f);
            }
            case 4 -> { // moustache
                h.box(0, -0.075, 0.256, 0.11, 0.025, 0.012, A, 1f);
                for (int s = -1; s <= 1; s += 2) h.box(s * 0.13, -0.055, 0.256, 0.04, 0.03, 0.012, A, 1f);
            }
            case 5 -> { // goggles
                for (int s = -1; s <= 1; s += 2) {
                    h.box(s * 0.125, 0.04, 0.262, 0.1, 0.07, 0.02, A, 1f);
                    h.box(s * 0.125, 0.04, 0.275, 0.07, 0.045, 0.006, B, 0.9f);
                }
                h.box(0, 0.05, 0.262, 0.03, 0.02, 0.02, A, 1f);
                h.box(0, 0.05, 0, 0.262, 0.03, 0.262, dark, 1f);
            }
            default -> { }
        }
    }

    // ---------- shoulder pets ----------

    private static void pet(int id, Frame b, double eye, int side, double time, int A, int B) {
        double bob = Math.sin(time * 0.12) * 0.012;
        double shoulderUp = Math.max(0.9, eye - 0.2);
        double px = side * 0.36;
        int white = 0xF2F2F2, dark = 0x15151F;
        switch (id) {
            case 1 -> { // cat
                b.box(px, shoulderUp + 0.08 + bob, 0, 0.07, 0.07, 0.1, A, 1f);
                b.box(px, shoulderUp + 0.20 + bob, 0.10, 0.06, 0.055, 0.055, A, 1f);
                b.box(px - 0.04, shoulderUp + 0.27 + bob, 0.10, 0.02, 0.025, 0.012, A, 1f);
                b.box(px + 0.04, shoulderUp + 0.27 + bob, 0.10, 0.02, 0.025, 0.012, A, 1f);
                b.box(px, shoulderUp + 0.18 + bob, 0.158, 0.03, 0.025, 0.01, B, 1f);
                b.box(px - 0.025, shoulderUp + 0.215 + bob, 0.156, 0.012, 0.012, 0.004, dark, 1f);
                b.box(px + 0.025, shoulderUp + 0.215 + bob, 0.156, 0.012, 0.012, 0.004, dark, 1f);
                double sway = Math.sin(time * 0.2) * 0.03;
                b.box(px + sway, shoulderUp + 0.12 + bob, -0.15, 0.02, 0.02, 0.075, A, 1f);
                b.box(px + sway * 1.6, shoulderUp + 0.17 + bob, -0.22, 0.02, 0.045, 0.02, B, 1f);
            }
            case 2 -> { // parrot
                b.box(px, shoulderUp + 0.10 + bob, 0, 0.05, 0.09, 0.05, A, 1f);
                b.box(px, shoulderUp + 0.23 + bob, 0.03, 0.04, 0.04, 0.04, A, 1f);
                b.box(px, shoulderUp + 0.22 + bob, 0.08, 0.015, 0.02, 0.02, 0xFFD23C, 1f);
                b.box(px - 0.055, shoulderUp + 0.10 + bob, -0.01, 0.01, 0.07, 0.04, B, 1f);
                b.box(px + 0.055, shoulderUp + 0.10 + bob, -0.01, 0.01, 0.07, 0.04, B, 1f);
                b.box(px, shoulderUp + 0.03 + bob, -0.08, 0.02, 0.01, 0.05, B, 1f);
                b.box(px - 0.022, shoulderUp + 0.245 + bob, 0.068, 0.008, 0.008, 0.003, dark, 1f);
                b.box(px + 0.022, shoulderUp + 0.245 + bob, 0.068, 0.008, 0.008, 0.003, dark, 1f);
            }
            case 3 -> { // slime
                double sq = 1 + Math.sin(time * 0.2) * 0.07;
                double hh = 0.1 * sq;
                b.box(px, shoulderUp + hh + bob, 0, 0.1 / Math.sqrt(sq), hh, 0.1 / Math.sqrt(sq), A, 0.65f);
                b.box(px, shoulderUp + hh + bob, 0, 0.05, 0.05, 0.05, B, 0.9f);
                b.box(px - 0.04, shoulderUp + hh + 0.03 + bob, 0.101 / Math.sqrt(sq), 0.02, 0.02, 0.003, dark, 1f);
                b.box(px + 0.04, shoulderUp + hh + 0.03 + bob, 0.101 / Math.sqrt(sq), 0.02, 0.02, 0.003, dark, 1f);
            }
            case 4 -> { // fox
                b.box(px, shoulderUp + 0.07 + bob, 0, 0.06, 0.06, 0.11, A, 1f);
                b.box(px, shoulderUp + 0.17 + bob, 0.12, 0.055, 0.05, 0.05, A, 1f);
                b.box(px, shoulderUp + 0.15 + bob, 0.175, 0.025, 0.02, 0.02, white, 1f);
                b.box(px - 0.04, shoulderUp + 0.235 + bob, 0.12, 0.02, 0.03, 0.012, A, 1f);
                b.box(px + 0.04, shoulderUp + 0.235 + bob, 0.12, 0.02, 0.03, 0.012, A, 1f);
                double sway = Math.sin(time * 0.15) * 0.025;
                b.box(px + sway, shoulderUp + 0.09 + bob, -0.18, 0.035, 0.035, 0.09, A, 1f);
                b.box(px + sway * 1.4, shoulderUp + 0.09 + bob, -0.27, 0.036, 0.036, 0.03, white, 1f);
            }
            default -> { }
        }
    }

    // ---------- cape ----------

    private static void cape(int style, Player p, Frame body, double eye, double time, int A, int B) {
        double speed = p.getDeltaMovement().horizontalDistance();
        double fwdSpeed = Math.min(1.0, speed * 3);
        double hingeUp = Math.max(0.9, eye - 0.12);
        double back = -0.15;
        double len = 0.2;
        double angle = 5;
        Vec3 hinge = body.at(0, hingeUp, back);
        for (int seg = 0; seg < 6; seg++) {
            angle += 3 + fwdSpeed * 14 + Math.sin(time * 0.15 + seg * 0.7) * (1.5 + fwdSpeed * 2.5);
            double a = Math.min(80, angle);
            Frame f = new Frame(hinge, bodyYawOf(body), a);
            // the segment hangs down and back from the hinge
            Vec3 down = f.U.scale(-len);
            Vec3 center = hinge.add(down.scale(0.5));
            for (int strip = 0; strip < 4; strip++) {
                int col = switch (style) {
                    case 2 -> (strip % 2 == 0) ? A : B;
                    case 3 -> Colors.lerp(A, B, seg / 5f);
                    case 4 -> Colors.rainbow(System.currentTimeMillis(), 3, seg * 0.12f + strip * 0.03f);
                    default -> A;
                };
                double off = (strip - 1.5) * 0.15;
                Vec3 c = center.add(f.L.scale(-off));
                SolidRenderer.obox(c, f.L, f.U, f.F, 0.075, len / 2 + 0.002, 0.012,
                    ((col >> 16) & 255) / 255f, ((col >> 8) & 255) / 255f, (col & 255) / 255f, 1f, true);
            }
            hinge = hinge.add(down);
        }
    }

    private static double bodyYawOf(Frame body) {
        // recover the yaw from the forward vector of the body frame
        return Math.toDegrees(Math.atan2(-body.F.x, body.F.z));
    }

    // ---------- rings and orbiting things ----------

    private static void ring(int id, Vec3 feet, double height, double time, int A, int B) {
        switch (id) {
            case 1 -> ringAt(feet.add(0, 0.05, 0), 0.7, 18, time * 0.05, A, 0.9f);
            case 2 -> {
                ringAt(feet.add(0, height * 0.55, 0), 0.65, 16, time * 0.05, A, 0.9f);
                ringAt(feet.add(0, height * 0.55 + 0.12, 0), 0.5, 14, -time * 0.07, B, 0.9f);
            }
            case 3 -> {
                for (int i = 0; i < 4; i++) {
                    double a = time * 0.06 + i * Math.PI / 2;
                    Vec3 c = feet.add(Math.cos(a) * 0.95, height * 0.6 + Math.sin(time * 0.1 + i) * 0.12, Math.sin(a) * 0.95);
                    Frame f = new Frame(c, time * 4 + i * 40, 35);
                    f.box(0, 0, 0, 0.06, 0.1, 0.06, (i % 2 == 0) ? A : B, 0.95f);
                }
            }
            case 4 -> {
                for (int i = 0; i < 26; i++) {
                    double a = time * 0.08 + i * 0.5;
                    double yy = (i / 26.0) * (height + 0.3);
                    Frame f = new Frame(feet.add(Math.cos(a) * 0.55, yy, Math.sin(a) * 0.55), Math.toDegrees(a) + 90, 0);
                    f.box(0, 0, 0, 0.05, 0.02, 0.02, Colors.lerp(A, B, i / 25f), 0.95f);
                }
            }
            default -> { }
        }
    }

    private static void ringAt(Vec3 c, double r, int n, double spin, int col, float a) {
        for (int i = 0; i < n; i++) {
            double ang = spin + i * Math.PI * 2 / n;
            Frame f = new Frame(c.add(Math.cos(ang) * r, 0, Math.sin(ang) * r), Math.toDegrees(ang) + 90, 0);
            f.box(0, 0, 0, Math.PI * r / n * 1.05, 0.018, 0.022, col, a);
        }
    }
}
