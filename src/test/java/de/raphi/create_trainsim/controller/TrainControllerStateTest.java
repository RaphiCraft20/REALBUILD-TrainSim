package de.raphi.create_trainsim.controller;

import net.minecraft.nbt.NbtCompound;
import de.raphi.create_trainsim.mainswitch.TrainState;
import org.junit.Test;
import static de.raphi.create_trainsim.controller.TrainControllerState.Command.*;
import static de.raphi.create_trainsim.controller.TrainControllerState.Type.*;
import static de.raphi.create_trainsim.controller.TrainControllerState.NotchMode.*;
import static org.junit.Assert.*;

public class TrainControllerStateTest {
    @Test
    public void residualPressurePreventsApplyingTraction() {
        TrainControllerState state = new TrainControllerState();
        state.configureRealbuildPhysics(true);
        state.apply(REVERSER_FORWARD, true, false);
        state.apply(EMERGENCY_BRAKE, true, false);
        for (int i = 0; i < 80; i++) state.tickBrakePressure(1);
        for (int i = 0; i < 10; i++) state.apply(BRAKE_RELEASE, true, false);
        assertEquals(TrainControllerState.Rejection.BRAKE_APPLIED, state.apply(THROTTLE_UP, true, false));
        for (int i = 0; i < 300; i++) state.tickBrakePressure(1);
        assertEquals(TrainControllerState.Rejection.NONE, state.apply(THROTTLE_UP, true, false));
    }

    @Test
    public void brakePositionRequiresStoppedTrainAndPersists() {
        TrainControllerState state = new TrainControllerState();
        assertEquals(TrainControllerState.Rejection.BRAKE_POSITION_MOVING,
            state.apply(BRAKE_POSITION_G, true, true));
        assertEquals(TrainControllerState.Rejection.NONE, state.apply(BRAKE_POSITION_G, true, false));
        TrainControllerState restored = new TrainControllerState();
        restored.readNbt(state.writeNbt());
        assertEquals(de.raphi.create_trainsim.physics.VehiclePhysics.BrakeMode.G, restored.brakePosition());
        assertEquals(TrainControllerState.Rejection.BRAKE_POSITION_MOVING,
            TrainControllerState.brakePositionRejection(true, true, 50));
        assertEquals(TrainControllerState.Rejection.BRAKE_POSITION_UNAVAILABLE,
            TrainControllerState.brakePositionRejection(false, false, 50));
        assertEquals(TrainControllerState.Rejection.BRAKE_POSITION_UNAVAILABLE,
            TrainControllerState.brakePositionRejection(false, true, 0));
        assertEquals(TrainControllerState.Rejection.NONE,
            TrainControllerState.brakePositionRejection(false, true, 50));
    }

    @Test
    public void goodsPressureBuildsAndReleasesMoreSlowlyThanPassenger() {
        TrainControllerState p = new TrainControllerState();
        TrainControllerState g = new TrainControllerState();
        g.apply(BRAKE_POSITION_G, true, false);
        p.apply(EMERGENCY_BRAKE, true, false);
        g.apply(EMERGENCY_BRAKE, true, false);
        for (int i = 0; i < 80; i++) {
            p.tickBrakePressure(1);
            g.tickBrakePressure(1);
        }
        assertEquals(1, p.brakePressure(), 1e-9);
        assertEquals(.16, g.brakePressure(), 1e-9);
        assertEquals(72, p.brakeStartSpeed(), 0);
        for (int i = 0; i < 10; i++) {
            p.apply(BRAKE_RELEASE, true, false);
            g.apply(BRAKE_RELEASE, true, false);
        }
        p.tickBrakePressure(1);
        g.tickBrakePressure(1);
        assertEquals(1 - 1.0 / 300, p.brakePressure(), 1e-9);
        assertEquals(.16 - 1.0 / 1040, g.brakePressure(), 1e-9);
        TrainControllerState restored = new TrainControllerState();
        restored.readNbt(g.writeNbt());
        assertEquals(g.brakePressure(), restored.brakePressure(), 0);
    }
    @Test
    public void presetConfigurationPreservesStationSettingsWithoutDrivingState() {
        TrainControllerState source = new TrainControllerState();
        source.configure(NOTCHED_THROTTLE, 0.8, 1.7, DECIMAL, 24);
        source.configureMaxSpeed(160);
        source.configureAfb(true);
        source.configureRealbuildPhysics(true);
        NbtCompound configuration = source.writeConfigurationNbt();
        source.apply(REVERSER_FORWARD, true, false);
        source.apply(THROTTLE_UP, true, false);
        source.apply(BRAKE_APPLY, true, false);
        assertTrue(source.throttle() > 0);
        assertTrue(source.brake() > 0);
        assertEquals(configuration, source.writeConfigurationNbt());

        TrainControllerState restored = new TrainControllerState();
        restored.readNbt(source.writeConfigurationNbt());
        assertEquals(NOTCHED_THROTTLE, restored.type());
        assertEquals(DECIMAL, restored.notchMode());
        assertEquals(24, restored.maxNotches());
        assertEquals(0.8, restored.maxAcceleration(), 0);
        assertEquals(1.7, restored.maxBrakeDeceleration(), 0);
        assertEquals(160, restored.maxSpeed());
        assertTrue(restored.afbFitted());
        assertTrue(restored.realbuildPhysics());
        assertEquals(TrainControllerState.Direction.NEUTRAL, restored.direction());
        assertEquals(0, restored.throttle(), 0);
        assertEquals(0, restored.brake(), 0);
        assertEquals(0, restored.notch());
    }

