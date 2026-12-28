package com.example.giantessmod;

import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Right-click: resize yourself. Right-click a mob: resize it. */
public class SizeItem extends Item {
    private final int dir;

    public SizeItem(int dir, Properties props) {
        super(props);
        this.dir = dir;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            SizeHandler.changeTarget(player, dir * 0.5);
            stack.consume(1, player);
            player.getCooldowns().addCooldown(this, 20);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player,
                                                  LivingEntity target, InteractionHand hand) {
        if (!player.level().isClientSide) {
            AttributeInstance a = target.getAttribute(Attributes.SCALE);
            if (a != null) {
                a.setBaseValue(Mth.clamp(a.getBaseValue() + dir * 0.5, 0.25, 16.0));
                stack.consume(1, player);
            }
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }
}
