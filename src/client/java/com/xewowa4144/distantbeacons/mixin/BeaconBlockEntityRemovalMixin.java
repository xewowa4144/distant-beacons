package com.xewowa4144.distantbeacons.mixin;

import com.xewowa4144.distantbeacons.ClientBeaconStorage;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Detects an actual beacon block replacement in the client world.
 *
 * BlockEntity#setRemoved is deliberately not used: Minecraft also calls it
 * while unloading chunks, which must not erase persistent beacon settings.
 */
@Mixin(Level.class)
public abstract class BeaconBlockEntityRemovalMixin {
    @Inject(method = "setBlock", at = @At("HEAD"))
    private void distantbeacons$beforeBlockReplacement(
        BlockPos pos,
        BlockState newState,
        int flags,
        int recursionLeft,
        CallbackInfoReturnable<Boolean> cir
    ) {
        Level level = (Level) (Object) this;
        if (level == Minecraft.getInstance().level
            && level.getBlockState(pos).is(Blocks.BEACON)
            && !newState.is(Blocks.BEACON)) {
            ClientBeaconStorage.removeBeacon(level, pos);
        }
    }
}