    @Test
    public void presetConfigurationDoesNotEnableAfbOrApplyParkingBrake() {
        TrainControllerState source = new TrainControllerState();
        source.configure(SEPARATE_LEVERS, 1, INTEGER, 10);
        source.configureAfb(true);
        source.apply(AFB_SPEED_UP, true, false);
        source.apply(AFB_TOGGLE, true, false);
        source.apply(PARKING_BRAKE_APPLY, true, false);
        assertTrue(source.afbEnabled());
        assertTrue(source.parkingBrake());

        TrainControllerState restored = new TrainControllerState();
        restored.readNbt(source.writeConfigurationNbt());
        assertTrue(restored.afbAvailable());
        assertFalse(restored.afbEnabled());
        assertEquals(0, restored.afbTargetSpeed());
        assertFalse(restored.parkingBrake());
    }

    @Test
    public void physicsModeDefaultsToLegacyAndPersists() {
        TrainControllerState state = new TrainControllerState();
        assertFalse(state.realbuildPhysics());
        state.configureRealbuildPhysics(true);
        TrainControllerState restored = new TrainControllerState();
        restored.readNbt(state.writeNbt());
        assertTrue(restored.realbuildPhysics());
        restored.readNbt(new NbtCompound());
        assertFalse(restored.realbuildPhysics());
    }

    @Test
    public void physicalNavigationCannotInstantlyOverrideTractionOrBraking() {
        assertEquals(0, TrainAccelerationCalculator.limitNavigationSpeed(0, 0.03125, 0, 0.0025), 0);
        assertEquals(0.001, TrainAccelerationCalculator.limitNavigationSpeed(0, 0.03125, 0.001, 0.0025), 1e-12);
        assertEquals(0.0975, TrainAccelerationCalculator.limitNavigationSpeed(0.1, -0.1, 0.001, 0.0025), 1e-12);
        assertEquals(-0.0975, TrainAccelerationCalculator.limitNavigationSpeed(-0.1, 0, 0.001, 0.0025), 1e-12);
        assertTrue(TrainAccelerationCalculator.isNavigationAccelerating(0, -0.1));
        assertTrue(TrainAccelerationCalculator.isNavigationAccelerating(-0.1, -0.2));
        assertFalse(TrainAccelerationCalculator.isNavigationAccelerating(-0.2, -0.1));
        assertFalse(TrainAccelerationCalculator.isNavigationAccelerating(0.1, -0.1));
        assertFalse(TrainAccelerationCalculator.isNavigationAccelerating(0.1, 0.1));
    }

    @Test
    public void configuredMaximumIsNotReducedByCreateManualSpeedModifier() {
        TrainControllerState state = new TrainControllerState();
        assertEquals(0.75f, TrainAccelerationCalculator.manualSpeedModifier(state, 0.75f), 0);
        for (int kmh : new int[] {80, 120}) {
            state.configureMaxSpeed(kmh);
            float modifier = TrainAccelerationCalculator.manualSpeedModifier(state, 0.75f);
            double target = state.limitSpeed(kmh / 72.0 * modifier);
            assertEquals(kmh, target * 72, 1e-6);
            assertEquals(-kmh, state.limitSpeed(-kmh / 72.0 * modifier) * 72, 1e-6);
        }
        state.configureMaxSpeed(0);
        assertEquals(1.25f, TrainAccelerationCalculator.manualSpeedModifier(state, 1.25f), 0);
    }

    @Test
    public void maximumSpeedPersistsAndLimitsBothDirections() {
        TrainControllerState state = new TrainControllerState();
        assertEquals(3, state.limitSpeed(3), 0);
        state.configureMaxSpeed(144);
        assertEquals(2, state.limitSpeed(3), 0);
        assertEquals(-2, state.limitSpeed(-3), 0);
        assertEquals(1, state.limitSpeed(1), 0);
        TrainControllerState restored = new TrainControllerState();
        restored.readNbt(state.writeNbt());
        assertEquals(144, restored.maxSpeed());
        assertEquals(-2, restored.limitSpeed(-3), 0);
        restored.configureMaxSpeed(0);
        assertEquals(3, restored.limitSpeed(3), 0);
    }

    @Test
    public void invalidMaximumSpeedsAreRejectedOrResetWhenLoading() {
        TrainControllerState state = new TrainControllerState();
        assertThrows(IllegalArgumentException.class, () -> state.configureMaxSpeed(-1));
        assertThrows(IllegalArgumentException.class,
            () -> state.configureMaxSpeed(TrainControllerState.MAX_CONFIGURED_SPEED + 1));
        NbtCompound nbt = state.writeNbt();
        nbt.putInt("MaxSpeed", -1);
        state.readNbt(nbt);
        assertEquals(0, state.maxSpeed());
    }

