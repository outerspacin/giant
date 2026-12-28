package com.example.giantessmod;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public class ServerPayloads {
    public static void onChoice(StealChoicePayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) {
                StealHandler.choose(p, payload.statKey());
            }
        });
    }
}
