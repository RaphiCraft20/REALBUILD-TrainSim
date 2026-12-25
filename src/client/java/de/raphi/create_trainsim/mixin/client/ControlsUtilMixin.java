package de.raphi.create_trainsim.mixin.client;

import com.simibubi.create.foundation.utility.ControlsUtil;
import de.raphi.create_trainsim.client.layers.KeybindingLayerManager;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ControlsUtil.class, remap = false)
public abstract class ControlsUtilMixin {
    @Inject(method = "isActuallyPressed", at = @At("HEAD"), cancellable = true)
    private static void createTrainsim$ignoreUnboundKey(KeyBinding binding, CallbackInfoReturnable<Boolean> callback) {
        if (KeybindingLayerManager.handlesTrainInput()) {
            callback.setReturnValue(KeybindingLayerManager.isTrainBindingPressed(binding));
            return;
        }
        if (binding.isUnbound()) {
            callback.setReturnValue(false);
        }
    }
}
