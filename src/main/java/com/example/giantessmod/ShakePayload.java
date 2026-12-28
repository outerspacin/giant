package com.example.giantessmod;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server -> client: shake the camera (stomps, collapses, growth spurts). */
public record ShakePayload(double x, double y, double z, float strength, int ticks) implements CustomPacketPayload {
    public static final Type<ShakePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(GiantessMod.MODID, "shake"));

    public static final StreamCodec<ByteBuf, ShakePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, ShakePayload::x,
            ByteBufCodecs.DOUBLE, ShakePayload::y,
            ByteBufCodecs.DOUBLE, ShakePayload::z,
            ByteBufCodecs.FLOAT, ShakePayload::strength,
            ByteBufCodecs.VAR_INT, ShakePayload::ticks,
            ShakePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
