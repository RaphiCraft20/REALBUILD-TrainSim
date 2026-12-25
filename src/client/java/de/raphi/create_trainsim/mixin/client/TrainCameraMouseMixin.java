package de.raphi.create_trainsim.mixin.client;

import de.raphi.create_trainsim.client.TrainCamera;
import net.minecraft.client.Mouse;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Mouse.class, priority = 1100)
public abstract class TrainCameraMouseMixin {
    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void createTrainsim$zoomOrbit(long window, double horizontal, double vertical, CallbackInfo callback) {
        if (window == MinecraftClient.getInstance().getWindow().getHandle() && TrainCamera.scroll(vertical)) {
            callback.cancel();
        }
    }

    @Redirect(method = "updateMouse", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/network/ClientPlayerEntity;changeLookDirection(DD)V"))
    private void createTrainsim$turnCamera(ClientPlayerEntity player, double x, double y) {
        if (!TrainCamera.turn(x, y)) player.changeLookDirection(x, y);
    }
}
