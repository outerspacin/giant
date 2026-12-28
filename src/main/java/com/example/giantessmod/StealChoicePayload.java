package com.example.giantessmod;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client -> server: the attribute the player picked. The server validates everything. */
public record StealChoicePayload(String statKey) implements CustomPacketPayload {
    public static final Type<StealChoicePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(GiantessMod.MODID, "steal_choice"));

    public static final StreamCodec<ByteBuf, StealChoicePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, StealChoicePayload::statKey,
            StealChoicePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
