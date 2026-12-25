package de.raphi.create_trainsim.spawning;

import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public class FrontAnchoredTrainTest {
    @Test
    public void anchorsFrontAndPreservesAsymmetricBogeysAndCarriageGap() {
        // Rear vehicle: 2-block wheels, 6 between bogeys. Front vehicle: 4-block wheels, 8 between.
        List<Double> distances = FrontAnchoredTrain.frontDistances(List.of(0d, 2d, 6d, 2d, 3d, 4d, 8d, 4d));
        double position = 100;
        double[] positions = new double[distances.size()];
        for (int i = 0; i < distances.size(); i++) {
            position += distances.get(i);
            positions[i] = position;
        }
        assertArrayEquals(new double[] { 100, 96, 88, 84, 81, 79, 73, 71 }, positions, 0.00001);
    }

    @Test
    public void singleBogeyStillStartsAtFrontRatherThanRear() {
        assertEquals(List.of(0d, -2d), FrontAnchoredTrain.frontDistances(List.of(0d, 2d)));
    }
}
