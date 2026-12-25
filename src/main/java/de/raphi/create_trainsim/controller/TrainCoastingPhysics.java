package de.raphi.create_trainsim.controller;

import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.graph.TrackEdge;
import java.util.OptionalDouble;
import java.util.function.Consumer;

public final class TrainCoastingPhysics {
    private static final double ROLLING_RESISTANCE = 0.1;
    private static final double TICKS_PER_SECOND_SQUARED = 400.0;

    private TrainCoastingPhysics() {
    }

    public static OptionalDouble gradient(Train train) {
        SlopeSamples samples = new SlopeSamples();
        train.forEachTravellingPoint(samples);
        return samples.average();
    }

    public static double coast(double speed, double gradient, double uphillEffect, double downhillEffect) {
        return applyForces(speed, gradient, uphillEffect, downhillEffect, ROLLING_RESISTANCE, speed);
    }

    public static double applyPoweredGradient(double speed, double gradient, double uphillEffect, double downhillEffect) {
        return applyPoweredGradient(speed, gradient, uphillEffect, downhillEffect, speed);
    }

    public static double applyPoweredGradient(double speed, double gradient, double uphillEffect,
            double downhillEffect, double targetSpeed) {
        return applyForces(speed, gradient, uphillEffect, downhillEffect, 0, targetSpeed);
    }

    public static double applyBrakedGradient(double speed, double gradient, double uphillEffect,
            double downhillEffect, double brakeDeceleration) {
        double gravity = -gradient * downhillEffect;
        if (speed == 0 && Math.abs(gravity) <= brakeDeceleration) return 0;
        return applyForces(speed, gradient, uphillEffect, downhillEffect, 0, speed);
    }

    public static double brake(double speed, double deceleration) {
        double change = deceleration / TICKS_PER_SECOND_SQUARED;
        return Math.copySign(Math.max(0, Math.abs(speed) - change), speed);
    }

    private static double applyForces(double speed, double gradient, double uphillEffect,
            double downhillEffect, double rollingResistance, double referenceSpeed) {
        double gradientEffect = referenceSpeed * gradient > 0 ? uphillEffect : downhillEffect;
        double gravity = -gradientEffect * gradient;
        if (speed == 0) return gravity / TICKS_PER_SECOND_SQUARED;

        double afterGravity = speed + gravity / TICKS_PER_SECOND_SQUARED;
        if (Math.signum(afterGravity) != Math.signum(speed)) return afterGravity;

        double next = afterGravity - Math.signum(speed) * rollingResistance / TICKS_PER_SECOND_SQUARED;
        if (Math.signum(next) == Math.signum(speed)) return next;
        // A shallow descent can slow a train to a crawl, but must not pin it or make it jitter.
        if (speed * gradient < 0 && gravity != 0) return gravity / TICKS_PER_SECOND_SQUARED;
        return 0;
    }

    static final class SlopeSamples implements Consumer<TravellingPoint> {
        private double total;
        private int count;

        @Override
        public void accept(TravellingPoint point) {
            TrackEdge edge = point.edge;
            if (edge == null || edge.isInterDimensional() || edge.getLength() <= 0) return;
            double slope = edge.getDirectionAt(point.position).y;
            if (!Double.isFinite(slope)) return;
            total += slope;
            count++;
        }

        OptionalDouble average() {
            return count == 0 ? OptionalDouble.empty() : OptionalDouble.of(total / count);
        }
    }
}
