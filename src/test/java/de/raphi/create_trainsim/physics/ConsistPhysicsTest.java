package de.raphi.create_trainsim.physics;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

import static de.raphi.create_trainsim.physics.VehiclePhysics.BrakeMode.*;
import static org.junit.Assert.*;

public class ConsistPhysicsTest {
    @Test
    public void aggregatesPoweredAndUnpoweredVehicles() {
        VehiclePhysics engine = new VehiclePhysics(true, 80, 4000, 300, 20, Set.of(1, 2, 3, 4),
            Map.of(G, 60.0, P, 90.0));
        VehiclePhysics wagon = new VehiclePhysics(false, 40, 1000, 50, 0, Set.of(),
            Map.of(G, 30.0, R, 50.0));
        ConsistPhysics train = new ConsistPhysics(List.of(engine, wagon));
        assertEquals(120, train.massTonnes(), 0);
        assertEquals(4000, train.powerKw(), 0);
        assertEquals(4000.0 / 120, train.specificPowerKwPerTonne(), 1e-10);
        assertEquals(300, train.startingEffortKn(), 0);
        assertEquals(90, train.brakeWeightsTonnes().get(G), 0);
        assertEquals(75, train.brakePercentage(G), 0);
        assertEquals(75, train.brakePercentage(P), 0);
        assertEquals(100.0 * 50 / 120, train.brakePercentage(R), 1e-10);
    }

    @Test
    public void limitsEachPoweredVehicleByEffortPowerAndAdhesion() {
        VehiclePhysics a = new VehiclePhysics(true, 80, 4000, 300, 20, Set.of(1, 2, 3, 4), Map.of());
        VehiclePhysics b = new VehiclePhysics(true, 40, 1000, 100, 10, Set.of(1, 2), Map.of());
        ConsistPhysics train = new ConsistPhysics(List.of(a, b));
        assertEquals(100 * 9.80665 * 0.25, train.tractionKn(0, 0.25), 1e-9);
        assertEquals(200 + 50, train.tractionKn(20, 1), 1e-9);
        assertEquals(250.0 / 120, train.tractionAcceleration(-20, 1), 1e-9);
    }

    @Test
    public void zeroPowerAndUndrivenVehiclesHaveNoTraction() {
        VehiclePhysics noPower = new VehiclePhysics(true, 40, 0, 100, 20, Set.of(1, 2), Map.of());
        VehiclePhysics noAxles = new VehiclePhysics(true, 40, 1000, 100, 0, Set.of(), Map.of());
        ConsistPhysics train = new ConsistPhysics(List.of(noPower, noAxles));
        assertEquals(0, train.tractionKn(0, 0.25), 0);
        assertEquals(0, train.tractionKn(10, 0.25), 0);
    }

    @Test
    public void throttleLimitsEffortBeforeAdhesionIsApplied() {
        VehiclePhysics engine = new VehiclePhysics(true, 80, 4000, 1000, 20, Set.of(1, 2, 3, 4), Map.of());
        ConsistPhysics train = new ConsistPhysics(List.of(engine));
        assertEquals(80 * 9.80665 * 0.25, train.tractionKn(0, 0.25, 0.5), 1e-9);
        assertEquals(100, train.tractionKn(20, 1, 0.5), 1e-9);
    }

    @Test
    public void excessiveRequestedForceSlipsAndReducingThrottleRestoresGrip() {
        VehiclePhysics engine = new VehiclePhysics(true, 40, 12000, 1000, 20, Set.of(1, 2), Map.of());
        double adhesionLimit = 40 * 9.80665 * 0.25;
        VehiclePhysics.Traction slipping = engine.tractionWithSlip(0, 0.25, 0.2);
        assertTrue(slipping.slipping());
        assertEquals(adhesionLimit * 0.75, slipping.forceKn(), 1e-9);
        VehiclePhysics.Traction recovered = engine.tractionWithSlip(0, 0.25, 0.09);
        assertFalse(recovered.slipping());
        assertEquals(90, recovered.forceKn(), 1e-9);
        assertEquals(adhesionLimit, engine.availableTractionKn(0, 0.25, 0.2), 1e-9);
    }

    @Test
    public void adhesionBoundaryAndReverseSpeedBehaveLikeForwardTraction() {
        double adhesionLimit = 40 * 9.80665 * 0.25;
        VehiclePhysics engine = new VehiclePhysics(true, 40, 12000, adhesionLimit, 20, Set.of(1, 2), Map.of());
        VehiclePhysics.Traction boundary = engine.tractionWithSlip(0, 0.25, 1);
        assertFalse(boundary.slipping());
        assertEquals(adhesionLimit, boundary.forceKn(), 1e-9);
        assertEquals(engine.tractionWithSlip(200, 0.25, 1), engine.tractionWithSlip(-200, 0.25, 1));
    }

