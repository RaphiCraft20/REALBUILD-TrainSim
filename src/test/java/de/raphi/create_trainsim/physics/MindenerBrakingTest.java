package de.raphi.create_trainsim.physics;

import de.raphi.create_trainsim.controller.TrainControllerState;
import org.junit.Test;
import static de.raphi.create_trainsim.physics.VehiclePhysics.BrakeEquipment.*;
import static de.raphi.create_trainsim.physics.VehiclePhysics.BrakeMode.*;
import static org.junit.Assert.*;

public class MindenerBrakingTest {
    @Test
    public void publishedTableValuesAndPercentageDetermineDistance() {
        double p = 3.85 * 100 * 100 / (6.1 * 1.0 * (1 + 1.10 * 100 / 10));
        assertEquals(p, MindenerBraking.distance(100, 100, 24, P, DISC).orElseThrow(), 1e-9);
        double g = 3.85 * 90 * 90 / (5.1 * 1.0 * Math.sqrt(1.06 * 80 - 5));
        assertEquals(g, MindenerBraking.distance(90, 80, 60, G, DISC).orElseThrow(), 1e-9);
        assertEquals(Math.pow(100 / 3.6, 2) / (2 * p),
            MindenerBraking.averageDeceleration(100, 100, 24, P, DISC).orElseThrow(), 1e-12);
        assertEquals(3.85 * 10000 / (6.1 * 11),
            MindenerBraking.distance(100, 100, 4, P, DISC, true).orElseThrow(), 1e-9);
        assertNotEquals(MindenerBraking.distance(80, 100, 24, P, BLOCK_SINGLE).orElseThrow(),
            MindenerBraking.distance(80, 100, 24, P, DISC).orElseThrow(), 1e-9);
    }

    @Test
    public void rejectsUnvalidatedSpeedsPercentagesAndAxleCounts() {
        assertTrue(MindenerBraking.distance(29.9, 100, 24, P, DISC).isEmpty());
        assertTrue(MindenerBraking.distance(160.1, 100, 24, R, DISC).isEmpty());
        assertTrue(MindenerBraking.distance(90.1, 80, 24, G, DISC).isEmpty());
        assertTrue(MindenerBraking.distance(10, 19, 24, G, DISC).isEmpty());
        assertTrue(MindenerBraking.distance(80, 49, 24, P, DISC).isEmpty());
        assertTrue(MindenerBraking.distance(80, 100, 101, P, DISC).isEmpty());
        assertTrue(MindenerBraking.distance(150, 100, 24, P, BLOCK_SINGLE).isEmpty());
    }

    @Test
    public void compensatesApplicationRampForWholeStopDistance() {
        for (double duration : new double[] {4, 25}) {
            for (double distance : new double[] {100, 800}) {
                double peak = BrakeDynamics.fullDeceleration(20, distance, duration);
                assertEquals(distance, BrakeDynamics.stoppingDistance(20, peak, duration), 1e-8);
            }
        }
    }

    @Test
    public void simulatedFullApplicationApproximatesTheReferenceStoppingDistance() {
        for (VehiclePhysics.BrakeMode mode : new VehiclePhysics.BrakeMode[] { G, P, R }) {
            double distance = MindenerBraking.distance(80, 80, 40, mode, DISC).orElseThrow();
            double speed = 80 / 3.6;
            double peak = BrakeDynamics.fullDeceleration(speed, distance, BrakeDynamics.applicationSeconds(mode));
            TrainControllerState controller = new TrainControllerState();
            TrainControllerState.Command command = switch (mode) {
                case G -> TrainControllerState.Command.BRAKE_POSITION_G;
                case P -> TrainControllerState.Command.BRAKE_POSITION_P;
                case R -> TrainControllerState.Command.BRAKE_POSITION_R;
            };
            controller.apply(command, true, false);
            controller.apply(TrainControllerState.Command.EMERGENCY_BRAKE, true, false);
            double travelled = 0;
            for (int i = 0; i < 10000 && speed > 0; i++) {
                controller.tickBrakePressure(speed / 20);
                double next = Math.max(0, speed - peak * controller.brakePressure() / 20);
                travelled += (speed + next) / 40;
                speed = next;
            }
            assertEquals(0, speed, 0);
            assertEquals(distance, travelled, distance * .01);
            assertEquals(80, controller.brakeStartSpeed(), 1e-9);
        }
    }
}
