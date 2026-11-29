/** Registers the beacon payload and sends beacon updates to players in the matching dimension. */
package com.xewowa4144.distantbeacons;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;

public final class BeaconNetwork {
    private BeaconNetwork() {}

    // Register the custom payload codec on the common/server side.
    public static void initCommon() {
        PayloadTypeRegistry.clientboundPlay().register(
            BeaconBeamPayload.TYPE,
            BeaconBeamPayload.CODEC
        );
        PayloadTypeRegistry.clientboundPlay().register(
            BeaconRemovedPayload.TYPE,
            BeaconRemovedPayload.CODEC
        );
        PayloadTypeRegistry.clientboundPlay().register(
            BeaconRegistryPayload.TYPE,
            BeaconRegistryPayload.CODEC
        );
        PayloadTypeRegistry.serverboundPlay().register(
            BeaconCapabilityPayload.TYPE,
            BeaconCapabilityPayload.CODEC
        );
        ServerPlayNetworking.registerGlobalReceiver(
            BeaconCapabilityPayload.TYPE,
            (payload, context) -> { /* Registry advertisement is the capability signal. */ }
        );

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            // Registry first so the client can drop beacons that were destroyed while it was away.
            DistantBeaconsScanManager.sendRegistryTo(handler.getPlayer());
            DistantBeaconsScanManager.sendAllActiveBeaconsTo(handler.getPlayer());
        });
    }

    // Send the full list of known beacons to one player.
    public static void send(ServerPlayer player, BeaconRegistryPayload payload) {
        if (ServerPlayNetworking.canSend(player, BeaconRegistryPayload.TYPE)) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    // Tell one player that a beacon no longer exists.
    public static void send(ServerPlayer player, BeaconRemovedPayload payload) {
        if (ServerPlayNetworking.canSend(player, BeaconRemovedPayload.TYPE)) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    // Send one beacon update to a specific player.
    public static void send(ServerPlayer player, BeaconBeamPayload payload) {
        if (ServerPlayNetworking.canSend(player, BeaconBeamPayload.TYPE)) {
            // Fabric handles packet encoding through the payload codec registered above.
        ServerPlayNetworking.send(player, payload);
        }
    }
}