package de.raphi.create_trainsim.physics;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class ConsistPhysics {
    private static final double GRAVITY = 9.80665;
    private final List<VehiclePhysics> vehicles;

    public ConsistPhysics(List<VehiclePhysics> vehicles) {
        this.vehicles = List.copyOf(vehicles);
        if (this.vehicles.isEmpty()) throw new IllegalArgumentException("A consist must contain a vehicle");
    }

    public double massTonnes() {
        return vehicles.stream().mapToDouble(VehiclePhysics::massTonnes).sum();
    }

    public double powerKw() {
        return vehicles.stream().filter(VehiclePhysics::powered).mapToDouble(VehiclePhysics::powerKw).sum();
    }

    public double specificPowerKwPerTonne() {
        return powerKw() / massTonnes();
    }

    public double startingEffortKn() {
        return vehicles.stream().filter(VehiclePhysics::powered)
            .mapToDouble(VehiclePhysics::startingEffortKn).sum();
    }

    public double tractionKn(double speedMetresPerSecond, double adhesionCoefficient) {
        return tractionKn(speedMetresPerSecond, adhesionCoefficient, 1);
    }

    public double tractionKn(double speedMetresPerSecond, double adhesionCoefficient, double throttle) {
        return vehicles.stream().mapToDouble(vehicle ->
            vehicle.availableTractionKn(speedMetresPerSecond, adhesionCoefficient, throttle)).sum();
    }

    public VehiclePhysics.Traction tractionWithSlip(double speedMetresPerSecond, double adhesionCoefficient,
            double throttle) {
        double force = 0;
        boolean slipping = false;
        for (VehiclePhysics vehicle : vehicles) {
            VehiclePhysics.Traction traction = vehicle.tractionWithSlip(speedMetresPerSecond, adhesionCoefficient, throttle);
            force += traction.forceKn();
            slipping |= traction.slipping();
        }
        return new VehiclePhysics.Traction(force, slipping);
    }

    public double tractionAcceleration(double speedMetresPerSecond, double adhesionCoefficient) {
        return tractionKn(speedMetresPerSecond, adhesionCoefficient) / massTonnes();
    }

    public double maximumGradientPermille(double speedMetresPerSecond, double adhesionCoefficient) {
        if (!Double.isFinite(speedMetresPerSecond) || speedMetresPerSecond < 0) {
            throw new IllegalArgumentException("Invalid speed");
        }
        double sine = tractionAcceleration(speedMetresPerSecond, adhesionCoefficient) / GRAVITY;
        if (sine >= 1) return Double.POSITIVE_INFINITY;
        return 1000 * sine / Math.sqrt(1 - sine * sine);
    }

    public double acceleration(double speedMetresPerSecond, double signedThrottle, double gradient,
            double adhesionCoefficient) {
        if (!Double.isFinite(signedThrottle) || Math.abs(signedThrottle) > 1
                || !Double.isFinite(gradient) || Math.abs(gradient) > 1) {
            throw new IllegalArgumentException("Invalid throttle or gradient");
        }
        return Math.signum(signedThrottle)
            * tractionKn(speedMetresPerSecond, adhesionCoefficient, Math.abs(signedThrottle)) / massTonnes()
            - GRAVITY * gradient;
    }

    public Map<VehiclePhysics.BrakeMode, Double> brakeWeightsTonnes() {
        Map<VehiclePhysics.BrakeMode, Double> result = new EnumMap<>(VehiclePhysics.BrakeMode.class);
        for (VehiclePhysics.BrakeMode mode : VehiclePhysics.BrakeMode.values()) {
            result.put(mode, vehicles.stream().mapToDouble(vehicle ->
                vehicle.brakeWeightsTonnes().getOrDefault(mode, 0.0)).sum());
        }
        return Map.copyOf(result);
    }

    public double brakePercentage(VehiclePhysics.BrakeMode mode) {
        return 100 * brakeWeightsTonnes().get(mode) / massTonnes();
    }
}
