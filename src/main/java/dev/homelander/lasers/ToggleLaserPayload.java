package dev.homelander.lasers;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ToggleLaserPayload() implements CustomPacketPayload {
    public static final Type<ToggleLaserPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("homelander_lasers", "toggle"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ToggleLaserPayload> CODEC =
            StreamCodec.unit(new ToggleLaserPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