    @Test
    public void combinedLeverAndEmergencyBrake() {
        TrainControllerState state = new TrainControllerState();
        state.apply(REVERSER_FORWARD, true, false);
        state.apply(THROTTLE_UP, true, false);
        assertEquals(0.1, TrainAccelerationCalculator.requested(state, true), 1e-9);
        state.apply(BRAKE_APPLY, true, false);
        assertEquals(0, state.throttle(), 0);
        state.apply(BRAKE_APPLY, true, false);
        assertEquals(0.1, state.brake(), 0);
        state.apply(BRAKE_RELEASE, true, false);
        state.apply(THROTTLE_FULL, true, false);
        state.apply(EMERGENCY_BRAKE, false, false);
        assertEquals(-1, state.combinedLever(), 0);
        assertEquals(0, TrainAccelerationCalculator.requested(state, true), 0);
    }

    @Test
    public void combinedLeverMovesThroughNeutralBetweenTractionAndBraking() {
        TrainControllerState state = new TrainControllerState();
        state.apply(REVERSER_FORWARD, true, false);
        state.apply(THROTTLE_UP, true, false);
        assertEquals(0.1, state.combinedLever(), 0);
        state.apply(THROTTLE_DOWN, true, false);
        assertEquals(0, state.combinedLever(), 0);
        state.apply(THROTTLE_DOWN, true, false);
        assertEquals(-0.1, state.combinedLever(), 0);
        state.apply(THROTTLE_DOWN, true, false);
        assertEquals(-0.2, state.combinedLever(), 0);
        state.apply(THROTTLE_UP, true, false);
        state.apply(THROTTLE_UP, true, false);
        assertEquals(0, state.combinedLever(), 0);
        state.apply(THROTTLE_UP, true, false);
        assertEquals(0.1, state.combinedLever(), 0);
    }

    @Test
    public void combinedLeverBrakingWorksWithMainSwitchOffAndZeroCommandDoesNotApplyBrake() {
        TrainControllerState state = new TrainControllerState();
        state.apply(THROTTLE_ZERO, false, false);
        assertEquals(0, state.brake(), 0);
        for (int i = 0; i < 10; i++) state.apply(THROTTLE_DOWN, false, false);
        assertEquals(1, state.brake(), 0);
        state.apply(THROTTLE_UP, false, false);
        assertEquals(0.9, state.brake(), 0);
        state.apply(THROTTLE_ZERO, false, false);
        assertEquals(0.9, state.brake(), 0);
        assertEquals(0, state.throttle(), 0);
    }

    @Test
    public void brakeDetentsTraverseAndPersistForEveryController() {
        for (TrainControllerState.Type type : TrainControllerState.Type.values()) {
            TrainState train = new TrainState();
            TrainControllerState state = train.controller();
            state.configure(type, 1, INTEGER, 10);
            TrainControllerState.Command apply = type == COMBINED_LEVER ? THROTTLE_DOWN : BRAKE_APPLY;
            TrainControllerState.Command release = type == COMBINED_LEVER ? THROTTLE_UP : BRAKE_RELEASE;
            for (int i = 0; i < 10; i++) state.apply(apply, false, true);
            assertEquals(1, state.brake(), 0);
            state.apply(apply, false, true);
            assertEquals(TrainControllerState.FAST_BRAKE, state.brake(), 0);
            assertEquals(TrainControllerState.BrakeMode.FAST, state.brakeMode());
            TrainState restored = new TrainState();
            restored.readNbt(train.writeNbt());
            assertEquals(state.brake(), restored.controller().brake(), 0);
            state.apply(apply, false, true);
            state.apply(apply, false, true);
            assertEquals(TrainControllerState.MAGNETIC_BRAKE, state.brake(), 0);
            assertEquals(TrainControllerState.BrakeMode.MAGNETIC, state.brakeMode());
            restored.readNetworkNbt(train.writeNetworkNbt());
            assertEquals(state.brake(), restored.controller().brake(), 0);
            assertEquals(TrainControllerState.BrakeMode.MAGNETIC, restored.controller().brakeMode());
            state.apply(PARKING_BRAKE_APPLY, false, true);
            assertEquals(TrainControllerState.MAGNETIC_BRAKE, state.effectiveBrake(), 0);
            state.apply(PARKING_BRAKE_RELEASE, false, true);
            state.apply(release, false, true);
            assertEquals(TrainControllerState.FAST_BRAKE, state.brake(), 0);
            state.apply(release, false, true);
            assertEquals(1, state.brake(), 0);
            assertEquals(TrainControllerState.BrakeMode.SERVICE, state.brakeMode());
            state.apply(release, false, true);
            assertEquals(0.9, state.brake(), 0);
            assertEquals(0, TrainAccelerationCalculator.requested(state, true), 0);
            state.apply(EMERGENCY_BRAKE, false, true);
            assertEquals(1, state.brake(), 0);
        }
    }

