package de.raphi.create_trainsim.controller;

import java.util.UUID;

final class StationStop {
    private UUID train;
    private UUID station;
    private int lastTick;
    private double remaining;

    void reset() {
        train = null;
        station = null;
    }

    boolean observe(UUID id, int tick, double speed) {
        if (speed != 0) {
            train = id;
            station = null;
            lastTick = tick;
            return false;
        }
        if (!id.equals(train) || tick - lastTick > 1) {
            reset();
            return false;
        }
        if (tick == lastTick) return false;
        lastTick = tick;
        return true;
    }

    boolean confirm(UUID marker, double distance, StationZone zone) {
        if (!zone.contains(distance)) {
            reset();
            return false;
        }
        // A reversal can hit zero for one tick. Require the same axle position on the next tick.
        if (marker.equals(station) && remaining == distance) {
            reset();
            return true;
        }
        station = marker;
        remaining = distance;
        return false;
    }
}
