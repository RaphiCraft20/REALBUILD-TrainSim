package de.raphi.create_trainsim.controller;

public record StationZone(int behind, int front) {
    public static final int MAX_BEHIND = 100;
    public static final int MAX_FRONT = 2;
    public static final StationZone DEFAULT = new StationZone(20, 2);

    public StationZone {
        front = Math.max(0, Math.min(front, MAX_FRONT));
        behind = Math.max(front + 1, Math.min(behind, MAX_BEHIND));
    }

    // Positive distance is track remaining before the marker.
    public boolean contains(double remaining) {
        return remaining >= -front && remaining <= behind;
    }
}