    @Test
    public void legacyAndInvalidBrakePositionsAreReadSafely() {
        TrainControllerState state = new TrainControllerState();
        NbtCompound nbt = state.writeNbt();
        nbt.putDouble("Brake", 0.7);
        state.readNbt(nbt);
        assertEquals(0.7, state.brake(), 0);
        nbt.putDouble("Brake", 1.2);
        state.readNbt(nbt);
        assertEquals(1, state.brake(), 0);
        nbt.putDouble("Brake", Double.NaN);
        state.readNbt(nbt);
        assertEquals(1, state.brake(), 0);
    }

    @Test
    public void throttleDownDoesNotApplySeparateOrNotchedBrakes() {
        for (TrainControllerState.Type type : new TrainControllerState.Type[] { SEPARATE_LEVERS, NOTCHED_THROTTLE }) {
            TrainControllerState state = new TrainControllerState();
            state.configure(type, 1, INTEGER, 10);
            state.apply(THROTTLE_DOWN, true, false);
            assertEquals(0, state.brake(), 0);
        }
    }

    @Test
    public void combinedAndSeparateThrottleChangesByTenPercent() {
        for (TrainControllerState.Type type : new TrainControllerState.Type[] { COMBINED_LEVER, SEPARATE_LEVERS }) {
            TrainControllerState state = new TrainControllerState();
            state.configure(type, 1, INTEGER, 10);
            state.apply(REVERSER_FORWARD, true, false);
            for (int step = 1; step <= 10; step++) {
                state.apply(THROTTLE_UP, true, false);
                assertEquals(step / 10.0, state.throttle(), 1e-9);
            }
            state.apply(THROTTLE_UP, true, false);
            assertEquals(1, state.throttle(), 0);
            for (int step = 9; step >= 0; step--) {
                state.apply(THROTTLE_DOWN, true, false);
                assertEquals(step / 10.0, state.throttle(), 1e-9);
            }
            assertEquals(0, state.brake(), 0);
        }
    }

    @Test
    public void separateBrakeRequiresThrottleZeroBeforeUnlock() {
        TrainControllerState state = new TrainControllerState();
        state.configure(SEPARATE_LEVERS, 1, INTEGER, 8);
        state.apply(REVERSER_FORWARD, true, false);
        state.apply(THROTTLE_FULL, true, false);
        state.apply(BRAKE_APPLY, true, false);
        state.apply(BRAKE_RELEASE, true, false);
        assertTrue(state.tractionLocked());
        assertEquals(0, TrainAccelerationCalculator.requested(state, true), 0);
        state.apply(THROTTLE_ZERO, true, false);
        assertFalse(state.tractionLocked());
        state.apply(THROTTLE_UP, true, false);
        assertEquals(0.1, TrainAccelerationCalculator.requested(state, true), 1e-9);
        state.mainSwitchOff();
        assertEquals(0, state.throttle(), 0);
    }

    @Test
    public void notchLimitsAndDirection() {
        for (TrainControllerState.NotchMode mode : TrainControllerState.NotchMode.values()) {
            TrainControllerState state = new TrainControllerState();
            state.configure(NOTCHED_THROTTLE, 1.5, mode, 3);
            state.apply(THROTTLE_UP, true, false);
            assertEquals(0, state.notch());
            state.apply(REVERSER_BACKWARD, true, false);
            for (int i = 0; i < 5; i++) state.apply(THROTTLE_UP, true, false);
            assertEquals(3, state.notch());
            assertEquals(-1.5, TrainAccelerationCalculator.requested(state, true), 1e-9);
            state.apply(REVERSER_FORWARD, true, true);
            assertEquals(TrainControllerState.Direction.BACKWARD, state.direction());
            state.apply(EMERGENCY_BRAKE, false, true);
            state.apply(BRAKE_RELEASE, false, true);
            state.apply(THROTTLE_ZERO, false, true);
            assertEquals(0, state.notch());
            assertEquals(0, TrainAccelerationCalculator.requested(state, false), 0);
        }
    }

    @Test
    public void persistenceAndInvalidValues() {
        TrainControllerState first = new TrainControllerState();
        first.configure(NOTCHED_THROTTLE, 2, DECIMAL, 8);
        first.apply(REVERSER_FORWARD, true, false);
        first.apply(THROTTLE_UP, true, false);
        NbtCompound nbt = first.writeNbt();
        TrainControllerState second = new TrainControllerState();
        second.readNbt(nbt);
        assertEquals(1, second.notch());
        assertEquals(0.25, TrainAccelerationCalculator.requested(second, true), 1e-9);
        nbt.putDouble("MaxAcceleration", Double.NaN);
        nbt.putInt("MaxNotches", -1);
        nbt.putString("Direction", "invalid");
        second.readNbt(nbt);
        assertEquals(1, second.maxAcceleration(), 0);
        assertEquals(10, second.maxNotches());
        assertEquals(TrainControllerState.Direction.NEUTRAL, second.direction());
    }

