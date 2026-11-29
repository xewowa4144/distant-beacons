package com.xewowa4144.distantbeacons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Marker payload used to advertise Distant Beacons server support. */
public record BeaconCapabilityPayload() implements CustomPacketPayload {
    public static final Type<BeaconCapabilityPayload> TYPE = new Type<>(
        Identifier.fromNamespaceAndPath(DistantBeaconsMod.MOD_ID, "capability")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, BeaconCapabilityPayload> CODEC =
        StreamCodec.unit(new BeaconCapabilityPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
