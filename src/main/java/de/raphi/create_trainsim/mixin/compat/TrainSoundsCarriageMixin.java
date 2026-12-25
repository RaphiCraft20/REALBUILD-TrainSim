package de.raphi.create_trainsim.mixin.compat;

import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import de.raphi.create_trainsim.compat.TrainSoundsModeCarrier;
import de.raphi.create_trainsim.compat.TrainSoundsMotion;
import de.raphi.create_trainsim.mainswitch.TrainStateManager;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CarriageContraptionEntity.class, priority = 900)
public abstract class TrainSoundsCarriageMixin implements TrainSoundsModeCarrier {
    @Unique
    private static final TrackedData<Integer> CREATE_TRAINSIM_SOUND_MODE =
        DataTracker.registerData(CarriageContraptionEntity.class, TrackedDataHandlerRegistry.INTEGER);

    @Inject(method = "initDataTracker", at = @At("TAIL"))
    private void createTrainsim$initSoundMode(CallbackInfo callback) {
        ((CarriageContraptionEntity) (Object) this).getDataTracker()
            .startTracking(CREATE_TRAINSIM_SOUND_MODE, TrainSoundsMotion.Mode.MUTED.ordinal());
    }

    @Override
    public TrainSoundsMotion.Mode createTrainsim$getSoundMode() {
        int mode = ((CarriageContraptionEntity) (Object) this).getDataTracker().get(CREATE_TRAINSIM_SOUND_MODE);
        return TrainSoundsMotion.Mode.values()[mode];
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void createTrainsim$adjustTrainSounds(CallbackInfo callback) {
        CarriageContraptionEntity entity = (CarriageContraptionEntity) (Object) this;
        if (entity.getWorld().isClient || entity.getCarriage() == null || entity.getCarriage().train == null) return;
        var train = entity.getCarriage().train;
        entity.getDataTracker().set(CREATE_TRAINSIM_SOUND_MODE,
            TrainSoundsMotion.mode(train, TrainStateManager.get(train)).ordinal());
    }
}