    @Test
    public void trainSaveAndMainSwitchAreIndependent() {
        TrainState first = new TrainState();
        TrainState other = new TrainState();
        first.setMainSwitchOn(true);
        first.controller().apply(REVERSER_FORWARD, true, false);
        first.controller().apply(THROTTLE_FULL, true, false);
        TrainState restored = new TrainState();
        restored.readNbt(first.writeNbt());
        assertEquals(1, restored.controller().throttle(), 0);
        assertEquals(0, other.controller().throttle(), 0);
        restored.setMainSwitchOn(false);
        restored.setMainSwitchOn(true);
        assertEquals(0, restored.controller().throttle(), 0);
        assertEquals(1, first.controller().throttle(), 0);
    }

    @Test
    public void parkingBrakePersistsPerTrainAndRequiresFreshTractionAfterRelease() {
        TrainState first = new TrainState();
        TrainState other = new TrainState();
        TrainControllerState controller = first.controller();
        controller.apply(REVERSER_FORWARD, true, false);
        controller.apply(THROTTLE_FULL, true, false);
        controller.apply(PARKING_BRAKE_APPLY, false, true);
        assertTrue(controller.parkingBrake());
        assertFalse(other.controller().parkingBrake());
        assertEquals(0, controller.throttle(), 0);
        assertEquals(1, TrainAccelerationCalculator.appliedMagnitude(controller, false), 0);
        assertEquals(TrainControllerState.Rejection.PARKING_BRAKE_APPLIED,
            controller.apply(THROTTLE_UP, true, false));
        assertEquals(0, TrainAccelerationCalculator.requested(controller, true), 0);

        TrainState restored = new TrainState();
        restored.readNbt(first.writeNbt());
        assertTrue(restored.controller().parkingBrake());
        restored.controller().apply(PARKING_BRAKE_RELEASE, false, false);
        assertFalse(restored.controller().parkingBrake());
        assertEquals(0, TrainAccelerationCalculator.requested(restored.controller(), true), 0);
        assertEquals(TrainControllerState.Rejection.NONE, restored.controller().apply(THROTTLE_UP, true, false));
        assertTrue(TrainAccelerationCalculator.requested(restored.controller(), true) > 0);
        assertFalse(new TrainControllerState().parkingBrake());
    }

    @Test
    public void parkingBrakeRejectsTractionForEachControllerAndPreservesServiceBrake() {
        for (TrainControllerState.Type type : TrainControllerState.Type.values()) {
            TrainControllerState state = new TrainControllerState();
            state.configure(type, 1, INTEGER, 10);
            state.apply(REVERSER_FORWARD, true, false);
            state.apply(THROTTLE_UP, true, false);
            state.apply(PARKING_BRAKE_APPLY, true, true);
            assertEquals(0, state.throttle(), 0);
            assertEquals(TrainControllerState.Rejection.PARKING_BRAKE_APPLIED, state.apply(THROTTLE_UP, true, false));
            state.apply(EMERGENCY_BRAKE, false, true);
            state.apply(PARKING_BRAKE_RELEASE, false, false);
            assertEquals(1, state.brake(), 0);
            assertEquals(0, TrainAccelerationCalculator.requested(state, true), 0);
        }
    }

    @Test
    public void afbAvailabilityTargetAndStatePersist() {
        TrainControllerState state = new TrainControllerState();
        assertEquals(TrainControllerState.Rejection.AFB_UNAVAILABLE, state.apply(AFB_TOGGLE, true, false));
        state.configureAfb(true);
        assertEquals(0, state.afbTargetSpeed());
        state.apply(AFB_SPEED_UP, true, false);
        state.apply(AFB_SPEED_UP, true, false);
        state.apply(AFB_SPEED_DOWN, true, false);
        state.apply(AFB_TOGGLE, true, false);
        assertTrue(state.afbEnabled());
        TrainControllerState restored = new TrainControllerState();
        restored.readNbt(state.writeNbt());
        assertTrue(restored.afbFitted());
        assertTrue(restored.afbEnabled());
        assertEquals(10, restored.afbTargetSpeed());
        restored.configure(NOTCHED_THROTTLE, 1, INTEGER, 10);
        assertFalse(restored.afbEnabled());
        assertEquals(TrainControllerState.Rejection.AFB_UNAVAILABLE, restored.apply(AFB_TOGGLE, true, false));
        NbtCompound malformed = restored.writeNbt();
        malformed.putBoolean("AfbEnabled", true);
        restored.readNbt(malformed);
        assertFalse(restored.afbEnabled());
        restored.configure(COMBINED_LEVER, 1, INTEGER, 10);
        restored.configureAfb(false);
        assertFalse(restored.afbEnabled());
    }

