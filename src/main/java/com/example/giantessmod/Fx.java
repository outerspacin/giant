package com.example.giantessmod;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server-side visual effects: particle animations for growing/shrinking, and camera-shake packets. */
public class Fx {

    /** Camera shake for everyone within 96 blocks (strength fades with distance on the client). */
    public static void shake(ServerLevel level, double x, double y, double z, float strength, int ticks) {
        PacketDistributor.sendToPlayersNear(level, null, x, y, z, 96,
                new ShakePayload(x, y, z, strength, ticks));
    }

    /**
     * One-shot burst when a growth/shrink begins.
     * Grow: expanding shockwave ring of clouds + rising sparkle column.
     * Shrink: purple vortex collapsing inward + sinking sparkles.
     */
    public static void burst(ServerLevel l, Entity e, boolean grow) {
        double w = Math.max(0.6, e.getBbWidth()), h = e.getBbHeight();
        ParticleOptions ring = grow ? ParticleTypes.CLOUD : ParticleTypes.WITCH;
        for (int i = 0; i < 36; i++) {
            double a = i * Math.PI * 2 / 36, cx = Math.cos(a), cz = Math.sin(a);
            if (grow) {
                l.sendParticles(ring, e.getX() + cx * w * 0.6, e.getY() + 0.1, e.getZ() + cz * w * 0.6,
                        0, cx, 0.05, cz, 0.35);
            } else {
                l.sendParticles(ring, e.getX() + cx * w * 1.8, e.getY() + 0.2, e.getZ() + cz * w * 1.8,
                        0, -cx, 0.05, -cz, 0.3);
            }
        }
        ParticleOptions column = grow ? ParticleTypes.END_ROD : ParticleTypes.PORTAL;
        for (int i = 0; i < 28; i++) {
            double a = l.random.nextDouble() * Math.PI * 2;
            l.sendParticles(column,
                    e.getX() + Math.cos(a) * w * 0.5, e.getY() + l.random.nextDouble() * h,
                    e.getZ() + Math.sin(a) * w * 0.5,
                    0, 0, grow ? 0.6 : -0.3, 0, 0.1);
        }
    }

    /** Called every other tick while the size is actively changing: a spiral of sparkles around the body. */
    public static void aura(ServerLevel l, Entity e, boolean grow, int tick) {
        double w = Math.max(0.6, e.getBbWidth()), h = e.getBbHeight();
        ParticleOptions p = grow ? ParticleTypes.END_ROD : ParticleTypes.WITCH;
        for (int k = 0; k < 3; k++) {
            double a = tick * 0.45 + k * 2.1;
            double frac = ((tick * 0.04) + k * 0.33) % 1.0;
            if (!grow) frac = 1.0 - frac;   // shrink spirals downward
            double r = w * 0.9;
            l.sendParticles(p, e.getX() + Math.cos(a) * r, e.getY() + frac * h, e.getZ() + Math.sin(a) * r,
                    0, 0, grow ? 0.25 : -0.15, 0, 0.1);
        }
    }
}
