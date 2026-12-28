package com.example.giantessmod;

import com.mojang.brigadier.arguments.DoubleArgumentType;

import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = GiantessMod.MODID)
public class SizeHandler {
    static final String KILLS = "gm_kills", TARGET = "gm_target", LAST_STEP = "gm_laststep", VEL = "gm_vel";
    public static final double MIN = 0.25, MAX = 16.0;     // 16 = vanilla attribute cap
    public static final double GROWTH_PER_10_KILLS = 0.5;
    public static final double STOMP_THRESHOLD = 3.0;

    // Growth animation = a damped spring: it speeds up, slightly overshoots the target size, then settles (~3.5 s).
    // Lower K / higher DAMP = slower and less bouncy.
    public static final double SPRING_K = 0.02, SPRING_DAMP = 0.86;

    // Random growth spurts (chance per tick): small ~ every 3 min, big ~ every 15 min on average
    static final int SMALL_SPURT_ONE_IN = 3600, BIG_SPURT_ONE_IN = 18000;
    static final boolean PLAY_VOICE_ON_SPURTS = true;   // set false to drop the voice clip

    public static double getTarget(Player p) {
        CompoundTag d = p.getPersistentData();
        return d.contains(TARGET) ? d.getDouble(TARGET) : 1.0;
    }

    /** Set the size the player will animate toward. */
    public static void setTarget(Player p, double t, boolean voice, boolean big) {
        double old = getTarget(p);
        t = Mth.clamp(t, MIN, MAX);
        if (t == old) return;
        p.getPersistentData().putDouble(TARGET, t);

        boolean grow = t > old;
        float size = (float) p.getAttributeValue(Attributes.SCALE);
        float vol = Math.min(4f, 1f + size * 0.3f);
        SoundEvent s = !grow ? GiantessMod.SHRINK.get() : (big ? GiantessMod.GROW_BIG.get() : GiantessMod.GROW.get());
        p.level().playSound(null, p.blockPosition(), s, SoundSource.PLAYERS, vol, 1.0f);
        if (grow && voice && PLAY_VOICE_ON_SPURTS) {
            p.level().playSound(null, p.blockPosition(), GiantessMod.GROW_VOICE.get(),
                    SoundSource.PLAYERS, Math.min(2f, 0.8f + size * 0.1f), 1.0f);
        }
        if (p instanceof ServerPlayer sp) Fx.burst(sp.serverLevel(), sp, grow);
    }

    public static void setTarget(Player p, double t) {
        setTarget(p, t, false, false);
    }

    public static void changeTarget(Player p, double delta) {
        setTarget(p, getTarget(p) + delta);
    }

    /** A growth spurt: bigger sound, voice clip, particles and camera shake. */
    public static void spurt(ServerPlayer p, double amount, boolean big) {
        double t = getTarget(p);
        if (t >= MAX - 0.01) return;
        setTarget(p, t + amount, true, big);
        p.displayClientMessage(Component.literal(big ? "\u2726 Big growth spurt!" : "\u2726 Growth spurt"), true);
        Fx.shake(p.serverLevel(), p.getX(), p.getY(), p.getZ(), big ? 1.2f : 0.4f, big ? 50 : 20);
    }

    // ---- every 10 kills -> grow; monster girls open the steal popup ----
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
            if (e.getEntity() instanceof MonsterGirl g) StealHandler.offer(p, g);
        }
    }

    // ---- hostile mobs drop shards (monster girls drop growth shards much more often) ----
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent e) {
        if (e.getSource().getEntity() instanceof ServerPlayer && e.getEntity() instanceof Enemy) {
            RandomSource r = e.getEntity().getRandom();
            Level lvl = e.getEntity().level();
            float growChance = e.getEntity() instanceof MonsterGirl ? 0.35f : 0.10f;
            if (r.nextFloat() < growChance) drop(e, lvl, GiantessMod.GROWTH_SHARD.get());
            if (r.nextFloat() < 0.05f) drop(e, lvl, GiantessMod.SHRINK_SHARD.get());
        }
    }

    private static void drop(LivingDropsEvent e, Level lvl, Item item) {
        Entity m = e.getEntity();
        e.getDrops().add(new ItemEntity(lvl, m.getX(), m.getY(), m.getZ(), new ItemStack(item)));
    }

    // ---- spring animation toward target, random spurts, footstep stomps ----
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;

        CompoundTag d = p.getPersistentData();
        AttributeInstance scale = p.getAttribute(Attributes.SCALE);
        double cur = scale.getBaseValue(), target = getTarget(p), vel = d.getDouble(VEL);

        if (Math.abs(target - cur) > 0.0005 || Math.abs(vel) > 0.0003) {
            vel = (vel + (target - cur) * SPRING_K) * SPRING_DAMP;
            cur = Mth.clamp(cur + vel, 0.0625, MAX);
            if (Math.abs(target - cur) < 0.004 && Math.abs(vel) < 0.0006) {
                cur = target;
                vel = 0;
            }
            scale.setBaseValue(cur);
            d.putDouble(VEL, vel);
            applyScaledStats(p, cur);
            if (Math.abs(vel) > 0.002 && p.tickCount % 2 == 0) {
                Fx.aura(p.serverLevel(), p, vel > 0, p.tickCount);
            }
        }

        // random growth spurts
        if (!p.isSpectator() && target < MAX - 0.3) {
            RandomSource r = p.getRandom();
            if (r.nextInt(BIG_SPURT_ONE_IN) == 0) spurt(p, 0.6 + r.nextDouble() * 0.9, true);
            else if (r.nextInt(SMALL_SPURT_ONE_IN) == 0) spurt(p, 0.1 + r.nextDouble() * 0.2, false);
        }

        // stolen attributes (re-applied once a second so they survive death/relog)
        if (p.tickCount % 20 == 0) StealHandler.applyModifiers(p);

        if (cur >= STOMP_THRESHOLD && p.onGround() && p.walkDist > 0) {
            int stepIndex = (int) (p.walkDist / (cur * 1.2));
            if (stepIndex != d.getInt(LAST_STEP)) {
                d.putInt(LAST_STEP, stepIndex);
                stomp(p, cur, 1.0);
            }
        }
    }

    /** Stomp sound + shockwave + camera shake. power 1.0 = normal footstep. */
    static void stomp(ServerPlayer p, double scale, double power) {
        float vol = (float) Math.min(4.0, scale / 3.0 * power);
        float pitch = (float) Math.max(0.6, 1.2 - scale / 20.0);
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

    // Keep size, kills and stolen stats after death (delete this handler if you want everything to reset)
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone e) {
        e.getEntity().getPersistentData().merge(e.getOriginal().getPersistentData());
    }

    /*
     * /giantess set <size>   (op)  jump to a size, animated
     * /giantess spurt [big]  (op)  trigger a growth spurt to preview the animation
     * /giantess steal        (anyone) re-open the steal popup if you closed it without choosing
     */
    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("giantess")
                .then(Commands.literal("set")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.argument("size", DoubleArgumentType.doubleArg(MIN, MAX))
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    setTarget(p, DoubleArgumentType.getDouble(ctx, "size"));
                                    return 1;
                                })))
                .then(Commands.literal("spurt")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> {
                            spurt(ctx.getSource().getPlayerOrException(), 0.2, false);
                            return 1;
                        })
                        .then(Commands.literal("big").executes(ctx -> {
                            spurt(ctx.getSource().getPlayerOrException(), 1.0, true);
                            return 1;
                        })))
                .then(Commands.literal("steal")
                        .executes(ctx -> StealHandler.open(ctx.getSource().getPlayerOrException()) ? 1 : 0)));
    }
}
