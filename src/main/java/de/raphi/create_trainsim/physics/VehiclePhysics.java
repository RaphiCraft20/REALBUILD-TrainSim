package de.raphi.create_trainsim.physics;

import java.util.Map;
import java.util.Set;

/**
 * Physical properties of one vehicle. Axle load is specified per driven axle.
 */
public record VehiclePhysics(boolean powered, double massTonnes, double powerKw,
        double startingEffortKn, double drivenAxleLoadTonnes, Set<Integer> drivenAxles,
        Map<BrakeMode, Double> brakeWeightsTonnes, BrakeEquipment brakeEquipment) {
    public enum BrakeMode { G, P, R }
    public enum BrakeEquipment { DISC, BLOCK_SINGLE, BLOCK_DOUBLE }
    public static final int MAX_AXLE_NUMBER = 256;
    public static final double MIN_MASS_TONNES = 0.001;
    public static final double MAX_VALUE = 1_000_000;
    private static final double SLIDING_ADHESION_FACTOR = 0.75;

    public record Traction(double forceKn, boolean slipping) {
    }

    public VehiclePhysics {
        requireNonNegative(massTonnes);
        requireNonNegative(powerKw);
        requireNonNegative(startingEffortKn);
        requireNonNegative(drivenAxleLoadTonnes);
        if (massTonnes < MIN_MASS_TONNES || drivenAxles == null || brakeWeightsTonnes == null
                || brakeEquipment == null) {
            throw new IllegalArgumentException("Invalid vehicle physics");
        }
        drivenAxles = Set.copyOf(drivenAxles);
        brakeWeightsTonnes = Map.copyOf(brakeWeightsTonnes);
        if (drivenAxles.stream().anyMatch(axle -> axle < 1 || axle > MAX_AXLE_NUMBER)
                || drivenAxleLoadTonnes * drivenAxles.size() > massTonnes) {
            throw new IllegalArgumentException("Invalid driven axles or axle load");
        }
        brakeWeightsTonnes.values().forEach(VehiclePhysics::requireNonNegative);
    }

    public VehiclePhysics(boolean powered, double massTonnes, double powerKw, double startingEffortKn,
            double drivenAxleLoadTonnes, Set<Integer> drivenAxles, Map<BrakeMode, Double> brakeWeightsTonnes) {
        this(powered, massTonnes, powerKw, startingEffortKn, drivenAxleLoadTonnes, drivenAxles,
            brakeWeightsTonnes, BrakeEquipment.DISC);
    }

    private static void requireNonNegative(double value) {
        if (!Double.isFinite(value) || value < 0 || value > MAX_VALUE) {
            throw new IllegalArgumentException("Physics values must be finite and non-negative");
        }
    }

    public double availableTractionKn(double speedMetresPerSecond, double adhesionCoefficient) {
        return availableTractionKn(speedMetresPerSecond, adhesionCoefficient, 1);
    }

    public double availableTractionKn(double speedMetresPerSecond, double adhesionCoefficient, double throttle) {
        double requested = requestedTractionKn(speedMetresPerSecond, adhesionCoefficient, throttle);
        return Math.min(requested, adhesionLimitKn(adhesionCoefficient));
    }

    public Traction tractionWithSlip(double speedMetresPerSecond, double adhesionCoefficient, double throttle) {
        double requested = requestedTractionKn(speedMetresPerSecond, adhesionCoefficient, throttle);
        double adhesionLimit = adhesionLimitKn(adhesionCoefficient);
        boolean slipping = requested > 0 && requested > adhesionLimit;
        return new Traction(Math.min(requested,
            slipping ? adhesionLimit * SLIDING_ADHESION_FACTOR : adhesionLimit), slipping);
    }

    private double requestedTractionKn(double speedMetresPerSecond, double adhesionCoefficient, double throttle) {
        if (!Double.isFinite(speedMetresPerSecond) || !Double.isFinite(adhesionCoefficient)
                || adhesionCoefficient < 0 || !Double.isFinite(throttle) || throttle < 0 || throttle > 1) {
            throw new IllegalArgumentException("Invalid speed, throttle or adhesion coefficient");
        }
        if (!powered || powerKw == 0 || drivenAxles.isEmpty() || throttle == 0) return 0;
        double speed = Math.abs(speedMetresPerSecond);
        double powerLimit = speed == 0 ? Double.POSITIVE_INFINITY : powerKw * throttle / speed;
        return Math.min(startingEffortKn * throttle, powerLimit);
    }

    private double adhesionLimitKn(double adhesionCoefficient) {
        return drivenAxleLoadTonnes * drivenAxles.size() * 9.80665 * adhesionCoefficient;
    }
}