    @Test
    public void afbRespectsInterlocksAndManualBraking() {
        TrainControllerState state = new TrainControllerState();
        state.configure(SEPARATE_LEVERS, 2, 1.5, INTEGER, 10);
        state.configureAfb(true);
        state.apply(REVERSER_FORWARD, true, false);
        state.apply(THROTTLE_UP, true, false);
        state.apply(BRAKE_APPLY, true, false);
        state.apply(BRAKE_RELEASE, true, false);
        assertTrue(state.tractionLocked());
        state.apply(AFB_TOGGLE, true, false);
        assertEquals(0, state.throttle(), 0);
        assertTrue(state.tractionLocked());
        assertFalse(TrainAccelerationCalculator.afbControlling(state, true));
        state.apply(THROTTLE_ZERO, true, false);
        assertTrue(TrainAccelerationCalculator.afbControlling(state, true));
        assertFalse(TrainAccelerationCalculator.afbControlling(state, false));
        assertEquals(TrainControllerState.Rejection.AFB_ACTIVE, state.apply(THROTTLE_UP, true, false));
        state.apply(BRAKE_APPLY, true, false);
        assertTrue(state.afbEnabled());
        assertFalse(TrainAccelerationCalculator.afbControlling(state, true));
        assertEquals(0.15, TrainAccelerationCalculator.appliedMagnitude(state, true), 1e-9);
        state.apply(BRAKE_RELEASE, true, false);
        assertTrue(TrainAccelerationCalculator.afbControlling(state, true));
        state.apply(PARKING_BRAKE_APPLY, true, false);
        assertFalse(TrainAccelerationCalculator.afbControlling(state, true));
        state.apply(PARKING_BRAKE_RELEASE, true, false);
        assertTrue(TrainAccelerationCalculator.afbControlling(state, true));
        state.apply(AFB_TOGGLE, true, false);
        assertFalse(state.afbEnabled());
        assertEquals(0, state.throttle(), 0);
    }

    @Test
    public void afbConvertsKmhAndUsesConfiguredSpeedLimitAndBraking() {
        assertEquals(1, TrainAccelerationCalculator.afbTarget(2, 72), 1e-12);
        assertEquals(-1, TrainAccelerationCalculator.afbTarget(-2, 72), 1e-12);
        assertEquals(0.4, TrainAccelerationCalculator.afbTarget(0.4, 120), 1e-12);
        assertEquals(0, TrainAccelerationCalculator.afbTarget(0.4, 0), 0);
        assertFalse(TrainAccelerationCalculator.afbBraking(0, 0.4));
        assertFalse(TrainAccelerationCalculator.afbBraking(-0.2, -0.4));
        assertTrue(TrainAccelerationCalculator.afbBraking(-0.4, -0.2));
        assertTrue(TrainAccelerationCalculator.afbBraking(-0.2, 0.2));
        assertTrue(TrainAccelerationCalculator.afbBraking(0, 0));
    }

    @Test
    public void brakeIsAvailableWithoutMainSwitch() {
        TrainControllerState state = new TrainControllerState();
        state.configure(SEPARATE_LEVERS, 1, INTEGER, 8);
        state.apply(EMERGENCY_BRAKE, false, false);
        assertEquals(1, state.brake(), 0);
        state.apply(BRAKE_RELEASE, false, false);
        assertEquals(0.9, state.brake(), 0);
        state.apply(THROTTLE_UP, false, false);
        assertEquals(0, state.throttle(), 0);
    }

    @Test
    public void appliedAccelerationCoastsAndBrakesIndependentlyOfMainSwitch() {
        TrainControllerState state = new TrainControllerState();
        state.apply(REVERSER_FORWARD, true, false);
        state.apply(THROTTLE_UP, true, false);
        assertEquals(0.1, TrainAccelerationCalculator.appliedMagnitude(state, true), 1e-9);
        state.mainSwitchOff();
        assertEquals(0, TrainAccelerationCalculator.appliedMagnitude(state, false), 0);
        state.apply(EMERGENCY_BRAKE, false, false);
        assertEquals(1, TrainAccelerationCalculator.appliedMagnitude(state, false), 0);
        state.apply(BRAKE_RELEASE, false, false);
        assertEquals(0.9, TrainAccelerationCalculator.appliedMagnitude(state, false), 0);
    }

    @Test
    public void combinedFullMovesFromBrakingToMaximumWhenPermitted() {
        TrainControllerState state = new TrainControllerState();
        state.apply(REVERSER_FORWARD, true, false);
        state.apply(EMERGENCY_BRAKE, true, false);
        state.apply(THROTTLE_FULL, true, false);
        assertEquals(0, state.brake(), 0);
        assertEquals(1, state.throttle(), 0);
    }

