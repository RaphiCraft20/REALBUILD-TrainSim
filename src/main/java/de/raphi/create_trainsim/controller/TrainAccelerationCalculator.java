package de.raphi.create_trainsim.controller;

import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.infrastructure.config.AllConfigs;
import de.raphi.create_trainsim.mainswitch.TrainStateManager;
import de.raphi.create_trainsim.physics.ConsistPhysics;
import de.raphi.create_trainsim.physics.TrainVehiclePhysics;
import net.minecraft.util.math.MathHelper;

public final class TrainAccelerationCalculator {
    public static final double UNMODELLED_BRAKING = 1.0;
    public static final double EMERGENCY_DECELERATION = 2.73;
    private TrainAccelerationCalculator() {
    }

    public static double requested(TrainControllerState state, boolean mainSwitchOn) {
        if (!mainSwitchOn || state.tractionLocked() || state.effectiveBrake() > 0
                || (state.realbuildPhysics() && state.brakePressure() > 0)
                || state.direction() == TrainControllerState.Direction.NEUTRAL) {
            return 0;
        }
        double direction = state.direction() == TrainControllerState.Direction.FORWARD ? 1 : -1;
        return state.maxAcceleration() * state.throttle() * direction;
    }

    public static boolean afbControlling(TrainControllerState state, boolean mainSwitchOn) {
        return state.afbEnabled() && mainSwitchOn && !state.tractionLocked() && state.effectiveBrake() == 0
            && (!state.realbuildPhysics() || state.brakePressure() == 0)
            && state.direction() != TrainControllerState.Direction.NEUTRAL;
    }

    public static boolean afbBraking(double speed, double targetSpeed) {
        return targetSpeed == 0 || (speed != 0
            && (Math.signum(speed) != Math.signum(targetSpeed) || Math.abs(speed) > Math.abs(targetSpeed)));
    }

    public static double afbTarget(double createTarget, int kmh) {
        return Math.copySign(Math.min(Math.abs(createTarget), kmh / 72.0), createTarget);
    }

    public static float manualSpeedModifier(TrainControllerState state, float createModifier) {
        return state.maxSpeed() > 0 ? 1 : createModifier;
    }

    public static double appliedMagnitude(TrainControllerState state, boolean mainSwitchOn) {
        if (state.effectiveBrake() > 0) {
            return brakeDeceleration(state.effectiveBrake(),
                state.maxBrakeDeceleration() * Math.min(1, state.effectiveBrake()),
                state.maxBrakeDeceleration(), 0, 0, 0);
        }
        return Math.abs(requested(state, mainSwitchOn));
    }

    public static float scheduledBraking(TrainControllerState state) {
        return (float) (state.maxBrakeDeceleration() / 400.0);
    }

    public static float scheduledAcceleration(TrainControllerState state, double speed, double targetSpeed) {
        boolean braking = speed != 0
            && (Math.signum(speed) != Math.signum(targetSpeed) || Math.abs(targetSpeed) < Math.abs(speed));
        return braking ? scheduledBraking(state) : (float) (state.maxAcceleration() / 400.0);
    }

    public static float createAcceleration(Train train) {
        var consist = TrainVehiclePhysics.active(train);
        if (consist.isPresent()) {
            if (!train.manualTick) return scheduledAcceleration(train);
            TrainControllerState state = TrainStateManager.get(train).controller();
            boolean switchOn = TrainStateManager.isMainSwitchOn(train);
            if (state.effectiveBrake() > 0 || state.brakePressure() > 0) {
                return brakingAcceleration(manualBraking(train, state, true), state.brakeMode());
            }
            if (afbControlling(state, switchOn)) {
                return afbBraking(train.speed, train.targetSpeed)
                    ? (float) (physicalBraking(train, 1) / 400.0)
                    : physicalTraction(train, consist.get(), 1);
            }
            return physicalTraction(train, consist.get(),
                requested(state, switchOn) == 0 ? 0 : state.throttle());
        }
        if (!train.manualTick) {
            return createDefaultAcceleration(train);
        }

        TrainControllerState state = TrainStateManager.get(train).controller();
        boolean switchOn = TrainStateManager.isMainSwitchOn(train);
        if (state.effectiveBrake() > 0) {
            return brakingAcceleration(manualBraking(train, state, false), state.brakeMode());
        }
        if (afbControlling(state, switchOn)) {
            return (float) ((afbBraking(train.speed, train.targetSpeed)
                ? state.maxBrakeDeceleration() : state.maxAcceleration()) / 400.0);
        }
        return (float) (appliedMagnitude(state, switchOn) / 400.0);
    }

    public static float physicalTraction(Train train, ConsistPhysics consist, double throttle) {
        return (float) (TrainVehiclePhysics.tractionWithSlip(train, throttle).forceKn()
            / consist.massTonnes() / 400.0);
    }

