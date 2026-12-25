package de.raphi.create_trainsim.mixin.client;

import de.raphi.create_trainsim.client.spawning.TrainSpawnClient;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MinecraftClient.class, priority = 1100)
public abstract class TrainSpawnInputMixin {
    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void createTrainsim$placeTrain(CallbackInfo callback) {
        if (TrainSpawnClient.use()) callback.cancel();
    }

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void createTrainsim$cancelPlacement(CallbackInfoReturnable<Boolean> callback) {
        if (TrainSpawnClient.cancel()) callback.setReturnValue(false);
    }

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void createTrainsim$preventBreakingDuringPlacement(boolean breaking, CallbackInfo callback) {
        if (TrainSpawnClient.suppressBreaking()) callback.cancel();
    }

    @Inject(method = "openPauseMenu", at = @At("HEAD"), cancellable = true)
    private void createTrainsim$escapePlacement(boolean pause, CallbackInfo callback) {
        if (TrainSpawnClient.cancel()) callback.cancel();
    }
}
