package de.raphi.create_trainsim.physics;

import java.util.Set;
import net.minecraft.world.biome.Biome;

public final class RailAdhesion {
    public static final double DRY = 0.25;
    public static final double RAIN = 0.08;
    public static final double SNOW = 0.05;
    public static final double GRAVITY = 9.80665;

    private RailAdhesion() {
    }

    public static double forWeather(boolean raining, boolean exposed, Biome.Precipitation precipitation,
            double dryAdhesion, int rainGripLossPercent, int snowGripLossPercent) {
        if (!raining || !exposed) return dryAdhesion;
        return switch (precipitation) {
            case RAIN -> dryAdhesion * (1 - rainGripLossPercent / 100.0);
            case SNOW -> dryAdhesion * (1 - snowGripLossPercent / 100.0);
            case NONE -> dryAdhesion;
        };
    }

    public record Profile(double first, double second) {
        public double driven(Set<Integer> axles, int firstCount, int secondCount, boolean twoBogeys) {
            if (!twoBogeys) return first;
            if (firstCount <= 0 || secondCount <= 0) return Math.min(first, second);
            int firstDriven = 0;
            int secondDriven = 0;
            for (int axle : axles) {
                if (axle <= firstCount) firstDriven++;
                else if (axle <= firstCount + secondCount) secondDriven++;
                else return Math.min(first, second);
            }
            int count = firstDriven + secondDriven;
            return count == 0 ? Math.min(first, second)
                : (firstDriven * first + secondDriven * second) / count;
        }

        public double braking(int firstCount, int secondCount, boolean twoBogeys) {
            if (!twoBogeys) return first;
            if (firstCount <= 0 || secondCount <= 0) return (first + second) / 2;
            return (firstCount * first + secondCount * second) / (firstCount + secondCount);
        }
    }

    public static double braking(double requestedDeceleration, double coefficient) {
        return Math.min(requestedDeceleration, coefficient * GRAVITY);
    }
}
