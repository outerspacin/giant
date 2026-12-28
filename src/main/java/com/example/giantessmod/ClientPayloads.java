package com.example.giantessmod;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client-side packet handlers. Only ever invoked on the client. */
public class ClientPayloads {
    public static void onOpen(OpenStealPayload p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> Minecraft.getInstance()
                .setScreen(new StealScreen(p.girlName(), p.specialty(), p.giant())));
    }

    public static void onShake(ShakePayload p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientFx.shake(p.x(), p.y(), p.z(), p.strength(), p.ticks()));
    }
}
