package de.raphi.create_trainsim.mainswitch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import de.raphi.create_trainsim.controller.TrainControllerState.Command;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Identifier;
import org.junit.Test;

public class TrainControlIntegrationTest {
    @Test
    public void wheelSlipWarningIsTransientAndSyncedWithoutPersisting() {
        TrainState state = new TrainState();
        state.recordWheelSlip();
        assertTrue(state.finishWheelSlipTick(true));
        assertTrue(state.wheelSlip());
        assertFalse(state.writeNbt().contains("WheelSlip"));
        TrainState remote = new TrainState();
        remote.readNetworkNbt(state.writeNetworkNbt());
        assertTrue(remote.wheelSlip());
        remote.readNbt(state.writeNbt());
        assertFalse(remote.wheelSlip());

        for (int i = 0; i < 9; i++) {
            assertFalse(state.finishWheelSlipTick(true));
            assertTrue(state.wheelSlip());
        }
        assertTrue(state.finishWheelSlipTick(true));
        assertFalse(state.wheelSlip());
        assertFalse(state.finishWheelSlipTick(true));
        state.recordWheelSlip();
        assertTrue(state.finishWheelSlipTick(true));
        assertTrue(state.finishWheelSlipTick(false));
        assertFalse(state.wheelSlip());
    }

    @Test
    public void recognizesCreateAndTaggedGrenzzeichenControlsOnly() {
        assertTrue(MainSwitchNetworking.isRecognizedControl(true, false));
        assertTrue(MainSwitchNetworking.isRecognizedControl(true, true));
        assertTrue(MainSwitchNetworking.isRecognizedControl(false, true));
        assertFalse(MainSwitchNetworking.isRecognizedControl(false, false));
    }

    @Test
    public void manualDrivingTakesPriorityOverAnActiveSchedule() {
        assertTrue(TrainControlIntegration.isAutonomouslyScheduled(true, false, false));
        assertFalse(TrainControlIntegration.isAutonomouslyScheduled(true, false, true));
        assertFalse(TrainControlIntegration.isAutonomouslyScheduled(true, true, false));
        assertFalse(TrainControlIntegration.isAutonomouslyScheduled(false, false, false));
    }

    @Test
    public void trainStatesAreIndependentAndPersist() {
        TrainState first = new TrainState();
        TrainState second = new TrainState();
        assertFalse(first.isMainSwitchOn());
        assertFalse(second.isMainSwitchOn());
        first.setMainSwitchOn(true);
        assertTrue(first.isMainSwitchOn());
        assertFalse(second.isMainSwitchOn());

        NbtCompound savedFirst = first.writeNbt();
        NbtCompound savedSecond = second.writeNbt();
        TrainState restoredFirst = new TrainState();
        TrainState restoredSecond = new TrainState();
        restoredFirst.readNbt(savedFirst);
        restoredSecond.readNbt(savedSecond);
        assertTrue(restoredFirst.isMainSwitchOn());
        assertFalse(restoredSecond.isMainSwitchOn());
        restoredFirst.setMainSwitchOn(false);
        assertFalse(restoredFirst.isMainSwitchOn());
        assertFalse(restoredSecond.isMainSwitchOn());
        restoredFirst.readNbt(new NbtCompound());
        assertFalse(restoredFirst.isMainSwitchOn());
    }

    @Test
    public void offBlocksAccelerationButAllowsBrakingWithoutReversal() {
        assertEquals(0, TrainControlIntegration.targetSpeed(false, 0, 1), 0);
        assertEquals(0, TrainControlIntegration.targetSpeed(false, 0, -1), 0);
        assertEquals(0.5, TrainControlIntegration.targetSpeed(false, 0.5, 1), 0);
        assertEquals(-0.5, TrainControlIntegration.targetSpeed(false, -0.5, -1), 0);
        assertEquals(0, TrainControlIntegration.targetSpeed(false, 0.5, -1), 0);
        assertEquals(0, TrainControlIntegration.targetSpeed(false, -0.5, 1), 0);
        assertEquals(0.2, TrainControlIntegration.targetSpeed(false, 0.5, 0.2), 0);
        assertEquals(-0.2, TrainControlIntegration.targetSpeed(false, -0.5, -0.2), 0);
        assertEquals(0, TrainControlIntegration.targetSpeed(false, 0.5, 0), 0);
    }

    @Test
    public void onPreservesCreateTargetSpeed() {
        assertEquals(1, TrainControlIntegration.targetSpeed(true, 0, 1), 0);
        assertEquals(-1, TrainControlIntegration.targetSpeed(true, 0.5, -1), 0);
    }

    @Test
    public void reverserUsesCreatesStoppedSpeedTolerance() {
        assertFalse(TrainControlIntegration.isMoving(0));
        assertFalse(TrainControlIntegration.isMoving(0.000001));
        assertFalse(TrainControlIntegration.isMoving(-0.000001));
        assertTrue(TrainControlIntegration.isMoving(0.00002));
        assertTrue(TrainControlIntegration.isMoving(-0.00002));
        assertTrue(TrainControlIntegration.isMoving(Double.NaN));

        TrainState state = new TrainState();
        state.controller().apply(Command.REVERSER_FORWARD, false, TrainControlIntegration.isMoving(0));
        state.controller().apply(Command.REVERSER_BACKWARD, false, TrainControlIntegration.isMoving(0.00002));
        assertEquals(de.raphi.create_trainsim.controller.TrainControllerState.Direction.FORWARD,
            state.controller().direction());
        state.controller().apply(Command.REVERSER_BACKWARD, false, TrainControlIntegration.isMoving(0.000001));
        assertEquals(de.raphi.create_trainsim.controller.TrainControllerState.Direction.NEUTRAL,
            state.controller().direction());
    }

    @Test
    public void reverserMapsToCreateCabControlsWithInterlocks() {
        TrainState state = new TrainState();
        assertEquals(-1, TrainControlIntegration.controllerSpeedInput(state));
        state.setMainSwitchOn(true);
        state.controller().apply(Command.REVERSER_FORWARD, true, false);
        assertEquals(-1, TrainControlIntegration.controllerSpeedInput(state));
        state.controller().apply(Command.THROTTLE_UP, true, false);
        assertEquals(0, TrainControlIntegration.controllerSpeedInput(state));
        state.controller().apply(Command.REVERSER_BACKWARD, true, false);
        assertEquals(-1, TrainControlIntegration.controllerSpeedInput(state));
        state.controller().apply(Command.REVERSER_BACKWARD, true, false);
        assertEquals(1, TrainControlIntegration.controllerSpeedInput(state));
        state.controller().apply(Command.EMERGENCY_BRAKE, true, false);
        assertEquals(-1, TrainControlIntegration.controllerSpeedInput(state));
        state.setMainSwitchOn(false);
        assertEquals(-1, TrainControlIntegration.controllerSpeedInput(state));
    }
}