    @Test
    public void slipIsEvaluatedPerVehicleAndRespectsPowerLimit() {
        VehiclePhysics powerful = new VehiclePhysics(true, 40, 12000, 1000, 20, Set.of(1, 2), Map.of());
        VehiclePhysics modest = new VehiclePhysics(true, 40, 1000, 80, 20, Set.of(1, 2), Map.of());
        VehiclePhysics wagon = new VehiclePhysics(false, 40, 1000, 1000, 0, Set.of(), Map.of());
        ConsistPhysics consist = new ConsistPhysics(List.of(powerful, modest, wagon));
        VehiclePhysics.Traction slipping = consist.tractionWithSlip(0, 0.25, 0.2);
        assertTrue(slipping.slipping());
        assertEquals(40 * 9.80665 * 0.25 * 0.75 + 16, slipping.forceKn(), 1e-9);
        VehiclePhysics.Traction atSpeed = consist.tractionWithSlip(200, 0.25, 0.2);
        assertFalse(atSpeed.slipping());
        assertEquals(13, atSpeed.forceKn(), 1e-9);
    }

    @Test
    public void noPoweredAxlesOrZeroThrottleCannotSlip() {
        VehiclePhysics unpowered = new VehiclePhysics(false, 40, 1000, 1000, 20, Set.of(1, 2), Map.of());
        VehiclePhysics noAxles = new VehiclePhysics(true, 40, 1000, 1000, 0, Set.of(), Map.of());
        VehiclePhysics noPower = new VehiclePhysics(true, 40, 0, 1000, 20, Set.of(1, 2), Map.of());
        VehiclePhysics driven = new VehiclePhysics(true, 40, 1000, 1000, 20, Set.of(1, 2), Map.of());
        assertFalse(unpowered.tractionWithSlip(0, 0.25, 1).slipping());
        assertFalse(noAxles.tractionWithSlip(0, 0.25, 1).slipping());
        assertFalse(noPower.tractionWithSlip(0, 0.25, 1).slipping());
        assertFalse(driven.tractionWithSlip(0, 0.25, 0).slipping());
    }

    @Test
    public void gradientAndThrottleActInTrackCoordinates() {
        VehiclePhysics engine = new VehiclePhysics(true, 100, 1000, 100, 25, Set.of(1, 2, 3, 4), Map.of());
        ConsistPhysics train = new ConsistPhysics(List.of(engine));
        assertEquals(0.5 - 9.80665 * 0.02, train.acceleration(0, 0.5, 0.02, 1), 1e-9);
        assertEquals(-0.5 - 9.80665 * 0.02, train.acceleration(0, -0.5, 0.02, 1), 1e-9);
        assertEquals(-9.80665 * 0.02, train.acceleration(0, 0, 0.02, 1), 1e-9);
    }

    @Test
    public void maximumGradientAccountsForStartingEffortPowerAndTrainMass() {
        VehiclePhysics engine = new VehiclePhysics(true, 100, 1000, 100, 25, Set.of(1, 2, 3, 4), Map.of());
        VehiclePhysics wagon = new VehiclePhysics(false, 100, 0, 0, 0, Set.of(), Map.of());
        ConsistPhysics engineOnly = new ConsistPhysics(List.of(engine));
        ConsistPhysics loaded = new ConsistPhysics(List.of(engine, wagon));
        assertEquals(102.505953, engineOnly.maximumGradientPermille(0, 1), 1e-5);
        assertEquals(51.052210, engineOnly.maximumGradientPermille(20, 1), 1e-5);
        assertEquals(25.501193, loaded.maximumGradientPermille(20, 1), 1e-5);
    }

    @Test
    public void maximumGradientRespectsAdhesionAndZeroTraction() {
        VehiclePhysics engine = new VehiclePhysics(true, 100, 4000, 500, 25, Set.of(1, 2, 3, 4), Map.of());
        VehiclePhysics wagon = new VehiclePhysics(false, 100, 0, 0, 0, Set.of(), Map.of());
        assertEquals(100.503782, new ConsistPhysics(List.of(engine)).maximumGradientPermille(0, 0.1), 1e-5);
        assertEquals(0, new ConsistPhysics(List.of(wagon)).maximumGradientPermille(0, 0.25), 0);
    }

    @Test
    public void maximumGradientRejectsInvalidSpeeds() {
        ConsistPhysics train = new ConsistPhysics(List.of(
            new VehiclePhysics(false, 100, 0, 0, 0, Set.of(), Map.of())));
        assertThrows(IllegalArgumentException.class, () -> train.maximumGradientPermille(-1, 0.25));
        assertThrows(IllegalArgumentException.class, () -> train.maximumGradientPermille(Double.NaN, 0.25));
        assertThrows(IllegalArgumentException.class,
            () -> train.maximumGradientPermille(Double.POSITIVE_INFINITY, 0.25));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsDrivenLoadGreaterThanVehicleMass() {
        new VehiclePhysics(true, 30, 1000, 100, 20, Set.of(1, 2), Map.of());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidBrakeWeight() {
        new VehiclePhysics(false, 30, 0, 0, 0, Set.of(), Map.of(P, Double.NaN));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNearZeroMass() {
        new VehiclePhysics(false, Double.MIN_VALUE, 0, 0, 0, Set.of(), Map.of());
    }
}
