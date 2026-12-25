package de.raphi.create_trainsim.mixin;

import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import de.raphi.create_trainsim.controller.TrainAccelerationCalculator;
import de.raphi.create_trainsim.mainswitch.TrainControlIntegration;
import de.raphi.create_trainsim.mainswitch.TrainStateManager;
import java.util.ArrayList;
import java.util.Collection;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.createmod.catnip.config.ConfigBase.ConfigFloat;
import org.spongepowered.asm.mixin.Mixin;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = CarriageContraptionEntity.class, remap = false)
public abstract class CarriageContraptionEntityMixin {
    private Train createTrainsim$getTrain() {
        CarriageContraptionEntity entity = (CarriageContraptionEntity) (Object) this;
        return entity.getCarriage() == null ? null : entity.getCarriage().train;
    }

    @ModifyVariable(method = "control", at = @At("HEAD"), argsOnly = true)
    private Collection<Integer> createTrainsim$disableStationAutopilot(Collection<Integer> controls,
            BlockPos controlsPos, Collection<Integer> originalControls, PlayerEntity player) {
        Train train = createTrainsim$getTrain();
        if (player.getWorld().isClient || train == null) {
            return controls;
        }
        Collection<Integer> filtered = new ArrayList<>(controls);
        filtered.remove(Integer.valueOf(0));
        filtered.remove(Integer.valueOf(1));
        int controllerInput = TrainControlIntegration.controllerSpeedInput(TrainStateManager.get(train));
        if (controllerInput >= 0) {
            filtered.add(controllerInput);
        }
        if (!TrainControlIntegration.permitsTraction(train)) {
            filtered.remove(Integer.valueOf(4));
        }
        return filtered;
    }

    @Redirect(method = "control", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/entity/Train;burnFuel()V"))
    private void createTrainsim$preventFuelUse(Train train, BlockPos controlsPos,
            Collection<Integer> controls, PlayerEntity player) {
        if (TrainControlIntegration.permitsTraction(train)) {
            train.burnFuel();
        }
    }

    @Redirect(method = "control", at = @At(value = "INVOKE",
            target = "Lnet/createmod/catnip/config/ConfigBase$ConfigFloat;getF()F"))
    private float createTrainsim$manualSpeedModifier(ConfigFloat modifier) {
        Train train = createTrainsim$getTrain();
        return train == null ? modifier.getF()
            : TrainAccelerationCalculator.manualSpeedModifier(TrainStateManager.get(train).controller(), modifier.getF());
    }

    @Redirect(method = "control", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/entity/Train;approachTargetSpeed(F)V"))
    private void createTrainsim$interlockTraction(Train train, float acceleration,
            BlockPos controlsPos, Collection<Integer> controls, PlayerEntity player) {
        train.targetSpeed = TrainControlIntegration.targetSpeed(
            TrainControlIntegration.permitsTraction(train), train.speed, train.targetSpeed);
        var state = TrainStateManager.get(train);
        if (TrainAccelerationCalculator.afbControlling(state.controller(), state.isMainSwitchOn())) {
            train.targetSpeed = TrainAccelerationCalculator.afbTarget(train.targetSpeed, state.controller().afbTargetSpeed());
        }
        train.targetSpeed = state.controller().limitSpeed(train.targetSpeed);
        train.approachTargetSpeed(acceleration);
    }

    @Redirect(method = "control", at = @At(value = "FIELD",
            target = "Lcom/simibubi/create/content/trains/entity/Train;throttle:D", opcode = Opcodes.GETFIELD))
    private double createTrainsim$afbSpeedLimit(Train train) {
        var state = TrainStateManager.get(train);
        return TrainAccelerationCalculator.afbControlling(state.controller(), state.isMainSwitchOn())
            ? 1 : train.throttle;
    }
}
