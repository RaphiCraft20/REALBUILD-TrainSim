package de.raphi.create_trainsim.physics;

import java.util.Set;

public final class BogeyAxleLayout {
    private BogeyAxleLayout() {
    }

    public static int axleCount(String namespace, String style, String group, boolean large) {
        if ("create".equals(namespace) && "standard".equals(style)) return large ? 1 : 2;
        if (!"railways".equals(namespace)) return 0;
        switch (group) {
            case "singleaxles": return 1;
            case "doubleaxles": return 2;
            case "tripleaxles": return 3;
            case "quadrupleaxles": return 4;
            case "quintupleaxles": return 5;
            case "sextupleaxles": return 6;
            default: break;
        }
        return switch (style) {
            case "wide_default", "narrow_default" -> large ? 1 : 2;
            case "narrow_double_scotch", "handcar", "invisible", "invisible_lowfloor",
                 "monobogey", "invisible_monobogey" -> 2;
            case "wide_comically_large" -> 1;
            default -> 0;
        };
    }

    public static int slippingBogeys(Set<Integer> drivenAxles, int firstCount, int secondCount) {
        if (firstCount <= 0) return 0;
        int mask = 0;
        for (int axle : drivenAxles) {
            if (axle >= 1 && axle <= firstCount) mask |= 1;
            if (secondCount > 0 && axle > firstCount && axle <= firstCount + secondCount) mask |= 2;
        }
        return mask;
    }

    public static double animationDistance(double distance, int animation, boolean firstBogey) {
        if ((animation & (firstBogey ? 1 : 2)) == 0) return distance;
        return distance + ((animation & 4) == 0 ? 0.2 : -0.2);
    }
}
