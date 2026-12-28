package com.example.giantessmod;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Outgrowing a house:
 *  1. While you are GROWING and your hitbox overlaps blocks, the structure "strains":
 *     creaking sound, dust, and crack overlays that progress for ~1.5 s.
 *  2. Then the walls/roof give way: blocks are removed, some become flying debris
 *     (real falling-block entities thrown outward, roof pieces thrown upward),
 *     with wood-snap / glass-shatter / crumble sounds.
 *  3. If you simply WALK into a structure at full size, it gives way immediately.
 *
 * Terrain is protected by the data tag giantessmod:natural_terrain (edit the JSON to taste).
 */
@EventBusSubscriber(modid = GiantessMod.MODID)
public class CrushHandler {
    static final String STRESS = "gm_stress", SND_T = "gm_snd_t";
    static final double CRUSH_MIN_SCALE = 2.0;     // below this you can't break anything
    static final int STRESS_TICKS = 30;            // strain time before blocks give way
    static final int MAX_BREAKS_PER_TICK = 96;     // lag guard
    static final int MAX_DEBRIS_PER_TICK = 14;     // lag guard (falling-block entities)
    static final double MAX_HARDNESS = 30;         // obsidian (50) and bedrock (-1) survive

    static final TagKey<Block> NATURAL = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(GiantessMod.MODID, "natural_terrain"));

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.isSpectator()) return;
        double scale = p.getAttributeValue(Attributes.SCALE);
        if (scale < CRUSH_MIN_SCALE) return;

        ServerLevel level = p.serverLevel();
        CompoundTag d = p.getPersistentData();

        AABB box = p.getBoundingBox().inflate(0.05);
        int minY = Mth.floor(box.minY + 0.3);   // skip the ground you're standing on
        int maxY = Math.min(Mth.floor(box.maxY), level.getMaxBuildHeight() - 1);

        List<BlockPos> hits = new ArrayList<>();
        for (BlockPos bp : BlockPos.betweenClosed(
                Mth.floor(box.minX), minY, Mth.floor(box.minZ),
                Mth.floor(box.maxX), maxY, Mth.floor(box.maxZ))) {
            if (!level.isLoaded(bp)) continue;
            if (crushable(level, bp, level.getBlockState(bp))) hits.add(bp.immutable());
        }

        if (hits.isEmpty()) {
            d.putInt(STRESS, 0);
            return;
        }

        boolean growing = SizeHandler.getTarget(p) > scale + 0.01;
        int stress = d.getInt(STRESS) + 1;
        d.putInt(STRESS, stress);

        if (growing && stress < STRESS_TICKS) {
            // Strain phase: creak, dust, growing cracks
            if (stress == 1 || stress % 20 == 0) {
                play(level, p, GiantessMod.WOOD_CREAK.get(), scale, 0.9f + level.random.nextFloat() * 0.2f);
            }
            int progress = Math.min(9, stress * 10 / STRESS_TICKS);
            int n = 0;
            for (BlockPos bp : hits) {
                if (n++ >= 150) break;
                level.destroyBlockProgress(bp.hashCode(), bp, progress);
            }
            for (int i = 0; i < 3; i++) {
                BlockPos bp = hits.get(level.random.nextInt(hits.size()));
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(bp)),
                        bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0.05);
            }
            return;
        }

        crush(level, p, hits, scale, d);
    }

    static boolean crushable(ServerLevel l, BlockPos pos, BlockState s) {
        if (s.isAir() || s.is(NATURAL)) return false;
        if (s.getBlock() instanceof LiquidBlock) return false;
        float h = s.getDestroySpeed(l, pos);
        return h >= 0 && h <= MAX_HARDNESS;
    }

    static void crush(ServerLevel level, ServerPlayer p, List<BlockPos> hits, double scale, CompoundTag d) {
        Vec3 c = p.position().add(0, p.getBbHeight() * 0.5, 0);
        double top = p.getBoundingBox().maxY;
        RandomSource r = level.random;
        int broken = 0, debris = 0;
        boolean glass = false, wood = false, other = false;

        for (BlockPos bp : hits) {
            if (broken >= MAX_BREAKS_PER_TICK) break;
            BlockState st = level.getBlockState(bp);
            if (!crushable(level, bp, st)) continue;

            SoundType snd = st.getSoundType();
            if (snd == SoundType.GLASS) glass = true;
            else if (snd == SoundType.WOOD) wood = true;
            else other = true;

            boolean roof = bp.getY() > top - 2;
            boolean fling = debris < MAX_DEBRIS_PER_TICK
                    && st.isCollisionShapeFullBlock(level, bp)
                    && !st.hasBlockEntity()
                    && r.nextFloat() < (roof ? 0.6f : 0.35f);

            if (fling) {
                FallingBlockEntity fb = FallingBlockEntity.fall(level, bp, st);
                fb.dropItem = false;   // no item spam if it can't re-place
                Vec3 dir = new Vec3(bp.getX() + 0.5 - c.x, 0, bp.getZ() + 0.5 - c.z);
                dir = dir.lengthSqr() < 1e-3
                        ? new Vec3(r.nextDouble() - 0.5, 0, r.nextDouble() - 0.5).normalize()
                        : dir.normalize();
                double sp = (0.25 + 0.05 * Math.sqrt(scale)) * (0.6 + r.nextDouble() * 0.8);
                double up = 0.3 + r.nextDouble() * 0.4 + (roof ? 0.35 : 0);
                fb.setDeltaMovement(dir.x * sp, up, dir.z * sp);
                debris++;
            } else {
                if (r.nextFloat() < 0.04f) Block.dropResources(st, level, bp);   // a few drops
                level.removeBlock(bp, false);
                if (r.nextInt(3) == 0) {
                    level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, st),
                            bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, 6, 0.4, 0.4, 0.4, 0.1);
                }
            }
            level.destroyBlockProgress(bp.hashCode(), bp, -1);
            broken++;
        }
        if (broken == 0) return;

        // Rate-limited sounds so 90 blocks don't make 90 noises
        long now = level.getGameTime();
        if (now - d.getLong(SND_T) >= 6) {
            if (glass) play(level, p, GiantessMod.GLASS_BREAK.get(), scale, 1.0f);
            if (wood) play(level, p, GiantessMod.WOOD_SNAP.get(), scale, 0.9f + r.nextFloat() * 0.2f);
            if (other || broken > 20) play(level, p, GiantessMod.CRUMBLE.get(), scale, 0.9f + r.nextFloat() * 0.2f);
            d.putLong(SND_T, now);
            Fx.shake(level, p.getX(), p.getY(), p.getZ(), (float) Math.min(2.0, 0.6 + scale / 8.0), 25);
        }
    }

    /** Stomp shockwave: flings smaller creatures, hurts hostile ones. */
    public static void shockwave(ServerPlayer p, double scale, double power) {
        ServerLevel level = p.serverLevel();
        double radius = Math.min(40, scale * 1.6);
        AABB area = p.getBoundingBox().inflate(radius, 3, radius);

        for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, area, x -> x != p && x.isAlive())) {
            if (t instanceof Player) continue;                                  // no PvP
            if (t instanceof TamableAnimal ta && ta.isOwnedBy(p)) continue;     // spare your pets
            double ratio = scale / t.getAttributeValue(Attributes.SCALE);
            if (ratio < 3) continue;                                            // only much smaller things

            double dist = Math.max(0.5, t.distanceTo(p));
            if (dist > radius) continue;
            double falloff = 1.0 - dist / radius;
            Vec3 away = new Vec3(t.getX() - p.getX(), 0, t.getZ() - p.getZ());
            away = away.lengthSqr() < 1e-3 ? new Vec3(1, 0, 0) : away.normalize();
            double k = 0.9 * power * falloff;
            t.setDeltaMovement(t.getDeltaMovement().add(away.x * k, 0.35 + 0.5 * power * falloff, away.z * k));
            t.hurtMarked = true;

            if (t instanceof Enemy) {
                float dmg = (float) Math.min(40, ratio * power * 0.8 * falloff);
                if (dmg > 0.5f) t.hurt(level.damageSources().playerAttack(p), dmg);
            }
        }

        Fx.shake(level, p.getX(), p.getY(), p.getZ(), (float) Math.min(2.0, scale * power / 8.0), 12);

        double rr = Math.min(radius, scale * 0.9);
        for (int i = 0; i < 32; i++) {
            double a = i * Math.PI * 2 / 32;
            level.sendParticles(ParticleTypes.POOF, p.getX() + Math.cos(a) * rr, p.getY() + 0.1,
                    p.getZ() + Math.sin(a) * rr, 1, 0.1, 0.05, 0.1, 0.02);
        }
    }

    private static void play(ServerLevel level, ServerPlayer p, SoundEvent s, double scale, float pitchJitter) {
        float vol = Math.min(4f, 1f + (float) scale * 0.25f);
        float pitch = Math.max(0.5f, 1.15f - (float) scale * 0.04f) * pitchJitter;
        level.playSound(null, p.getX(), p.getY(), p.getZ(), s, SoundSource.BLOCKS, vol, pitch);
    }
}