    public static double physicalBraking(Train train, double application) {
        return TrainVehiclePhysics.braking(train, UNMODELLED_BRAKING * application);
    }

    public static double brakeDeceleration(double level, double service, double fullService,
            double gradient, double uphillEffect, double downhillEffect) {
        if (level < TrainControllerState.FAST_BRAKE) return service;
        double fast = fullService * TrainControllerState.FAST_BRAKE;
        if (level < TrainControllerState.MAGNETIC_BRAKE) return fast;
        return Math.max(fast, EMERGENCY_DECELERATION)
            + Math.abs(gradient) * Math.max(uphillEffect, downhillEffect);
    }

    static float brakingAcceleration(double deceleration, TrainControllerState.BrakeMode mode) {
        double perTick = deceleration / 400.0;
        float result = (float) perTick;
        return mode == TrainControllerState.BrakeMode.MAGNETIC && result < perTick
            ? Math.nextUp(result) : result;
    }

    public static double manualBraking(Train train, TrainControllerState state, boolean physical) {
        double level = state.effectiveBrake();
        double full;
        double service;
        if (physical && !state.parkingBrake()) {
            ConsistPhysics consist = TrainVehiclePhysics.active(train).orElseThrow();
            full = TrainVehiclePhysics.braking(train, TrainVehiclePhysics.modeledFullBraking(train, consist,
                state.brakeStartSpeed(), state.brakePosition()));
            full *= state.brakePressure();
            service = full;
        } else {
            full = physical ? physicalBraking(train, 1) : state.maxBrakeDeceleration();
            service = physical ? physicalBraking(train, Math.min(1, level)) : full * Math.min(1, level);
        }
        double gradient = level >= TrainControllerState.MAGNETIC_BRAKE
            ? TrainCoastingPhysics.gradient(train).orElse(0) : 0;
        double uphill = physical ? 9.80665 : TrainPhysicsConfig.UPHILL_EFFECT.get();
        double downhill = physical ? 9.80665 : TrainPhysicsConfig.DOWNHILL_EFFECT.get();
        return brakeDeceleration(level, service, full, gradient, uphill, downhill);
    }

    public static double emergencyGradient(double speed, double gradient, double uphill, double downhill,
            double brake) {
        double result = TrainCoastingPhysics.applyBrakedGradient(speed, gradient, uphill, downhill, brake);
        return speed != 0 && result * speed < 0 ? 0 : result;
    }

    public static double approachTractionRequest(Train train) {
        if (MathHelper.approximatelyEquals(train.speed, train.targetSpeed)) return 0;
        if (!train.manualTick) {
            return train.speed != 0 && afbBraking(train.speed, train.targetSpeed) ? 0 : 1;
        }
        if (train.speed != 0 && train.targetSpeed != 0
                && Math.signum(train.speed) == Math.signum(train.targetSpeed)
                && Math.abs(train.targetSpeed) < Math.abs(train.speed)) return 0;
        var state = TrainStateManager.get(train);
        var controller = state.controller();
        if (controller.effectiveBrake() > 0 || controller.brakePressure() > 0) return 0;
        if (afbControlling(controller, state.isMainSwitchOn())) {
            return afbBraking(train.speed, train.targetSpeed) ? 0 : 1;
        }
        return requested(controller, state.isMainSwitchOn()) == 0 ? 0 : controller.throttle();
    }

    public static float scheduledAcceleration(Train train) {
        var consist = TrainVehiclePhysics.active(train);
        if (consist.isEmpty()) {
            return scheduledAcceleration(TrainStateManager.get(train).controller(), train.speed, train.targetSpeed);
        }
        return afbBraking(train.speed, train.targetSpeed) && train.speed != 0
            ? (float) (physicalBraking(train, 1) / 400.0) : physicalTraction(train, consist.get(), 1);
    }

    public static float scheduledBraking(Train train) {
        return TrainVehiclePhysics.active(train).isPresent()
            ? (float) (physicalBraking(train, 1) / 400.0)
            : scheduledBraking(TrainStateManager.get(train).controller());
    }

    public static double limitNavigationSpeed(double speed, double target, double traction, double brake) {
        double limit = isNavigationAccelerating(speed, target) ? traction : brake;
        return speed + Math.max(-limit, Math.min(limit, target - speed));
    }

    public static boolean isNavigationAccelerating(double speed, double target) {
        return speed != target && (speed == 0
            || (Math.signum(speed) == Math.signum(target) && Math.abs(target) > Math.abs(speed)));
    }

    public static float createDefaultAcceleration(Train train) {
        return (train.fuelTicks > 0
            ? AllConfigs.server().trains.poweredTrainAcceleration.getF()
            : AllConfigs.server().trains.trainAcceleration.getF()) / 400.0f;
    }
}