    @Test
    public void reverserStepsThroughNeutralAndCannotChangeWhileMoving() {
        TrainControllerState state = new TrainControllerState();
        assertEquals(TrainControllerState.Direction.NEUTRAL, state.direction());
        state.apply(THROTTLE_UP, true, false);
        assertEquals(0, state.throttle(), 0);
        state.apply(REVERSER_FORWARD, false, false);
        assertEquals(TrainControllerState.Direction.FORWARD, state.direction());
        state.apply(THROTTLE_UP, true, false);
        state.apply(REVERSER_BACKWARD, true, true);
        assertEquals(TrainControllerState.Direction.FORWARD, state.direction());
        state.apply(REVERSER_BACKWARD, true, false);
        assertEquals(TrainControllerState.Direction.NEUTRAL, state.direction());
        assertEquals(0, TrainAccelerationCalculator.requested(state, true), 0);
        TrainControllerState restored = new TrainControllerState();
        restored.readNbt(state.writeNbt());
        assertEquals(TrainControllerState.Direction.NEUTRAL, restored.direction());
        state.apply(REVERSER_BACKWARD, true, false);
        assertEquals(TrainControllerState.Direction.BACKWARD, state.direction());
        state.apply(REVERSER_FORWARD, true, false);
        assertEquals(TrainControllerState.Direction.NEUTRAL, state.direction());
    }

    @Test
    public void firstThrottleStepIsNoticeableAndRemainsProportional() {
        TrainControllerState state = new TrainControllerState();
        state.apply(REVERSER_FORWARD, true, false);
        state.apply(THROTTLE_UP, true, false);
        double acceleration = TrainAccelerationCalculator.requested(state, true);
        assertEquals(0.1, acceleration, 1e-9);
        double distance = 0;
        double speed = 0;
        for (int tick = 0; tick < 100; tick++) {
            speed += acceleration / 400;
            distance += speed;
        }
        assertTrue("First throttle step should travel at least half a block in five seconds", distance > 0.5);
        assertEquals(0, TrainAccelerationCalculator.requested(state, false), 0);
    }

    @Test
    public void rejectsInvalidNetworkConfiguration() {
        assertTrue(TrainControlNetworking.validConfiguration(0, 1, 0, 10));
        assertFalse(TrainControlNetworking.validConfiguration(-1, 1, 0, 10));
        assertFalse(TrainControlNetworking.validConfiguration(0, Double.NaN, 0, 10));
        assertFalse(TrainControlNetworking.validConfiguration(0, 4, 0, 10));
        assertFalse(TrainControlNetworking.validConfiguration(0, 1, 2, 10));
        assertFalse(TrainControlNetworking.validConfiguration(0, 1, 0, 0));
    }

    @Test
    public void stationConfigurationRespectsBoundsAndPersists() {
        assertTrue(TrainControlNetworking.validConfiguration(2, 0.01, 1, 1));
        assertTrue(TrainControlNetworking.validConfiguration(2, 3.0, 1, 100));
        assertFalse(TrainControlNetworking.validConfiguration(2, 0.009, 1, 1));
        assertFalse(TrainControlNetworking.validConfiguration(2, Double.POSITIVE_INFINITY, 1, 1));
        assertFalse(TrainControlNetworking.validConfiguration(2, 1, 1, 101));

        TrainState first = new TrainState();
        first.controller().configure(NOTCHED_THROTTLE, 2.5, DECIMAL, 17);
        TrainState restored = new TrainState();
        restored.readNbt(first.writeNbt());
        assertEquals(NOTCHED_THROTTLE, restored.controller().type());
        assertEquals(2.5, restored.controller().maxAcceleration(), 0);
        assertEquals(DECIMAL, restored.controller().notchMode());
        assertEquals(17, restored.controller().maxNotches());
        assertEquals(COMBINED_LEVER, new TrainState().controller().type());
    }

    @Test
    public void brakeStrengthIsIndependentAndPersists() {
        TrainControllerState state = new TrainControllerState();
        state.configure(SEPARATE_LEVERS, 2.4, 1.5, INTEGER, 10);
        state.apply(REVERSER_FORWARD, true, false);
        state.apply(THROTTLE_UP, true, false);
        assertEquals(0.24, TrainAccelerationCalculator.appliedMagnitude(state, true), 1e-9);
        for (int i = 0; i < 5; i++) state.apply(BRAKE_APPLY, false, false);
        assertEquals(0.75, TrainAccelerationCalculator.appliedMagnitude(state, false), 1e-9);
        state.apply(EMERGENCY_BRAKE, false, false);
        assertEquals(1.5, TrainAccelerationCalculator.appliedMagnitude(state, false), 1e-9);

        TrainControllerState restored = new TrainControllerState();
        restored.readNbt(state.writeNbt());
        assertEquals(2.4, restored.maxAcceleration(), 0);
        assertEquals(1.5, restored.maxBrakeDeceleration(), 0);
        assertEquals(1.5, TrainAccelerationCalculator.appliedMagnitude(restored, false), 0);
        restored.configure(NOTCHED_THROTTLE, 0.8, DECIMAL, 8);
        assertEquals(1.5, restored.maxBrakeDeceleration(), 0);
    }

