package de.raphi.create_trainsim.client;

import de.raphi.create_trainsim.controller.TrainControllerState;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;

public final class TrainControllerKeybinds {
    private static final Map<TrainControllerState.Command, KeyBinding> BINDINGS =
        new EnumMap<>(TrainControllerState.Command.class);

    private TrainControllerKeybinds() {
    }

    public static void register() {
        register(TrainControllerState.Command.REVERSER_FORWARD, "reverser_forward");
        register(TrainControllerState.Command.REVERSER_BACKWARD, "reverser_backward");
        register(TrainControllerState.Command.THROTTLE_UP, "throttle_up");
        register(TrainControllerState.Command.THROTTLE_DOWN, "throttle_down");
        register(TrainControllerState.Command.THROTTLE_FULL, "throttle_full");
        register(TrainControllerState.Command.THROTTLE_ZERO, "throttle_zero");
        register(TrainControllerState.Command.BRAKE_APPLY, "brake_apply");
        register(TrainControllerState.Command.BRAKE_RELEASE, "brake_release");
        register(TrainControllerState.Command.EMERGENCY_BRAKE, "full_brake");
        register(TrainControllerState.Command.PARKING_BRAKE_APPLY, "parking_brake_apply");
        register(TrainControllerState.Command.PARKING_BRAKE_RELEASE, "parking_brake_release");
        register(TrainControllerState.Command.AFB_SPEED_UP, "afb_speed_up");
        register(TrainControllerState.Command.AFB_SPEED_DOWN, "afb_speed_down");
        register(TrainControllerState.Command.AFB_TOGGLE, "afb_toggle");
        register(TrainControllerState.Command.BRAKE_POSITION_G, "brake_position_g");
        register(TrainControllerState.Command.BRAKE_POSITION_P, "brake_position_p");
        register(TrainControllerState.Command.BRAKE_POSITION_R, "brake_position_r");
    }

    private static void register(TrainControllerState.Command command, String name) {
        BINDINGS.put(command, KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.create_trainsim." + name, InputUtil.Type.KEYSYM, InputUtil.UNKNOWN_KEY.getCode(),
            "category.create_trainsim.controls")));
    }

    public static Map<TrainControllerState.Command, KeyBinding> all() {
        return BINDINGS;
    }
}
