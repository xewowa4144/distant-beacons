package com.xewowa4144.distantbeacons.mixin;

import com.xewowa4144.distantbeacons.ClientBeaconStorage;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Multiplayer chunk load events can fire before the beacon's separate block-entity
 * update packet arrives. Observe the completed NBT application so the cache sees
 * the authoritative beam sections once vanilla has populated them.
 */
@Mixin(BeaconBlockEntity.class)
public abstract class BeaconBlockEntityDataMixin {
    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void distantbeacons$afterBeaconDataLoaded(ValueInput input, CallbackInfo ci) {
        ClientBeaconStorage.discoverBeaconData((BeaconBlockEntity) (Object) this);
    }
}
