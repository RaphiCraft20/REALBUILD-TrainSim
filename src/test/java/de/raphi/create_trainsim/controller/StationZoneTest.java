package de.raphi.create_trainsim.controller;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.UUID;
import org.junit.Test;

public class StationZoneTest {
    private final UUID train = UUID.randomUUID();
    private final UUID station = UUID.randomUUID();
    private final StationStop stop = new StationStop();

    private boolean arrived(int tick, double speed, double remaining) {
        return stop.observe(train, tick, speed) && stop.confirm(station, remaining, StationZone.DEFAULT);
    }

    @Test
    public void requiresAnActualStopAndOnlyArrivesOnce() {
        assertFalse(arrived(1, 0, 5));
        assertFalse(arrived(2, 0.1, 4));
        assertFalse(arrived(3, 0.000001, 3));
        assertFalse(arrived(4, 0, 3));
        assertFalse(arrived(4, 0, 3));
        assertTrue(arrived(5, 0, 3));
        assertFalse(arrived(6, 0, 3));
    }

    @Test
    public void passingThroughOrReversingDoesNotCount() {
        assertFalse(arrived(1, 1, 1));
        assertFalse(arrived(2, 0, 0));
        assertFalse(arrived(3, -0.1, 0));
        assertFalse(arrived(4, -1, -2));
        assertFalse(arrived(5, 0, -2.1));
        assertFalse(arrived(6, 0, -2.1));
    }

    @Test
    public void changingPositionOrInterruptingControlInvalidatesConfirmation() {
        assertFalse(arrived(1, -1, 5));
        assertFalse(arrived(2, 0, 4));
        assertFalse(arrived(3, 0, 3.9));
        assertFalse(arrived(5, 0, 3.9));
        assertFalse(arrived(6, 0, 3.9));
    }

    @Test
    public void includesBothBoundariesButNotTheNextTrackPosition() {
        StationZone zone = new StationZone(32, 1);
        assertTrue(zone.contains(32));
        assertTrue(zone.contains(0));
        assertTrue(zone.contains(-1));
        assertFalse(zone.contains(32.001));
        assertFalse(zone.contains(-1.001));
    }

    @Test
    public void limitsDriverSettingsAndKeepsTheApproachLonger() {
        StationZone oversized = new StationZone(255, 255);
        assertTrue(oversized.contains(100));
        assertTrue(oversized.contains(-2));
        assertFalse(oversized.contains(100.01));
        assertFalse(oversized.contains(-2.01));
        assertTrue(new StationZone(1, 2).contains(3));
        assertFalse(new StationZone(1, 0).contains(-0.01));
    }
}
