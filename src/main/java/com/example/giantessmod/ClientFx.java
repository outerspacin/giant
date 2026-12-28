package com.example.giantessmod;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Client-only camera animation:
 *  - FOV stretches outward while you grow and pinches inward while you shrink
 *  - a dizzy camera roll while your size is changing
 *  - decaying camera shake from stomps, collapses and growth spurts (via ShakePayload)
 * Growth speed is read from your own SCALE attribute, so no extra networking is needed for that part.
 */
@EventBusSubscriber(modid = GiantessMod.MODID, value = Dist.CLIENT)
public class ClientFx {
    private static double lastScale = -1, fovKick = 0, intensity = 0;
    private static float shakeStrength = 0;
    private static int shakeTicks = 0, shakeMax = 1;

    public static void shake(double x, double y, double z, float strength, int ticks) {
        Player p = Minecraft.getInstance().player;
        if (p == null) return;
        double dist = p.position().distanceTo(new Vec3(x, y, z));
        float s = (float) (strength * Math.max(0, 1 - dist / 80.0));
        float current = shakeStrength * ((float) shakeTicks / shakeMax);
        if (s > current) {
            shakeStrength = s;
            shakeTicks = ticks;
            shakeMax = Math.max(1, ticks);
        }
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null || mc.isPaused()) return;

        double s = p.getAttributeValue(Attributes.SCALE);
        if (lastScale < 0) lastScale = s;
        double d = s - lastScale;     // growth per tick
        lastScale = s;

        double targetKick = Mth.clamp(d * 350.0, -20.0, 20.0);
        fovKick += (targetKick - fovKick) * 0.25;
        intensity += (Math.min(1.0, Math.abs(d) * 30.0) - intensity) * 0.3;
        if (shakeTicks > 0) shakeTicks--;
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov e) {
        e.setFOV(e.getFOV() + fovKick);
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float t = mc.level.getGameTime() + (float) e.getPartialTick();

        float roll = (float) (Math.sin(t * 1.7) * intensity * 1.5);
        float pitch = 0, yaw = 0;
        if (shakeTicks > 0) {
            float amp = shakeStrength * (shakeTicks / (float) shakeMax);
            pitch += (float) Math.sin(t * 3.1) * amp * 3.0f;
            yaw += (float) Math.cos(t * 2.3) * amp * 2.0f;
            roll += (float) Math.sin(t * 2.7) * amp * 2.0f;
        }
        e.setRoll(e.getRoll() + roll);
        e.setPitch(e.getPitch() + pitch);
        e.setYaw(e.getYaw() + yaw);
    }
}
