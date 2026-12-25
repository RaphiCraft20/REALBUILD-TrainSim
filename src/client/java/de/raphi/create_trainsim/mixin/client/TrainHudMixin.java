package de.raphi.create_trainsim.mixin.client;

import com.simibubi.create.content.trains.TrainHUD;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import de.raphi.create_trainsim.client.TrainCamera;
import de.raphi.create_trainsim.client.notification.TrainNotificationConfig;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TrainHUD.class, remap = false)
public abstract class TrainHudMixin {
    @Shadow
    static Double editedThrottle;

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private static void createTrainsim$disableSpeedBarInput(double delta, CallbackInfoReturnable<Boolean> callback) {
        if (TrainCamera.scroll(delta)) callback.setReturnValue(true);
        else if (!TrainNotificationConfig.SHOW_CREATE_SPEED_BAR.get()) callback.setReturnValue(false);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private static void createTrainsim$cancelPendingSpeedBarInput(CallbackInfo callback) {
        if (!TrainNotificationConfig.SHOW_CREATE_SPEED_BAR.get()) editedThrottle = null;
    }

    @Redirect(method = "renderOverlay", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/DrawContext;drawTexture(Lnet/minecraft/util/Identifier;IIIFFIIII)V",
            ordinal = 2, remap = true))
    private static void createTrainsim$hideThrottleBar(DrawContext context, Identifier texture,
            int x, int y, int z, float u, float v, int width, int height, int textureWidth, int textureHeight) {
        if (TrainNotificationConfig.SHOW_CREATE_SPEED_BAR.get()) {
            context.drawTexture(texture, x, y, z, u, v, width, height, textureWidth, textureHeight);
        }
    }

    @Redirect(method = "renderOverlay", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/foundation/gui/AllGuiTextures;render(Lnet/minecraft/client/gui/DrawContext;II)V",
            ordinal = 5, remap = true))
    private static void createTrainsim$hideThrottlePointer(AllGuiTextures texture, DrawContext context, int x, int y) {
        if (TrainNotificationConfig.SHOW_CREATE_SPEED_BAR.get()) {
            context.drawTexture(texture.location, x, y, texture.getStartX(), texture.getStartY(),
                texture.getWidth(), texture.getHeight());
        }
    }
}