    @Test
    public void scheduledAccelerationAndBrakingUseIndependentConfiguredRates() {
        TrainControllerState state = new TrainControllerState();
        state.configure(SEPARATE_LEVERS, 2.4, 0.6, INTEGER, 10);
        state.apply(EMERGENCY_BRAKE, false, false);
        state.apply(PARKING_BRAKE_APPLY, false, false);
        float acceleration = 2.4f / 400;
        float braking = 0.6f / 400;
        assertEquals(acceleration, TrainAccelerationCalculator.scheduledAcceleration(state, 0, 1), 1e-8);
        assertEquals(acceleration, TrainAccelerationCalculator.scheduledAcceleration(state, 0.2, 1), 1e-8);
        assertEquals(acceleration, TrainAccelerationCalculator.scheduledAcceleration(state, -0.2, -1), 1e-8);
        assertEquals(braking, TrainAccelerationCalculator.scheduledAcceleration(state, 0.2, 0), 1e-8);
        assertEquals(braking, TrainAccelerationCalculator.scheduledAcceleration(state, -0.2, -0.1), 1e-8);
        assertEquals(braking, TrainAccelerationCalculator.scheduledAcceleration(state, 0.2, -1), 1e-8);
        assertEquals(braking, TrainAccelerationCalculator.scheduledAcceleration(state, -0.2, 1), 1e-8);
        assertEquals(braking, TrainAccelerationCalculator.scheduledBraking(state), 1e-8);
    }

    @Test
    public void olderOrInvalidBrakeSettingsPreservePreviousBrakeStrength() {
        NbtCompound legacy = new NbtCompound();
        legacy.putDouble("MaxAcceleration", 2.25);
        TrainControllerState restored = new TrainControllerState();
        restored.readNbt(legacy);
        assertEquals(2.25, restored.maxBrakeDeceleration(), 0);
        legacy.putDouble("MaxBrakeDeceleration", Double.NaN);
        restored.readNbt(legacy);
        assertEquals(2.25, restored.maxBrakeDeceleration(), 0);
    }

    @Test
    public void stationBrakeStrengthRejectsInvalidValues() {
        assertTrue(TrainControlNetworking.validConfiguration(0, 1, 0.01, 0, 10));
        assertTrue(TrainControlNetworking.validConfiguration(0, 1, 3.0, 0, 10));
        assertFalse(TrainControlNetworking.validConfiguration(0, 1, 0, 0, 10));
        assertFalse(TrainControlNetworking.validConfiguration(0, 1, 3.01, 0, 10));
        assertFalse(TrainControlNetworking.validConfiguration(0, 1, Double.NaN, 0, 10));
        assertFalse(TrainControlNetworking.validConfiguration(0, 1, Double.POSITIVE_INFINITY, 0, 10));
        TrainControllerState state = new TrainControllerState();
        assertThrows(IllegalArgumentException.class, () -> state.configure(COMBINED_LEVER, 1, 0, INTEGER, 10));
    }

    @Test
    public void changingControllerTypePreservesBrakeAndClearsTraction() {
        TrainControllerState state = new TrainControllerState();
        state.configure(SEPARATE_LEVERS, 1, INTEGER, 10);
        state.apply(REVERSER_FORWARD, true, false);
        state.apply(THROTTLE_FULL, true, false);
        state.apply(BRAKE_APPLY, true, false);
        state.configure(NOTCHED_THROTTLE, 2, DECIMAL, 8);
        assertEquals(0, state.throttle(), 0);
        assertEquals(0.1, state.brake(), 0);
        assertTrue(state.tractionLocked());
    }

    @Test
    public void reportsOnlyActualInterlockRejections() {
        TrainControllerState state = new TrainControllerState();
        assertEquals(TrainControllerState.Rejection.MAIN_SWITCH_OFF, state.apply(THROTTLE_UP, false, false));
        assertEquals(TrainControllerState.Rejection.REVERSER_NEUTRAL, state.apply(THROTTLE_UP, true, false));
        assertEquals(TrainControllerState.Rejection.NONE, state.apply(REVERSER_FORWARD, false, false));
        assertEquals(TrainControllerState.Rejection.TRAIN_MOVING, state.apply(REVERSER_BACKWARD, true, true));
        assertEquals(TrainControllerState.Direction.FORWARD, state.direction());
        assertEquals(TrainControllerState.Rejection.NONE, state.apply(REVERSER_FORWARD, true, true));

        state.configure(SEPARATE_LEVERS, 1, INTEGER, 10);
        state.apply(THROTTLE_UP, true, false);
        state.apply(BRAKE_APPLY, true, false);
        assertEquals(TrainControllerState.Rejection.BRAKE_APPLIED, state.apply(THROTTLE_UP, true, false));
        state.apply(BRAKE_RELEASE, true, false);
        assertEquals(TrainControllerState.Rejection.TRACTION_LOCKED, state.apply(THROTTLE_UP, true, false));
        state.apply(THROTTLE_ZERO, true, false);
        assertEquals(TrainControllerState.Rejection.NONE, state.apply(THROTTLE_UP, true, false));

        state.configure(COMBINED_LEVER, 1, INTEGER, 10);
        state.apply(BRAKE_APPLY, false, false);
        assertEquals(TrainControllerState.Rejection.NONE, state.apply(THROTTLE_UP, false, false));
        assertEquals(0, state.brake(), 0);
    }
}
