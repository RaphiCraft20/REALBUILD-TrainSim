package de.raphi.create_trainsim.mixin;

import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import de.raphi.create_trainsim.physics.WheelSlipAnimation;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CarriageContraptionEntity.class)
public abstract class WheelSlipEntityMixin implements WheelSlipAnimation {
    @Unique
    private static final TrackedData<Integer> CREATE_TRAINSIM_SLIP =
        DataTracker.registerData(CarriageContraptionEntity.class, TrackedDataHandlerRegistry.INTEGER);

    @Inject(method = "initDataTracker", at = @At("TAIL"))
    private void createTrainsim$trackSlipAnimation(CallbackInfo callback) {
        ((CarriageContraptionEntity) (Object) this).getDataTracker().startTracking(CREATE_TRAINSIM_SLIP, 0);
    }

    @Override
    public int createTrainsim$getSlipAnimation() {
        return ((CarriageContraptionEntity) (Object) this).getDataTracker().get(CREATE_TRAINSIM_SLIP);
    }

    @Override
    public void createTrainsim$setSlipAnimation(int animation) {
        ((CarriageContraptionEntity) (Object) this).getDataTracker().set(CREATE_TRAINSIM_SLIP, animation);
    }
}
