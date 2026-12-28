package com.example.giantessmod;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Vanilla humanoid model + a per-variant 64x64 skin. The entity's SCALE attribute resizes it automatically. */
public class MonsterGirlRenderer extends HumanoidMobRenderer<MonsterGirl, HumanoidModel<MonsterGirl>> {

    public MonsterGirlRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.ZOMBIE)), 0.5f);
    }

    @Override
    public ResourceLocation getTextureLocation(MonsterGirl entity) {
        return entity.getVariant().texture;
    }
}
