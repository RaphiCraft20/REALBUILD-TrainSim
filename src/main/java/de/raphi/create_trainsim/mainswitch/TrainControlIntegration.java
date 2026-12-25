package de.raphi.create_trainsim.mainswitch;

import com.simibubi.create.content.trains.entity.Train;
import de.raphi.create_trainsim.controller.TrainAccelerationCalculator;
import de.raphi.create_trainsim.controller.TrainControllerState;
import net.minecraft.util.math.MathHelper;

public final class TrainControlIntegration {
    private TrainControlIntegration() {
    }

    public static boolean permitsTraction(Train train) {
        return TrainStateManager.isMainSwitchOn(train) && !TrainStateManager.get(train).controller().parkingBrake();
    }

    public static boolean isAutonomouslyScheduled(Train train) {
        return isAutonomouslyScheduled(train.runtime.getSchedule() != null, train.runtime.paused, train.manualTick);
    }

    static boolean isAutonomouslyScheduled(boolean hasSchedule, boolean paused, boolean manualTick) {
        return hasSchedule && !paused && !manualTick;
    }

    public static boolean permitsNavigationTraction(Train train) {
        return isAutonomouslyScheduled(train) || permitsTraction(train);
    }

    public static boolean isMoving(double speed) {
        return !MathHelper.approximatelyEquals(speed, 0);
    }

    public static double targetSpeed(boolean switchOn, double speed, double targetSpeed) {
        if (switchOn) {
            return targetSpeed;
        }
        if (speed == 0 || Math.signum(speed) != Math.signum(targetSpeed)) {
            return 0;
        }
        return Math.copySign(Math.min(Math.abs(speed), Math.abs(targetSpeed)), speed);
    }

    public static int controllerSpeedInput(TrainState state) {
        TrainControllerState controller = state.controller();
        if (TrainAccelerationCalculator.requested(controller, state.isMainSwitchOn()) == 0
                && !TrainAccelerationCalculator.afbControlling(controller, state.isMainSwitchOn())) {
            return -1;
        }
        return controller.direction() == TrainControllerState.Direction.FORWARD ? 0 : 1;
    }
}
