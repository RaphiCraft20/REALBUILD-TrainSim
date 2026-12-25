package de.raphi.create_trainsim.camera;

import net.minecraft.util.math.MathHelper;

public final class OrbitCameraMath {
    public static final double MIN_DISTANCE = 2;
    public static final double MAX_DISTANCE = 256;

    private OrbitCameraMath() {
    }

    public static float yaw(float baseYaw, float referenceCarriageYaw, float carriageYaw) {
        return baseYaw - MathHelper.wrapDegrees(carriageYaw - referenceCarriageYaw);
    }

    public static double zoom(double distance, double scroll) {
        return MathHelper.clamp(distance * Math.pow(0.85, scroll), MIN_DISTANCE, MAX_DISTANCE);
    }
}
