package com.example.giantessmod;

import com.mojang.brigadier.arguments.DoubleArgumentType;

import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

@EventBusSubscriber(modid = GiantessMod.MODID)
public class SizeHandler {
    static final String KILLS = "gm_kills", TARGET = "gm_target", LAST_STEP = "gm_laststep";
    public static final double MIN = 0.25, MAX = 16.0;     // 16 = vanilla attribute cap
    public static final double GROWTH_PER_10_KILLS = 0.5;
    public static final double STOMP_THRESHOLD = 3.0;

    public static double getTarget(Player p) {
        CompoundTag d = p.getPersistentData();
        return d.contains(TARGET) ? d.getDouble(TARGET) : 1.0;
    }

    public static void setTarget(Player p, double t) {
        double old = getTarget(p);
        t = Mth.clamp(t, MIN, MAX);
        if (t == old) return;
        p.getPersistentData().putDouble(TARGET, t);

        boolean grow = t > old;
        SoundEvent s = grow ? GiantessMod.GROW.get() : GiantessMod.SHRINK.get();
        float size = (float) p.getAttributeValue(Attributes.SCALE);
        float vol = Math.min(4f, 1f + size * 0.3f);
        float pitch = Math.max(0.5f, 1.15f - size * 0.04f);
        p.level().playSound(null, p.blockPosition(), s, SoundSource.PLAYERS, vol, pitch);
    }

    public static void changeTarget(Player p, double delta) {
        setTarget(p, getTarget(p) + delta);
    }

    // ---- every 10 kills -> grow ----
    @SubscribeEvent
    public static void onKill(LivingDeathEvent e) {
        if (e.getSource().getEntity() instanceof ServerPlayer p && !(e.getEntity() instanceof Player)) {
            CompoundTag d = p.getPersistentData();
            int kills = d.getInt(KILLS) + 1;
            if (kills >= 10) {
                kills = 0;
                changeTarget(p, GROWTH_PER_10_KILLS);
            }
            d.putInt(KILLS, kills);
        }
    }

    // ---- hostile mobs drop shards ----
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent e) {
        if (e.getSource().getEntity() instanceof ServerPlayer && e.getEntity() instanceof Enemy) {
            RandomSource r = e.getEntity().getRandom();
            Level lvl = e.getEntity().level();
            if (r.nextFloat() < 0.10f) drop(e, lvl, GiantessMod.GROWTH_SHARD.get());
            if (r.nextFloat() < 0.05f) drop(e, lvl, GiantessMod.SHRINK_SHARD.get());
        }
    }

    private static void drop(LivingDropsEvent e, Level lvl, Item item) {
        Entity m = e.getEntity();
        e.getDrops().add(new ItemEntity(lvl, m.getX(), m.getY(), m.getZ(), new ItemStack(item)));
    }

    // ---- animate toward target, footstep stomps ----
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;

        AttributeInstance scale = p.getAttribute(Attributes.SCALE);
        double cur = scale.getBaseValue(), target = getTarget(p);

        if (Math.abs(target - cur) > 0.001) {
            // ease-out: fast at first, slows near the target (~2-3 seconds)
            double step = (target - cur) * 0.06;
            double min = 0.004 * Math.signum(target - cur);
            cur += Math.abs(step) > Math.abs(min) ? step : min;
            if (Math.abs(target - cur) < 0.005) cur = target;
            scale.setBaseValue(cur);
            applyScaledStats(p, cur);
        }

        if (cur >= STOMP_THRESHOLD && p.onGround() && p.walkDist > 0) {
            CompoundTag d = p.getPersistentData();
            int stepIndex = (int) (p.walkDist / (cur * 1.2));
            if (stepIndex != d.getInt(LAST_STEP)) {
                d.putInt(LAST_STEP, stepIndex);
                stomp(p, cur, 1.0);
            }
        }
    }

    /** Stomp sound + shockwave. power 1.0 = normal footstep. */
    static void stomp(ServerPlayer p, double scale, double power) {
        float vol = (float) Math.min(4.0, scale / 3.0 * power);
        float pitch = (float) Math.max(0.4, 1.2 - scale / 20.0);
        p.level().playSound(null, p.blockPosition(), GiantessMod.STOMP.get(),
                SoundSource.PLAYERS, vol, pitch);
        CrushHandler.shockwave(p, scale, power);
    }

    // Landing from a jump/fall: big stomp, no fall damage
    @SubscribeEvent
    public static void onFall(LivingFallEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            double s = p.getAttributeValue(Attributes.SCALE);
            if (s >= STOMP_THRESHOLD && e.getDistance() > 1.5f) {
                e.setDamageMultiplier(0f);
                stomp(p, s, 1.0 + Math.min(2.0, e.getDistance() / 8.0));
            }
        }
    }

    // Head/shoulders inside a ceiling while growing shouldn't suffocate you
    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent e) {
        if (e.getEntity() instanceof Player p
                && p.getAttributeValue(Attributes.SCALE) > 1.5
                && e.getSource().is(DamageTypes.IN_WALL)) {
            e.setCanceled(true);
        }
    }

    // Scale doesn't change reach / step height / speed by itself
    static void applyScaledStats(Player p, double s) {
        p.getAttribute(Attributes.BLOCK_INTERACTION_RANGE).setBaseValue(4.5 * s);
        p.getAttribute(Attributes.ENTITY_INTERACTION_RANGE).setBaseValue(3.0 * s);
        p.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(0.6 * s);
        p.getAttribute(Attributes.SAFE_FALL_DISTANCE).setBaseValue(3.0 * s);
        p.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.1 * Math.sqrt(s));
        p.getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(0.42 * Math.sqrt(s));
    }

    // Keep size after death (delete this handler if you want size to reset)
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone e) {
        e.getEntity().getPersistentData().merge(e.getOriginal().getPersistentData());
    }

    // /giantess set <size>   (ops only, handy for testing)
    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("giantess")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("set")
                        .then(Commands.argument("size", DoubleArgumentType.doubleArg(MIN, MAX))
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    setTarget(p, DoubleArgumentType.getDouble(ctx, "size"));
                                    return 1;
                                }))));
    }
}
