package de.raphi.create_trainsim.physics;

public final class BrakeDynamics {
    private BrakeDynamics() {
    }

    public static double applicationSeconds(VehiclePhysics.BrakeMode mode) {
        return mode == VehiclePhysics.BrakeMode.G ? 25 : 4;
    }

    public static double releaseSeconds(VehiclePhysics.BrakeMode mode) {
        return mode == VehiclePhysics.BrakeMode.G ? 52 : 15;
    }

    public static double fullDeceleration(double speed, double distance, double applicationSeconds) {
        if (!(speed > 0) || !(distance > 0) || !(applicationSeconds > 0)
                || !Double.isFinite(speed) || !Double.isFinite(distance) || !Double.isFinite(applicationSeconds)) {
            throw new IllegalArgumentException("Invalid braking dynamics");
        }
        double low = 0;
        double high = speed * speed / (2 * distance);
        while (stoppingDistance(speed, high, applicationSeconds) > distance) high *= 2;
        for (int i = 0; i < 80; i++) {
            double middle = (low + high) / 2;
            if (stoppingDistance(speed, middle, applicationSeconds) > distance) low = middle;
            else high = middle;
        }
        return high;
    }

    static double stoppingDistance(double speed, double fullDeceleration, double applicationSeconds) {
        double rampTime = Math.sqrt(2 * speed * applicationSeconds / fullDeceleration);
        if (rampTime <= applicationSeconds) return 2 * speed * rampTime / 3;
        double remaining = speed - fullDeceleration * applicationSeconds / 2;
        return speed * applicationSeconds - fullDeceleration * applicationSeconds * applicationSeconds / 6
            + remaining * remaining / (2 * fullDeceleration);
    }
}
