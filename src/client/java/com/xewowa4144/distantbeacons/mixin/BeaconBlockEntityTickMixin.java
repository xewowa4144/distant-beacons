package com.xewowa4144.distantbeacons.mixin;

import com.xewowa4144.distantbeacons.ClientBeaconStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The vanilla server does not send Distant Beacons' custom payload. On a remote
 * client, the beacon's beam sections become available as the client-side beacon
 * ticker processes the loaded world. A chunk-load or NBT-load callback is too
 * early, so observe the beacon after each vanilla tick instead.
 */
@Mixin(BeaconBlockEntity.class)
public abstract class BeaconBlockEntityTickMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private static void distantbeacons$afterClientTick(
        Level level,
        BlockPos pos,
        BlockState state,
        BeaconBlockEntity beacon,
        CallbackInfo ci
    ) {
        if (level == net.minecraft.client.Minecraft.getInstance().level) {
            ClientBeaconStorage.discoverBeaconData(beacon);
        }
    }
}
