package de.raphi.create_trainsim.mixin;

import com.simibubi.create.content.trains.entity.CarriageBogey;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import de.raphi.create_trainsim.physics.BogeyAxleLayout;
import de.raphi.create_trainsim.physics.WheelSlipAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = CarriageBogey.class, remap = false)
public abstract class CarriageBogeyMixin {
    @ModifyVariable(method = "updateAngles", at = @At("HEAD"), argsOnly = true)
    private double createTrainsim$animateSlip(double distance, CarriageContraptionEntity entity, double originalDistance) {
        if (!entity.getWorld().isClient || entity.getCarriage() == null) return distance;
        int animation = ((WheelSlipAnimation) entity).createTrainsim$getSlipAnimation();
        return BogeyAxleLayout.animationDistance(distance, animation,
            entity.getCarriage().leadingBogey() == (Object) this);
    }
}
