package de.raphi.create_trainsim.mixin;

import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.DimensionPalette;
import com.simibubi.create.content.trains.graph.TrackGraph;
import de.raphi.create_trainsim.controller.TrainAccelerationCalculator;
import de.raphi.create_trainsim.controller.TrainCoastingPhysics;
import de.raphi.create_trainsim.controller.TrainControlNetworking;
import de.raphi.create_trainsim.controller.TrainControllerState;
import de.raphi.create_trainsim.controller.TrainPhysicsConfig;
import de.raphi.create_trainsim.mainswitch.TrainControlIntegration;
import de.raphi.create_trainsim.mainswitch.TrainState;
import de.raphi.create_trainsim.mainswitch.TrainStateHolder;
import de.raphi.create_trainsim.mainswitch.TrainStateManager;
import de.raphi.create_trainsim.physics.TrainVehiclePhysics;
import de.raphi.create_trainsim.physics.TrainWeather;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.NbtCompound;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Train.class, remap = false, priority = 900)
public abstract class TrainMixin implements TrainStateHolder {
    @Unique
    private static final Logger CREATE_TRAINSIM_LOGGER = LoggerFactory.getLogger("create_trainsim");
    @Unique
    private final TrainState createTrainsim$state = new TrainState();

    @Override
    public TrainState createTrainsim$getTrainState() {
        return createTrainsim$state;
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void createTrainsim$writeState(DimensionPalette dimensions, CallbackInfoReturnable<NbtCompound> callback) {
        callback.getReturnValue().put("create_trainsim:train_state", createTrainsim$state.writeNbt());
        callback.getReturnValue().putBoolean("create_trainsim:throttle_reset", true);
    }

    @Inject(method = "read", at = @At("RETURN"))
    private static void createTrainsim$readState(NbtCompound nbt, Map<UUID, TrackGraph> graphs,
            DimensionPalette dimensions, CallbackInfoReturnable<Train> callback) {
        ((TrainStateHolder) callback.getReturnValue()).createTrainsim$getTrainState()
            .readNbt(nbt.getCompound("create_trainsim:train_state"));
        Train train = callback.getReturnValue();
        if (TrainStateManager.get(train).controller().realbuildPhysics() && TrainVehiclePhysics.consist(train).isEmpty()) {
            TrainStateManager.get(train).controller().configureRealbuildPhysics(false);
            CREATE_TRAINSIM_LOGGER.warn("Disabled REALBUILD physics for train {} with incomplete vehicle data", train.id);
        }
        if (!nbt.getBoolean("create_trainsim:throttle_reset")) callback.getReturnValue().throttle = 1;
    }

    @Inject(method = "maxSpeed", at = @At("HEAD"), cancellable = true)
    private void createTrainsim$configuredMaxSpeed(CallbackInfoReturnable<Float> callback) {
        int kmh = createTrainsim$state.controller().maxSpeed();
        if (kmh > 0) callback.setReturnValue(kmh / 72.0f);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void createTrainsim$updateWeather(net.minecraft.world.World world, CallbackInfo callback) {
        Train train = (Train) (Object) this;
        if (!world.isClient && world.getServer() != null && TrainVehiclePhysics.active(train).isPresent()) {
            TrainWeather.update(train, world.getServer());
            if (!TrainControlIntegration.isAutonomouslyScheduled(train)) {
                createTrainsim$state.controller().tickBrakePressure(train.speed);
            }
        }
    }

    @Inject(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/entity/Train;tickPassiveSlowdown()V", shift = At.Shift.AFTER))
    private void createTrainsim$capSpeed(net.minecraft.world.World world, CallbackInfo callback) {
        Train train = (Train) (Object) this;
        train.speed = createTrainsim$state.controller().limitSpeed(train.speed);
        if (!world.isClient && world.getServer() != null) {
            boolean physicsActive = TrainVehiclePhysics.active(train).isPresent();
            TrainVehiclePhysics.updateWheelSlipAnimations(train, physicsActive);
            if (createTrainsim$state.finishWheelSlipTick(physicsActive)) {
                TrainControlNetworking.broadcastState(world.getServer(), train);
            }
        }
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void createTrainsim$clearSlipWithoutGraph(net.minecraft.world.World world, CallbackInfo callback) {
        Train train = (Train) (Object) this;
        if (world.isClient || world.getServer() == null || train.graph != null) return;
        TrainVehiclePhysics.updateWheelSlipAnimations(train, false);
        if (createTrainsim$state.finishWheelSlipTick(false)) {
            TrainControlNetworking.broadcastState(world.getServer(), train);
        }
    }

    @Inject(method = "approachTargetSpeed", at = @At("HEAD"))
    private void createTrainsim$detectWheelSlip(float modifier, CallbackInfo callback) {
        Train train = (Train) (Object) this;
        if (train.derailed || train.carriageWaitingForChunks != -1 || train.speedBeforeStall != null) return;
        var physical = TrainVehiclePhysics.active(train);
        if (physical.isEmpty()) return;
        double throttle = TrainAccelerationCalculator.approachTractionRequest(train);
        if (TrainVehiclePhysics.observeWheelSlip(train, throttle, train.targetSpeed - train.speed)) {
            createTrainsim$state.recordWheelSlip();
        }
    }

    @ModifyVariable(method = "approachTargetSpeed", at = @At("HEAD"), argsOnly = true)
    private float createTrainsim$limitPhysicalAccelerationModifier(float modifier) {
        Train train = (Train) (Object) this;
        if (train.manualTick && (createTrainsim$state.controller().effectiveBrake() > 0
                || (TrainVehiclePhysics.active(train).isPresent()
                    && createTrainsim$state.controller().brakePressure() > 0))) {
            return 1;
        }
        return TrainVehiclePhysics.active(train).isPresent()
            ? Math.min(modifier, 1) : modifier;
    }

    @Inject(method = "acceleration", at = @At("HEAD"), cancellable = true)
    private void createTrainsim$useTrainControllerAcceleration(CallbackInfoReturnable<Float> callback) {
        callback.setReturnValue(TrainAccelerationCalculator.createAcceleration((Train) (Object) this));
    }

    @Redirect(method = "approachTargetSpeed", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/entity/Train;acceleration()F"))
    private float createTrainsim$scheduledAcceleration(Train train) {
        return TrainControlIntegration.isAutonomouslyScheduled(train)
            ? TrainAccelerationCalculator.scheduledAcceleration(train)
            : train.acceleration();
    }

    @Inject(method = "tickPassiveSlowdown", at = @At("HEAD"), cancellable = true)
    private void createTrainsim$applyGradientForces(CallbackInfo callback) {
        Train train = (Train) (Object) this;
        TrainState state = TrainStateManager.get(train);
        boolean physical = TrainVehiclePhysics.active(train).isPresent();
        state.setManuallyControlled(train.manualTick);
        boolean scheduled = TrainControlIntegration.isAutonomouslyScheduled(train);
        if (scheduled || (physical && !train.manualTick && train.navigation.destination != null)) {
            if (physical && !train.derailed && train.carriageWaitingForChunks == -1 && train.speedBeforeStall == null) {
                var gradient = TrainCoastingPhysics.gradient(train);
                boolean braking = train.navigation.destination == null
                    || TrainAccelerationCalculator.afbBraking(train.speed, train.targetSpeed);
                double brakeLimit = TrainAccelerationCalculator.physicalBraking(train, 1);
                if (train.navigation.destination == null && train.speed != 0) {
                    train.speed = TrainCoastingPhysics.brake(train.speed, brakeLimit);
                }
                if (gradient.isPresent()) {
                    train.speed = braking
                        ? TrainCoastingPhysics.applyBrakedGradient(train.speed, gradient.getAsDouble(),
                            9.80665, 9.80665, brakeLimit)
                        : TrainCoastingPhysics.applyPoweredGradient(train.speed, gradient.getAsDouble(),
                            9.80665, 9.80665, train.targetSpeed);
                }
                if (!train.manualTick && train.navigation.destination == null) callback.cancel();
                return;
            }
            if (scheduled && !train.manualTick && train.navigation.destination == null && train.speed != 0) {
                train.speed = TrainCoastingPhysics.brake(train.speed, state.controller().maxBrakeDeceleration());
                callback.cancel();
            }
            return;
        }
        boolean parkingBrake = state.controller().parkingBrake();
        if (train.derailed || train.carriageWaitingForChunks != -1 || train.speedBeforeStall != null
                || (!physical && !parkingBrake && state.controller().effectiveBrake() == 0
                    && train.navigation.destination != null)) {
            return;
        }
        var gradient = TrainCoastingPhysics.gradient(train);
        double brakeLimit = physical ? TrainAccelerationCalculator.physicalBraking(train, 1)
            : state.controller().maxBrakeDeceleration();
        double brake = state.controller().effectiveBrake() > 0 || (physical && state.controller().brakePressure() > 0)
            ? TrainAccelerationCalculator.manualBraking(train, state.controller(), physical) : 0;
        if (gradient.isEmpty() && brake == 0) return;
        double previousSpeed = train.speed;
        if (parkingBrake && state.controller().effectiveBrake() < TrainControllerState.MAGNETIC_BRAKE) {
            if (!train.manualTick || !TrainControlIntegration.isMoving(train.speed)) {
                train.speed = TrainCoastingPhysics.brake(train.speed, brake);
            }
            if (!train.manualTick) callback.cancel();
            return;
        }
        double uphill = physical ? 9.80665 : TrainPhysicsConfig.UPHILL_EFFECT.get();
        double downhill = physical ? 9.80665 : TrainPhysicsConfig.DOWNHILL_EFFECT.get();
        boolean afb = train.manualTick
            && TrainAccelerationCalculator.afbControlling(state.controller(), state.isMainSwitchOn());
        if (afb && TrainAccelerationCalculator.afbBraking(train.speed, train.targetSpeed)) {
            brake = brakeLimit;
        }
        boolean powered = train.manualTick && (afb
            || TrainAccelerationCalculator.requested(state.controller(), state.isMainSwitchOn()) != 0);
        if (brake > 0) {
            if (!train.manualTick || !TrainControlIntegration.isMoving(train.speed)) {
                train.speed = TrainCoastingPhysics.brake(train.speed, brake);
            }
            train.speed = state.controller().effectiveBrake() >= TrainControllerState.MAGNETIC_BRAKE
                ? TrainAccelerationCalculator.emergencyGradient(train.speed, gradient.orElse(0), uphill, downhill, brake)
                : TrainCoastingPhysics.applyBrakedGradient(train.speed, gradient.orElse(0), uphill, downhill, brake);
        } else {
            train.speed = powered
                ? TrainCoastingPhysics.applyPoweredGradient(train.speed, gradient.getAsDouble(), uphill, downhill,
                    train.targetSpeed)
                : TrainCoastingPhysics.coast(train.speed, gradient.getAsDouble(), uphill, downhill);
        }
        if (previousSpeed == 0 && train.speed != 0 && train.getCurrentStation() != null) train.leaveStation();
        if (!train.manualTick) callback.cancel();
    }
}
