package de.raphi.create_trainsim.mixin.client;

import de.raphi.create_trainsim.client.layers.KeybindingLayerManager;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyBinding.class)
public abstract class KeyBindingMixin {
    @Inject(method = "setKeyPressed", at = @At("HEAD"), cancellable = true)
    private static void createTrainsim$trainLayerKeyEvent(InputUtil.Key key, boolean pressed, CallbackInfo callback) {
        if (KeybindingLayerManager.handleKeyEvent(key, pressed)) callback.cancel();
    }

    @Inject(method = "onKeyPressed", at = @At("HEAD"), cancellable = true)
    private static void createTrainsim$trainLayerKeyPress(InputUtil.Key key, CallbackInfo callback) {
        if (KeybindingLayerManager.handlesTrainInput()) callback.cancel();
    }

    @Inject(method = "unpressAll", at = @At("HEAD"))
    private static void createTrainsim$releaseTrainKeys(CallbackInfo callback) {
        KeybindingLayerManager.releaseTrainKeys();
    }

    @Inject(method = "setBoundKey", at = @At("HEAD"), cancellable = true)
    private void createTrainsim$normalAssignment(InputUtil.Key key, CallbackInfo callback) {
        if (KeybindingLayerManager.onSetBoundKey((KeyBinding) (Object) this, key)) {
            callback.cancel();
        }
    }
}
