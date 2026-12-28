package com.example.giantessmod;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A hostile humanoid "monster girl" in the style of vanilla mobs. Five variants share this class.
 * They can become giantesses: some spawn huge, they have random growth spurts, and they grow a little
 * every time they hit a player. Killing one opens the steal-an-attribute popup.
 */
public class MonsterGirl extends Monster {

    public enum Variant {
        //     id               name              hp  dmg  speed  specialty   egg colors
        ZOMBIE("zombie_girl",   "Zombie Girl",    30, 4.0, 0.23, "health",   0x5a965a, 0x2d4a40),
        SKELETON("skeleton_girl", "Skeleton Girl", 20, 3.0, 0.30, "speed",    0xd8d8cc, 0x3c3c46),
        CREEPER("creeper_girl", "Creeper Girl",   16, 6.0, 0.26, "strength", 0x4fbf4f, 0x1a1a1a),
        ENDER("ender_girl",     "Ender Girl",     40, 5.0, 0.32, "size",     0x2a1c38, 0xdc5af5),
        SLIME("slime_girl",     "Slime Girl",     24, 3.0, 0.25, "jump",     0x6edc6e, 0xb4ffb4);

        public final String id, displayName, specialty;
        public final double hp, dmg, speed;
        public final int eggPrimary, eggSecondary;
        public final ResourceLocation texture;

        Variant(String id, String displayName, double hp, double dmg, double speed, String specialty,
                int eggPrimary, int eggSecondary) {
            this.id = id;
            this.displayName = displayName;
            this.hp = hp;
            this.dmg = dmg;
            this.speed = speed;
            this.specialty = specialty;
            this.eggPrimary = eggPrimary;
            this.eggSecondary = eggSecondary;
            this.texture = ResourceLocation.fromNamespaceAndPath(GiantessMod.MODID, "textures/entity/" + id + ".png");
        }
    }

    static final double MAX_GIRL_SCALE = 8.0;

    private final Variant variant;
    private double gTarget = 1.0, gVel = 0.0, appliedScale = -1;

    public MonsterGirl(EntityType<? extends MonsterGirl> type, Level level, Variant variant) {
        super(type, level);
        this.variant = variant;
        this.xpReward = 10;
    }

    public Variant getVariant() {
        return variant;
    }

