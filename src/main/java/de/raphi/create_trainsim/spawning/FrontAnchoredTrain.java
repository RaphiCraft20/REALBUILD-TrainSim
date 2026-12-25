package de.raphi.create_trainsim.spawning;

import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TrainRelocator;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public final class FrontAnchoredTrain extends Train {
    private boolean reverseProbe;
    private boolean reverseAssignment;

    public FrontAnchoredTrain(UUID owner, List<Carriage> carriages, List<Integer> spacing, boolean doubleEnded) {
        super(UUID.randomUUID(), owner, null, carriages, spacing, doubleEnded);
    }

    public boolean place(World world, BlockPos pos, BezierTrackPointLocation bezier, boolean direction,
            Vec3d look, boolean simulate) {
        reverseProbe = true;
        reverseAssignment = !simulate;
        try {
            // Face the player so the rest of the consist extends away from the selected front.
            return TrainRelocator.relocate(this, world, pos, bezier, bezier != null && !direction,
                look.negate(), simulate);
        } finally {
            reverseProbe = false;
            reverseAssignment = false;
        }
    }

    @Override
    public void forEachTravellingPointBackwards(BiConsumer<TravellingPoint, Double> callback) {
        if (!reverseProbe) {
            super.forEachTravellingPointBackwards(callback);
            return;
        }
        reverseProbe = false;
        List<Double> distances = new ArrayList<>();
        super.forEachTravellingPointBackwards((point, distance) -> distances.add(distance));
        List<TravellingPoint> points = new ArrayList<>();
        super.forEachTravellingPoint(points::add);
        // Create normally probes from rear to front, then assigns the recorded positions in reverse.
        // Probe backwards from the front instead, retaining each point's forward edge orientation.
        List<Double> frontDistances = frontDistances(distances);
        for (int i = 0; i < points.size(); i++) {
            callback.accept(points.get(i), frontDistances.get(i));
        }
    }

    static List<Double> frontDistances(List<Double> rearDistances) {
        List<Double> result = new ArrayList<>();
        for (int i = 0; i < rearDistances.size(); i++) {
            result.add(i == 0 ? 0 : -rearDistances.get(rearDistances.size() - i));
        }
        return result;
    }

    @Override
    public void forEachTravellingPoint(Consumer<TravellingPoint> callback) {
        if (!reverseAssignment) {
            super.forEachTravellingPoint(callback);
            return;
        }
        reverseAssignment = false;
        List<TravellingPoint> points = new ArrayList<>();
        super.forEachTravellingPoint(points::add);
        Collections.reverse(points);
        points.forEach(callback);
    }
}
