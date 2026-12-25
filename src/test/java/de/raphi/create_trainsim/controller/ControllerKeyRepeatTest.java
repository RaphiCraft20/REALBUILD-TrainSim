package de.raphi.create_trainsim.controller;

import org.junit.Test;
import static de.raphi.create_trainsim.controller.TrainControllerState.Command.*;
import static org.junit.Assert.*;

public class ControllerKeyRepeatTest {
    @Test
    public void throttleAndBrakesRepeatAfterDelayAndStopOnRelease() {
        for (TrainControllerState.Command command : new TrainControllerState.Command[] {
                THROTTLE_UP, THROTTLE_DOWN, BRAKE_APPLY, BRAKE_RELEASE, AFB_SPEED_UP, AFB_SPEED_DOWN }) {
            ControllerKeyRepeat repeat = new ControllerKeyRepeat();
            ControllerKeyRepeat.Action first = repeat.update(command, true, command);
            assertNotNull(first);
            for (int i = 0; i < 7; i++) assertNull(repeat.update(command, true, command));
            assertEquals(first, repeat.update(command, true, command));
            assertNull(repeat.update(command, true, command));
            assertNull(repeat.update(command, true, command));
            assertEquals(first, repeat.update(command, true, command));
            assertNull(repeat.update(command, false, command));
            assertNotEquals(first.pressId(), repeat.update(command, true, command).pressId());
        }
    }

    @Test
    public void reverserAndModifiedEmergencyActionsDoNotRepeat() {
        ControllerKeyRepeat repeat = new ControllerKeyRepeat();
        assertEquals(REVERSER_FORWARD, repeat.update(REVERSER_FORWARD, true, REVERSER_FORWARD).command());
        assertEquals(EMERGENCY_BRAKE, repeat.update(BRAKE_APPLY, true, EMERGENCY_BRAKE).command());
        assertEquals(AFB_TOGGLE, repeat.update(AFB_TOGGLE, true, AFB_TOGGLE).command());
        for (int i = 0; i < 30; i++) {
            assertNull(repeat.update(REVERSER_FORWARD, true, THROTTLE_FULL));
            assertNull(repeat.update(BRAKE_APPLY, true, BRAKE_APPLY));
            assertNull(repeat.update(AFB_TOGGLE, true, AFB_TOGGLE));
        }
    }

    @Test
    public void rejectionStopsOnlyTheMatchingPressAndWarnsOnce() {
        ControllerKeyRepeat repeat = new ControllerKeyRepeat();
        ControllerKeyRepeat.Action first = repeat.update(THROTTLE_UP, true, THROTTLE_UP);
        assertTrue(repeat.reject(first.pressId()));
        assertFalse(repeat.reject(first.pressId()));
        for (int i = 0; i < 15; i++) assertNull(repeat.update(THROTTLE_UP, true, THROTTLE_UP));
        repeat.update(THROTTLE_UP, false, THROTTLE_UP);
        ControllerKeyRepeat.Action second = repeat.update(THROTTLE_UP, true, THROTTLE_UP);
        assertFalse(repeat.reject(first.pressId()));
        for (int i = 0; i < 7; i++) assertNull(repeat.update(THROTTLE_UP, true, THROTTLE_UP));
        assertEquals(second, repeat.update(THROTTLE_UP, true, THROTTLE_UP));
        repeat.clear();
        assertNotEquals(second.pressId(), repeat.update(THROTTLE_UP, true, THROTTLE_UP).pressId());
    }

    @Test
    public void modifierChangesDoNotAlterAnAlreadyHeldAction() {
        ControllerKeyRepeat repeat = new ControllerKeyRepeat();
        ControllerKeyRepeat.Action action = repeat.update(BRAKE_APPLY, true, BRAKE_APPLY);
        for (int i = 0; i < 7; i++) assertNull(repeat.update(BRAKE_APPLY, true, EMERGENCY_BRAKE));
        assertEquals(action, repeat.update(BRAKE_APPLY, true, EMERGENCY_BRAKE));
    }

    @Test
    public void lateRejectionDoesNotBlockANewPressOrAnotherKey() {
        ControllerKeyRepeat repeat = new ControllerKeyRepeat();
        long oldPress = repeat.update(THROTTLE_UP, true, THROTTLE_UP).pressId();
        repeat.update(THROTTLE_UP, false, THROTTLE_UP);
        ControllerKeyRepeat.Action next = repeat.update(THROTTLE_UP, true, THROTTLE_UP);
        ControllerKeyRepeat.Action brake = repeat.update(BRAKE_APPLY, true, BRAKE_APPLY);
        assertTrue(repeat.reject(oldPress));
        for (int i = 0; i < 7; i++) {
            assertNull(repeat.update(THROTTLE_UP, true, THROTTLE_UP));
            assertNull(repeat.update(BRAKE_APPLY, true, BRAKE_APPLY));
        }
        assertEquals(next, repeat.update(THROTTLE_UP, true, THROTTLE_UP));
        assertEquals(brake, repeat.update(BRAKE_APPLY, true, BRAKE_APPLY));
    }
}
