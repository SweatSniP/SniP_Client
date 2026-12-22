package dev.snip;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;

/**
 * Particle cosmetics around your player: halo, wings, orbiting orbs, trail and aura.
 * They are drawn by your own game, so you see them in third person or freecam; other players do not.
 */
public final class Cosmetics {
    private Cosmetics() {}

    public static final String[] PARTICLE_NAMES = {
        "End rod", "Flame", "Soul fire", "Hearts", "Happy", "Snow", "Sparks", "Glow", "Witch", "Cherry", "Notes", "Crit"
    };

    private static ParticleOptions particle(int i) {
        switch (Math.floorMod(i, PARTICLE_NAMES.length)) {
            case 1: return ParticleTypes.FLAME;
            case 2: return ParticleTypes.SOUL_FIRE_FLAME;
            case 3: return ParticleTypes.HEART;
            case 4: return ParticleTypes.HAPPY_VILLAGER;
            case 5: return ParticleTypes.SNOWFLAKE;
            case 6: return ParticleTypes.ELECTRIC_SPARK;
            case 7: return ParticleTypes.GLOW;
            case 8: return ParticleTypes.WITCH;
            case 9: return ParticleTypes.CHERRY_LEAVES;
            case 10: return ParticleTypes.NOTE;
            case 11: return ParticleTypes.CRIT;
            default: return ParticleTypes.END_ROD;
        }
    }

    public static void tick(Minecraft mc, SnipConfig cfg) {
        if (!cfg.cosOn || mc.player == null || mc.level == null) return;
        if (cfg.cosThirdOnly && mc.options.getCameraType().isFirstPerson() && !Freecam.active()) return;
        if (mc.player.isSpectator()) return;

        Player p = mc.player;
        ParticleOptions opt = particle(cfg.cosParticle);
        double size = Math.max(0.2, cfg.cosSize / 10.0);
        int dens = Math.max(1, cfg.cosDensity);
        double spin = (p.tickCount * (0.05 + cfg.cosSpeed * 0.02));
        double yaw = Math.toRadians(p.yBodyRot);
        // direction pointing out of the player's back, and to the right
        double bx = Math.sin(yaw), bz = -Math.cos(yaw);
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        double x = p.getX(), y = p.getY(), z = p.getZ();
        double h = p.getBbHeight();

        if (cfg.cosHalo) {
            for (int i = 0; i < dens; i++) {
                double a = spin * 3 + i * Math.PI * 2 / dens;
                mc.level.addParticle(opt, x + Math.cos(a) * 0.38 * size * 2, y + h + 0.25, z + Math.sin(a) * 0.38 * size * 2, 0, 0, 0);
            }
        }
        if (cfg.cosWings) {
            double flap = Math.sin(p.tickCount * 0.25) * 0.15;
            for (int side = -1; side <= 1; side += 2) {
                for (int i = 1; i <= 4 + dens; i++) {
                    double out = i * 0.17 * size * 2;
                    double up = h * 0.72 + Math.sin(i * 0.6) * 0.25 * size * 2 - i * 0.02 + flap * i * 0.3;
                    if (p.tickCount % 2 == 0) {
                        mc.level.addParticle(opt, x + bx * 0.28 + rx * side * out, y + up, z + bz * 0.28 + rz * side * out, 0, 0, 0);
                    }
                }
            }
        }
        if (cfg.cosOrbs) {
            for (int s = 0; s < 3; s++) {
                double a = spin * 2 + s * Math.PI * 2 / 3;
                mc.level.addParticle(opt, x + Math.cos(a) * 0.7 * size * 2, y + h * 0.65 + Math.sin(a * 1.5) * 0.15, z + Math.sin(a) * 0.7 * size * 2, 0, 0, 0);
            }
        }
        if (cfg.cosTrail && p.getDeltaMovement().horizontalDistanceSqr() > 0.0004) {
            for (int i = 0; i < dens; i++) {
                mc.level.addParticle(opt, x + (Math.random() - 0.5) * 0.4, y + 0.1 + Math.random() * 0.3, z + (Math.random() - 0.5) * 0.4, 0, 0.01, 0);
            }
        }
        if (cfg.cosAura && p.tickCount % 2 == 0) {
            for (int i = 0; i < dens; i++) {
                double a = Math.random() * Math.PI * 2, e = Math.random() * h;
                double r = 0.5 * size * 2;
                mc.level.addParticle(opt, x + Math.cos(a) * r, y + e, z + Math.sin(a) * r, 0, 0.02, 0);
            }
        }
    }
}
