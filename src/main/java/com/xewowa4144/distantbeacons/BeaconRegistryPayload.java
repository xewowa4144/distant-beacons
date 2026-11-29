/** Network payload listing every beacon the server knows, so clients can drop cached beacons that no longer exist. */
package com.xewowa4144.distantbeacons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record BeaconRegistryPayload(List<Key> beacons) implements CustomPacketPayload {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(
        DistantBeaconsMod.MOD_ID, "beacon_registry"
    );

    public static final Type<BeaconRegistryPayload> TYPE = new Type<>(ID);

    public static final StreamCodec<RegistryFriendlyByteBuf, BeaconRegistryPayload> CODEC =
        StreamCodec.of(BeaconRegistryPayload::write, BeaconRegistryPayload::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    // Grouped by dimension so each dimension name is sent only once.
    private static void write(RegistryFriendlyByteBuf buf, BeaconRegistryPayload payload) {
        Map<String, List<Key>> byDimension = new LinkedHashMap<>();
        for (Key key : payload.beacons()) {
            byDimension.computeIfAbsent(key.dimension(), d -> new ArrayList<>()).add(key);
        }

        buf.writeVarInt(byDimension.size());
        for (Map.Entry<String, List<Key>> group : byDimension.entrySet()) {
            buf.writeUtf(group.getKey());
            buf.writeVarInt(group.getValue().size());
            for (Key key : group.getValue()) {
                buf.writeInt(key.x());
                buf.writeInt(key.y());
                buf.writeInt(key.z());
            }
        }
    }

    private static BeaconRegistryPayload read(RegistryFriendlyByteBuf buf) {
        List<Key> beacons = new ArrayList<>();
        int groups = buf.readVarInt();
        for (int g = 0; g < groups; g++) {
            String dimension = buf.readUtf();
            int count = buf.readVarInt();
            for (int i = 0; i < count; i++) {
                beacons.add(new Key(dimension, buf.readInt(), buf.readInt(), buf.readInt()));
            }
        }
        return new BeaconRegistryPayload(List.copyOf(beacons));
    }

    public record Key(String dimension, int x, int y, int z) {}
}