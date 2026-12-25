package de.raphi.create_trainsim.mixin.client;

import de.raphi.create_trainsim.client.StationSettingsContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class StationScreenCloseMixin {
    @Inject(method = "removed", at = @At("HEAD"))
    private void createTrainsim$captureStation(CallbackInfo ci) {
        if ((Object) this instanceof StationScreenContextAccessor station) {
            StationSettingsContext.capture(station.createTrainsim$getStationBlockEntity().getPos(),
                station.createTrainsim$getDisplayedTrain().get());
        }
    }
}
