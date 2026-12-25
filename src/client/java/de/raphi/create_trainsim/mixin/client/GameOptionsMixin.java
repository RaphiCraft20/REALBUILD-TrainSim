package de.raphi.create_trainsim.mixin.client;

import de.raphi.create_trainsim.client.layers.KeybindingLayerManager;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(GameOptions.class)
public abstract class GameOptionsMixin {
    @Redirect(method = "accept", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/option/KeyBinding;getBoundKeyTranslationKey()Ljava/lang/String;"))
    private String createTrainsim$normalAssignmentForOptions(KeyBinding binding) {
        String normal = KeybindingLayerManager.savedNormalKey(binding);
        return normal == null ? binding.getBoundKeyTranslationKey() : normal;
    }
}
