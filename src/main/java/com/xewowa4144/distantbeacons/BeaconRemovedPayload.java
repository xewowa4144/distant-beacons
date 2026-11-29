/** Network payload telling clients that a real beacon was destroyed so they can forget it. */
package com.xewowa4144.distantbeacons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record BeaconRemovedPayload(String dimension, int x, int y, int z) implements CustomPacketPayload {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(
        DistantBeaconsMod.MOD_ID, "beacon_removed"
    );

    public static final Type<BeaconRemovedPayload> TYPE = new Type<>(ID);

    public static final StreamCodec<RegistryFriendlyByteBuf, BeaconRemovedPayload> CODEC =
        StreamCodec.of(BeaconRemovedPayload::write, BeaconRemovedPayload::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buf, BeaconRemovedPayload payload) {
        buf.writeUtf(payload.dimension());
        buf.writeInt(payload.x());
        buf.writeInt(payload.y());
        buf.writeInt(payload.z());
    }

    private static BeaconRemovedPayload read(RegistryFriendlyByteBuf buf) {
        return new BeaconRemovedPayload(buf.readUtf(), buf.readInt(), buf.readInt(), buf.readInt());
    }
}