    public static AttributeSupplier.Builder createAttributes(Variant v) {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, v.hp)
                .add(Attributes.ATTACK_DAMAGE, v.dmg)
                .add(Attributes.MOVEMENT_SPEED, v.speed)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.1, false));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ---------------- size / growth ----------------

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance diff,
                                        MobSpawnType type, @Nullable SpawnGroupData data) {
        data = super.finalizeSpawn(level, diff, type, data);
        RandomSource r = level.getRandom();
        // ~8% of natural spawns are already giantesses
        double s = r.nextFloat() < 0.08f ? 3.0 + r.nextDouble() * 2.5 : 0.95 + r.nextDouble() * 0.35;
        gTarget = s;
        gVel = 0;
        getAttribute(Attributes.SCALE).setBaseValue(s);
        applyScale(s, true);
        return data;
    }

    /** Scales health / damage / speed / step height with size (the SCALE attribute alone doesn't). */
    private void applyScale(double s, boolean fullHeal) {
        appliedScale = s;
        double oldMax = getMaxHealth();
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(variant.hp * Math.pow(s, 1.3));
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(variant.dmg * Math.sqrt(s));
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(variant.speed * Math.sqrt(s));
        getAttribute(Attributes.STEP_HEIGHT).setBaseValue(0.6 * s);
        getAttribute(Attributes.SAFE_FALL_DISTANCE).setBaseValue(3.0 * s);
        double newMax = getMaxHealth();
        setHealth(fullHeal ? (float) newMax : (float) (getHealth() * newMax / Math.max(1.0, oldMax)));
    }

    /** A growth spurt: raises the target size; the spring animation in aiStep does the rest. */
    public void spurt(double amount, boolean big) {
        if (!(level() instanceof ServerLevel sl)) return;
        double cur = getAttribute(Attributes.SCALE).getBaseValue();
        if (gTarget >= MAX_GIRL_SCALE) return;
        gTarget = Math.min(MAX_GIRL_SCALE, gTarget + amount);
        Fx.burst(sl, this, true);
        float vol = (float) Math.min(4.0, 1.0 + cur * 0.3);
        sl.playSound(null, blockPosition(), (big ? GiantessMod.GROW_BIG : GiantessMod.GROW).get(),
                SoundSource.HOSTILE, vol, 1.0f);
        if (big) Fx.shake(sl, getX(), getY(), getZ(), 0.8f, 40);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) return;

        var scaleAttr = getAttribute(Attributes.SCALE);
        double cur = scaleAttr.getBaseValue();
        if (appliedScale < 0) appliedScale = cur;

        if (Math.abs(gTarget - cur) > 0.0005 || Math.abs(gVel) > 0.0003) {
            // same spring as the player: slight overshoot, then settle
            gVel = (gVel + (gTarget - cur) * SizeHandler.SPRING_K) * SizeHandler.SPRING_DAMP;
            cur = Mth.clamp(cur + gVel, 0.0625, 16.0);
            if (Math.abs(gTarget - cur) < 0.004 && Math.abs(gVel) < 0.0006) {
                cur = gTarget;
                gVel = 0;
            }
            scaleAttr.setBaseValue(cur);
            if (Math.abs(cur - appliedScale) > 0.03) applyScale(cur, false);
            if (Math.abs(gVel) > 0.002 && tickCount % 2 == 0) {
                Fx.aura((ServerLevel) level(), this, gVel > 0, tickCount);
            }
        }

        // random growth spurts (small ~ every 2.5 min, big ~ every 15 min on average)
        if (random.nextInt(18000) == 0) spurt(0.8 + random.nextDouble() * 0.7, true);
        else if (random.nextInt(3000) == 0) spurt(0.1 + random.nextDouble() * 0.2, false);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && target instanceof Player) spurt(0.12, false);   // grows a little with every hit
        return hit;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        double s = getAttributeValue(Attributes.SCALE);
        if (s >= SizeHandler.STOMP_THRESHOLD && level() instanceof ServerLevel sl) {
            float vol = (float) Math.min(4.0, s / 3.0);
            float pitch = (float) Math.max(0.6, 1.2 - s / 20.0);
            sl.playSound(null, blockPosition(), GiantessMod.STOMP.get(), SoundSource.HOSTILE, vol, pitch);
            Fx.shake(sl, getX(), getY(), getZ(), (float) Math.min(1.2, s / 6.0), 8);
        } else {
            super.playStepSound(pos, state);
        }
    }

    // ---------------- persistence ----------------

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putDouble("gTarget", gTarget);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        gTarget = tag.contains("gTarget") ? tag.getDouble("gTarget")
                : getAttribute(Attributes.SCALE).getBaseValue();
        appliedScale = getAttribute(Attributes.SCALE).getBaseValue();
    }

    // ---------------- sounds (vanilla ones, per variant) ----------------

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return switch (variant) {
            case ZOMBIE -> SoundEvents.ZOMBIE_AMBIENT;
            case SKELETON -> SoundEvents.SKELETON_AMBIENT;
            case ENDER -> SoundEvents.ENDERMAN_AMBIENT;
            default -> null;
        };
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return switch (variant) {
            case ZOMBIE -> SoundEvents.ZOMBIE_HURT;
            case SKELETON -> SoundEvents.SKELETON_HURT;
            case CREEPER -> SoundEvents.CREEPER_HURT;
            case ENDER -> SoundEvents.ENDERMAN_HURT;
            case SLIME -> SoundEvents.SLIME_HURT;
        };
    }

    @Override
    protected SoundEvent getDeathSound() {
        return switch (variant) {
            case ZOMBIE -> SoundEvents.ZOMBIE_DEATH;
            case SKELETON -> SoundEvents.SKELETON_DEATH;
            case CREEPER -> SoundEvents.CREEPER_DEATH;
            case ENDER -> SoundEvents.ENDERMAN_DEATH;
            case SLIME -> SoundEvents.SLIME_DEATH;
        };
    }
}
