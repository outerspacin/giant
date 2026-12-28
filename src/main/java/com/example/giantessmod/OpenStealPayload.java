package com.example.giantessmod;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server -> client: open the "steal an attribute" popup. */
public record OpenStealPayload(String girlName, String specialty, boolean giant) implements CustomPacketPayload {
    public static final Type<OpenStealPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(GiantessMod.MODID, "open_steal"));

    public static final StreamCodec<ByteBuf, OpenStealPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, OpenStealPayload::girlName,
            ByteBufCodecs.STRING_UTF8, OpenStealPayload::specialty,
            ByteBufCodecs.BOOL, OpenStealPayload::giant,
            OpenStealPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
