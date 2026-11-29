/** Client entry point: discovers local beacons, restores per-server data, and renders remote beams. */
package com.xewowa4144.distantbeacons;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

public final class DistantBeaconsClient implements ClientModInitializer {
    private int verifyTicks;

    @Override
    public void onInitializeClient() {
        DistantBeaconsConfig.load();
        ClientPlayNetworking.registerGlobalReceiver(
            BeaconBeamPayload.TYPE,
            (payload, context) -> ClientBeaconStorage.acceptServerPayload(payload)
        );

        ClientPlayNetworking.registerGlobalReceiver(
            BeaconRemovedPayload.TYPE,
            (payload, context) -> ClientBeaconStorage.removeServerBeacon(payload)
        );

        ClientPlayNetworking.registerGlobalReceiver(
            BeaconRegistryPayload.TYPE,
            (payload, context) -> ClientBeaconStorage.syncRegistry(payload)
        );

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
            ClientBeaconStorage.connect(client)
        );
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
            ClientBeaconStorage.disconnect()
        );

        // Only inspect chunks the server has already sent to the client. No chunk requests,
        // force-loading, or world scanning are performed.
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) ->
            ClientBeaconStorage.discoverChunk(chunk)
        );

        // Once a second, check only the chunks that hold a cached beacon; see verifyStoredChunks.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != null && ++verifyTicks % 20 == 0) {
                ClientBeaconStorage.verifyStoredChunks();
            }
        });

        LevelRenderEvents.COLLECT_SUBMITS.register(BeaconBeamRenderer::render);
    }
}