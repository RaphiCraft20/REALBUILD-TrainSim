package de.raphi.create_trainsim.mainswitch;

import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Train;
import de.raphi.create_trainsim.controller.TrainControllerState;
import de.raphi.create_trainsim.physics.TrainVehiclePhysics;

public final class TrainStateManager {
    private TrainStateManager() {
    }

    public static TrainState get(Train train) {
        return ((TrainStateHolder) train).createTrainsim$getTrainState();
    }

    public static boolean isMainSwitchOn(Train train) {
        return get(train).isMainSwitchOn();
    }

    public static boolean toggleMainSwitch(Train train) {
        boolean enabled = !isMainSwitchOn(train);
        setMainSwitch(train, enabled);
        return enabled;
    }

    public static void setMainSwitch(Train train, boolean enabled) {
        if (isMainSwitchOn(train) != enabled) {
            get(train).setMainSwitchOn(enabled);
            Create.RAILWAYS.markTracksDirty();
        }

    }

    public static TrainControllerState.Rejection applyControllerCommand(Train train, TrainControllerState.Command command) {
        var position = TrainControllerState.brakePositionFor(command);
        if (position != null) {
            var consist = TrainVehiclePhysics.active(train);
            TrainControllerState.Rejection rejection = TrainControllerState.brakePositionRejection(
                TrainControlIntegration.isMoving(train.speed), consist.isPresent(),
                consist.isPresent() ? consist.get().brakeWeightsTonnes().get(position) : 0);
            if (rejection != TrainControllerState.Rejection.NONE) return rejection;
        }
        TrainControllerState.Rejection result = get(train).controller()
            .apply(command, isMainSwitchOn(train), TrainControlIntegration.isMoving(train.speed));
        Create.RAILWAYS.markTracksDirty();
        return result;
    }

    public static void configureController(Train train, TrainControllerState.Type type, double maxAcceleration,
            TrainControllerState.NotchMode notchMode, int maxNotches) {
        configureController(train, type, maxAcceleration, get(train).controller().maxBrakeDeceleration(),
            notchMode, maxNotches);
    }

    public static void configureController(Train train, TrainControllerState.Type type, double maxAcceleration,
            double maxBrakeDeceleration, TrainControllerState.NotchMode notchMode, int maxNotches) {
        get(train).controller().configure(type, maxAcceleration, maxBrakeDeceleration, notchMode, maxNotches);
        Create.RAILWAYS.markTracksDirty();
    }

    public static void configureAfb(Train train, boolean fitted) {
        get(train).controller().configureAfb(fitted);
        Create.RAILWAYS.markTracksDirty();
    }

    public static void configureMaxSpeed(Train train, int kmh) {
        get(train).controller().configureMaxSpeed(kmh);
        Create.RAILWAYS.markTracksDirty();
    }
}
