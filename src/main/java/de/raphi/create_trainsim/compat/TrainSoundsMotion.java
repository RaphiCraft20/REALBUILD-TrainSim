package de.raphi.create_trainsim.compat;

import com.simibubi.create.content.trains.entity.Train;
import de.raphi.create_trainsim.controller.TrainAccelerationCalculator;
import de.raphi.create_trainsim.mainswitch.TrainState;

public final class TrainSoundsMotion {
    public enum Mode { UNCHANGED, COASTING, POWERED, MUTED }
    private static final float FADE_STEP = 1.0f / 20;

    private TrainSoundsMotion() {
    }

    public static Mode mode(Train train, TrainState state) {
        boolean manual = train.manualTick || state.wasManuallyControlled();
        var controller = state.controller();
        boolean afb = manual && TrainAccelerationCalculator.afbControlling(controller, state.isMainSwitchOn());
        boolean braking = controller.effectiveBrake() > 0
            || (afb && TrainAccelerationCalculator.afbBraking(train.speed, train.targetSpeed));
        boolean powered = manual && (afb || TrainAccelerationCalculator.requested(controller, state.isMainSwitchOn()) != 0);
        return mode(state.isMainSwitchOn(), manual, train.runtime.getSchedule() != null, train.runtime.paused,
            train.navigation.destination != null, braking, powered);
    }

    public static Mode mode(boolean switchOn, boolean manual, boolean hasSchedule, boolean paused, boolean navigating,
            boolean braking, boolean powered) {
        if (!manual && hasSchedule && !paused) return Mode.UNCHANGED;
        if (!switchOn) return Mode.MUTED;
        if (!manual && navigating) return Mode.UNCHANGED;
        return braking ? Mode.UNCHANGED : powered ? Mode.POWERED : Mode.COASTING;
    }

    public static float fade(float previous, boolean allowed) {
        if (previous < 0) return allowed ? 1 : 0;
        return allowed ? Math.min(1, previous + FADE_STEP) : Math.max(0, previous - FADE_STEP);
    }

    public static float pitch(float fade) {
        return 0.6f + 0.4f * fade;
    }

    public static float load(Mode mode, float original) {
        return switch (mode) {
            case COASTING, MUTED -> 0;
            case POWERED -> Math.max(0, original);
            case UNCHANGED -> original;
        };
    }
}
