package de.raphi.create_trainsim.physics;

import java.util.OptionalDouble;

/**
 * Level-track Mindener stopping distances. Speed is in km/h, distance in metres.
 * The coefficient rows are from Knorr-Bremse-Handbuch (1976), pp. 90-91.
 */
public final class MindenerBraking {
    private static final double[] G = { .41, .61, .75, .85, .92, .97, 1, 1, 1 };
    private static final double[] DISC = { .45, .64, .76, .84, .90, .94, .96, .99, 1, 1, 1, 1, .99, .98, .97, .96 };
    private static final double[] P_SINGLE = { .75, 1.04, 1.17, 1.23, 1.25, 1.24, 1.21, 1.17, 1.13, 1.09, 1.04, 1, .96, .92 };
    private static final double[] P_DOUBLE = { .5, .73, .87, .97, 1.02, 1.05, 1.06, 1.05, 1.04, 1.03, 1.02, 1, .98, .96 };
    private static final double[] R_SINGLE = { .63, .87, 1, 1.09, 1.14, 1.15, 1.15, 1.14, 1.11, 1.08, 1.04, 1, .96, .92 };
    private static final double[] R_DOUBLE = { .4, .6, .69, .74, .76, .77, .92, .96, .98, 1, 1, 1, .99, .98, .96, .93 };

    private MindenerBraking() {
    }

    public static OptionalDouble distance(double kmh, double brakePercentage, int axles,
            VehiclePhysics.BrakeMode mode, VehiclePhysics.BrakeEquipment equipment) {
        return distance(kmh, brakePercentage, axles, mode, equipment, false);
    }

    public static OptionalDouble distance(double kmh, double brakePercentage, int axles,
            VehiclePhysics.BrakeMode mode, VehiclePhysics.BrakeEquipment equipment, boolean singlePoweredVehicle) {
        if (!Double.isFinite(kmh) || !Double.isFinite(brakePercentage) || mode == null || equipment == null) {
            throw new IllegalArgumentException("Invalid braking parameters");
        }
        boolean goods = mode == VehiclePhysics.BrakeMode.G;
        if (kmh < (goods ? 10 : 30) || kmh > (goods ? 90 : 160)
                || brakePercentage < (goods ? 20 : 50) || brakePercentage > (goods ? 100 : 250)
                || axles < 1 || axles > (goods ? 150 : 100)) return OptionalDouble.empty();
        double[] row = goods ? G : switch (equipment) {
            case DISC -> DISC;
            case BLOCK_SINGLE -> mode == VehiclePhysics.BrakeMode.P ? P_SINGLE : R_SINGLE;
            case BLOCK_DOUBLE -> mode == VehiclePhysics.BrakeMode.P ? P_DOUBLE : R_DOUBLE;
        };
        if (kmh > row.length * 10) return OptionalDouble.empty();
        int lower = (int) Math.floor(kmh / 10) - 1;
        double fraction = kmh / 10 - (lower + 1);
        double psi = lower + 1 < row.length ? row[lower] + fraction * (row[lower + 1] - row[lower]) : row[lower];
        double correction = goods
            ? axles <= 40 ? 1.12 : axles <= 80 ? 1.06 : axles <= 100 ? 1 : axles <= 120 ? .95 : .90
            : axles <= 24 ? 1.10 : axles <= 48 ? 1.05 : axles <= 60 ? 1 : axles <= 80 ? .97 : .92;
        double corrected = (singlePoweredVehicle ? 1 : correction) * brakePercentage;
        double denominator = goods ? 5.1 * psi * Math.sqrt(corrected - 5)
            : 6.1 * psi * (1 + corrected / 10);
        return OptionalDouble.of(3.85 * kmh * kmh / denominator);
    }

    public static OptionalDouble averageDeceleration(double kmh, double brakePercentage, int axles,
            VehiclePhysics.BrakeMode mode, VehiclePhysics.BrakeEquipment equipment) {
        OptionalDouble distance = distance(kmh, brakePercentage, axles, mode, equipment);
        if (distance.isEmpty()) return OptionalDouble.empty();
        double metresPerSecond = kmh / 3.6;
        return OptionalDouble.of(metresPerSecond * metresPerSecond / (2 * distance.getAsDouble()));
    }
}
