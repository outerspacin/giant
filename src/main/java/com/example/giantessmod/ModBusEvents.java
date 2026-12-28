package com.example.giantessmod;

import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Mod-bus events shared by client and server. */
@EventBusSubscriber(modid = GiantessMod.MODID, bus = EventBusSubscriber.Bus.MOD)
public class ModBusEvents {

    @SubscribeEvent
    public static void attributes(EntityAttributeCreationEvent e) {
        for (MonsterGirl.Variant v : MonsterGirl.Variant.values()) {
            e.put(GiantessMod.GIRLS.get(v).get(), MonsterGirl.createAttributes(v).build());
        }
    }

    @SubscribeEvent
    public static void spawnPlacements(RegisterSpawnPlacementsEvent e) {
        for (MonsterGirl.Variant v : MonsterGirl.Variant.values()) {
            e.register(GiantessMod.GIRLS.get(v).get(), SpawnPlacementTypes.ON_GROUND,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Monster::checkMonsterSpawnRules,
                    RegisterSpawnPlacementsEvent.Operation.OR);
        }
    }

    @SubscribeEvent
    public static void payloads(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1");
        r.playToClient(OpenStealPayload.TYPE, OpenStealPayload.CODEC, ClientPayloads::onOpen);
        r.playToClient(ShakePayload.TYPE, ShakePayload.CODEC, ClientPayloads::onShake);
        r.playToServer(StealChoicePayload.TYPE, StealChoicePayload.CODEC, ServerPayloads::onChoice);
    }
}
