package de.raphi.create_trainsim.mixin;

import com.simibubi.create.content.trains.entity.Navigation;
import com.simibubi.create.content.trains.entity.Train;
import de.raphi.create_trainsim.controller.TrainAccelerationCalculator;
import de.raphi.create_trainsim.mainswitch.TrainControlIntegration;
import de.raphi.create_trainsim.mainswitch.TrainStateManager;
import de.raphi.create_trainsim.physics.TrainVehiclePhysics;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Navigation.class, remap = false)
public abstract class NavigationMixin {
    @Shadow
    public Train train;

    @Redirect(method = "tick", at = @At(value = "FIELD",
            target = "Lcom/simibubi/create/content/trains/entity/Train;speed:D",
            opcode = Opcodes.PUTFIELD), require = 2)
    private void createTrainsim$limitDirectSpeedChanges(Train train, double speed) {
        double target = TrainControlIntegration.targetSpeed(
            TrainControlIntegration.permitsNavigationTraction(train), train.speed, speed);
        var physical = TrainVehiclePhysics.active(train);
        if (physical.isPresent() && !train.derailed && train.carriageWaitingForChunks == -1
                && train.speedBeforeStall == null && TrainAccelerationCalculator.isNavigationAccelerating(train.speed, target)
                && TrainVehiclePhysics.observeWheelSlip(train, 1, target - train.speed)) {
            TrainStateManager.get(train).recordWheelSlip();
        }
        train.speed = physical.isPresent()
            ? TrainAccelerationCalculator.limitNavigationSpeed(train.speed, target,
                TrainAccelerationCalculator.physicalTraction(train, physical.get(), 1),
                TrainAccelerationCalculator.physicalBraking(train, 1) / 400.0)
            : target;
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/entity/Train;leaveStation()V"))
    private void createTrainsim$preventUnpoweredDeparture(Train train) {
        if (TrainControlIntegration.permitsNavigationTraction(train) || train.speed != 0) {
            train.leaveStation();
        }
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/entity/Train;burnFuel()V"))
    private void createTrainsim$preventFuelUse(Train train) {
        if (TrainControlIntegration.permitsNavigationTraction(train)) {
            train.burnFuel();
        }
    }

    @Inject(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/entity/Train;approachTargetSpeed(F)V"))
    private void createTrainsim$interlockTraction(CallbackInfo callback) {
        train.targetSpeed = TrainControlIntegration.targetSpeed(
            TrainControlIntegration.permitsNavigationTraction(train), train.speed, train.targetSpeed);
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/entity/Train;acceleration()F"))
    private float createTrainsim$navigationBrakingDistance(Train train) {
        return TrainControlIntegration.isAutonomouslyScheduled(train) || TrainVehiclePhysics.active(train).isPresent()
            ? TrainAccelerationCalculator.scheduledBraking(train)
            : train.acceleration();
    }

    @Redirect(method = "findNearestApproachable", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/entity/Train;acceleration()F"))
    private float createTrainsim$nearestStationBrakingDistance(Train train) {
        return TrainVehiclePhysics.active(train).isPresent()
            ? TrainAccelerationCalculator.scheduledBraking(train) : train.acceleration();
    }
}
