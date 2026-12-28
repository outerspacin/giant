package com.example.giantessmod;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Defeat a monster girl -> a "pending steal" is stored on the player and the popup opens.
 * The choice is validated on the server. Stolen amounts are stored as counts in the player's
 * persistent data and re-applied as attribute modifiers every second, so they survive death and relog.
 */
public class StealHandler {
    static final String PENDING = "gm_pending", STEALS = "gm_steals";
    public static final int MAX_STEALS = 25;   // per attribute

    public enum Stat {
        STRENGTH("strength", "Strength", "+1 attack damage per steal",
                Attributes.ATTACK_DAMAGE, AttributeModifier.Operation.ADD_VALUE, 1.0),
        HEALTH("health", "Health", "+1 heart per steal",
                Attributes.MAX_HEALTH, AttributeModifier.Operation.ADD_VALUE, 2.0),
        SPEED("speed", "Speed", "+6% movement speed per steal",
                Attributes.MOVEMENT_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, 0.06),
        AGILITY("agility", "Attack Speed", "+0.2 attack speed per steal",
                Attributes.ATTACK_SPEED, AttributeModifier.Operation.ADD_VALUE, 0.2),
        ARMOR("armor", "Armor", "+1 armor per steal",
                Attributes.ARMOR, AttributeModifier.Operation.ADD_VALUE, 1.0),
        JUMP("jump", "Jump", "+5% jump height per steal",
                Attributes.JUMP_STRENGTH, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, 0.05),
        LUCK("luck", "Luck", "+0.5 luck per steal",
                Attributes.LUCK, AttributeModifier.Operation.ADD_VALUE, 0.5),
        SIZE("size", "Size", "Grow +0.5 per steal (animated)", null, null, 0);

        public final String key, label, description;
        final Holder<Attribute> attribute;
        final AttributeModifier.Operation operation;
        final double perSteal;

        Stat(String key, String label, String description, Holder<Attribute> attribute,
             AttributeModifier.Operation operation, double perSteal) {
            this.key = key;
            this.label = label;
            this.description = description;
            this.attribute = attribute;
            this.operation = operation;
            this.perSteal = perSteal;
        }

        public static Stat byKey(String key) {
            for (Stat s : values()) if (s.key.equals(key)) return s;
            return null;
        }
    }

    /** A monster girl was killed by this player: remember it and open the popup. */
    public static void offer(ServerPlayer p, MonsterGirl g) {
        CompoundTag pend = new CompoundTag();
        pend.putString("name", g.getVariant().displayName);
        pend.putString("spec", g.getVariant().specialty);
        pend.putBoolean("giant", g.getAttribute(Attributes.SCALE).getBaseValue() >= 3.0);
        p.getPersistentData().put(PENDING, pend);
        open(p);
    }

    /** (Re)open the popup if a steal is pending. Used by /giantess steal too. */
    public static boolean open(ServerPlayer p) {
        CompoundTag d = p.getPersistentData();
        if (!d.contains(PENDING)) return false;
        CompoundTag pend = d.getCompound(PENDING);
        PacketDistributor.sendToPlayer(p, new OpenStealPayload(
                pend.getString("name"), pend.getString("spec"), pend.getBoolean("giant")));
        return true;
    }

    /** Server-side handling of the player's choice. */
    public static void choose(ServerPlayer p, String key) {
        CompoundTag d = p.getPersistentData();
        if (!d.contains(PENDING)) return;            // nothing to steal: ignore forged packets
        Stat s = Stat.byKey(key);
        if (s == null) return;
        CompoundTag pend = d.getCompound(PENDING);
        int gain = 1
                + (s.key.equals(pend.getString("spec")) ? 1 : 0)   // specialty bonus
                + (pend.getBoolean("giant") ? 1 : 0);              // giantess bonus
        d.remove(PENDING);

        if (s == Stat.SIZE) {
            SizeHandler.changeTarget(p, 0.5 * gain);
        } else {
            CompoundTag st = d.getCompound(STEALS);
            st.putInt(s.key, Math.min(MAX_STEALS, st.getInt(s.key) + gain));
            d.put(STEALS, st);
            applyModifiers(p);
            if (s == Stat.HEALTH) p.heal(2f * gain);
        }

        ServerLevel level = p.serverLevel();
        level.playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1f, 1f);
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + p.getBbHeight() * 0.5, p.getZ(),
                30, p.getBbWidth() * 0.5, p.getBbHeight() * 0.4, p.getBbWidth() * 0.5, 0.3);
        p.displayClientMessage(Component.literal("Stole " + s.label + "  +" + gain), true);
    }

    /** Re-applies all stolen bonuses. Safe to call repeatedly. */
    public static void applyModifiers(ServerPlayer p) {
        CompoundTag st = p.getPersistentData().getCompound(STEALS);
        for (Stat s : Stat.values()) {
            if (s.attribute == null) continue;
            AttributeInstance inst = p.getAttribute(s.attribute);
            if (inst == null) continue;
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(GiantessMod.MODID, "steal_" + s.key);
            double amount = st.getInt(s.key) * s.perSteal;
            AttributeModifier cur = inst.getModifier(id);
            if (amount == 0) {
                if (cur != null) inst.removeModifier(id);
            } else if (cur == null || cur.amount() != amount) {
                inst.addOrUpdateTransientModifier(new AttributeModifier(id, amount, s.operation));
            }
        }
    }
}
