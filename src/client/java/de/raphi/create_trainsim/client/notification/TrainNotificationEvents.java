package de.raphi.create_trainsim.client.notification;

import de.raphi.create_trainsim.controller.TrainControllerState;
import de.raphi.create_trainsim.mainswitch.TrainState;
import java.text.NumberFormat;
import java.util.Locale;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

public final class TrainNotificationEvents {
    private static final String LANG = "notification.create_trainsim.";

    private TrainNotificationEvents() {
    }

    public static void show(String id, Text title, Text value, TrainNotification.Type type) {
        TrainNotificationRenderer.show(id, new TrainNotification(title, value, type));
    }

    public static void stateChanged(TrainState before, TrainState after) {
        TrainControllerState previous = before.controller();
        TrainControllerState current = after.controller();
        if (before.wheelSlip() != after.wheelSlip()) {
            show("wheel_slip", Text.translatable(LANG + "wheel_slip"),
                Text.translatable(LANG + (after.wheelSlip() ? "wheel_slip_active" : "wheel_slip_cleared")),
                after.wheelSlip() ? TrainNotification.Type.WARNING : TrainNotification.Type.INFO);
        }
        if (before.isMainSwitchOn() != after.isMainSwitchOn()) {
            info("main_switch", "main_switch", after.isMainSwitchOn() ? "on" : "off");
        }
        if (previous.direction() != current.direction()) {
            info("reverser", "reverser", current.direction().name().toLowerCase(Locale.ROOT));
        }
        if (previous.brakePosition() != current.brakePosition()) {
            show("brake_position", Text.translatable(LANG + "brake_position"),
                Text.literal(current.brakePosition().name()), TrainNotification.Type.INFO);
        }
        if (previous.parkingBrake() != current.parkingBrake()) {
            info("parking_brake", "parking_brake", current.parkingBrake() ? "applied" : "released");
        }
        if (previous.afbEnabled() != current.afbEnabled()) {
            info("afb.status", "afb", current.afbEnabled() ? "on" : "off");
        }
        if (previous.afbTargetSpeed() != current.afbTargetSpeed()) {
            show("afb.speed", Text.translatable(LANG + "afb"),
                Text.translatable(LANG + "afb_speed", current.afbTargetSpeed()), TrainNotification.Type.INFO);
        }
        boolean notchDisplayChanged = (previous.type() == TrainControllerState.Type.NOTCHED_THROTTLE
                || current.type() == TrainControllerState.Type.NOTCHED_THROTTLE)
            && (previous.type() != current.type() || previous.notch() != current.notch()
                || previous.maxNotches() != current.maxNotches() || previous.notchMode() != current.notchMode());
        if (notchDisplayChanged || Double.compare(previous.throttle(), current.throttle()) != 0) {
            Text value;
            if (current.type() == TrainControllerState.Type.NOTCHED_THROTTLE) {
                if (current.notchMode() == TrainControllerState.NotchMode.DECIMAL) {
                    Locale locale = Locale.forLanguageTag(MinecraftClient.getInstance().getLanguageManager()
                        .getLanguage().replace('_', '-'));
                    NumberFormat number = NumberFormat.getNumberInstance(locale);
                    number.setGroupingUsed(false);
                    number.setMinimumFractionDigits(1);
                    number.setMaximumFractionDigits(2);
                    value = Text.translatable(LANG + "notch_decimal", number.format(current.throttle()),
                        current.notch(), current.maxNotches());
                } else {
                    value = Text.translatable(LANG + "notch", current.notch(), current.maxNotches());
                }
            } else {
                value = Text.translatable(LANG + "percent", Math.round(current.throttle() * 100));
            }
            show("throttle", Text.translatable(LANG + "throttle"), value, TrainNotification.Type.INFO);
        }
        if (Double.compare(previous.brake(), current.brake()) != 0) {
            if (current.brakeMode() != TrainControllerState.BrakeMode.SERVICE) {
                show("brake", Text.translatable(LANG + (current.brakeMode() == TrainControllerState.BrakeMode.MAGNETIC
                        ? "magnetic_brake" : "fast_brake")),
                    Text.translatable(LANG + "activated"), TrainNotification.Type.WARNING);
            } else {
                Text value = current.brake() == 0 ? Text.translatable(LANG + "released")
                    : Text.translatable(LANG + "percent", Math.round(current.brake() * 100));
                show("brake", Text.translatable(LANG + "brake"), value, TrainNotification.Type.INFO);
            }
        }
    }

    public static void rejected(TrainControllerState.Rejection rejection) {
        if (rejection == TrainControllerState.Rejection.NONE) return;
        if (rejection == TrainControllerState.Rejection.BRAKE_POSITION_MOVING
                || rejection == TrainControllerState.Rejection.BRAKE_POSITION_UNAVAILABLE) {
            show("warning.brake_position", Text.translatable(LANG + "brake_position"),
                Text.translatable(LANG + "rejected." + rejection.name().toLowerCase(Locale.ROOT)),
                TrainNotification.Type.WARNING);
            return;
        }
        if (rejection == TrainControllerState.Rejection.AFB_UNAVAILABLE
                || rejection == TrainControllerState.Rejection.AFB_ACTIVE) {
            show("warning.afb", Text.translatable(LANG + "afb"),
                Text.translatable(LANG + "rejected." + rejection.name().toLowerCase(Locale.ROOT)),
                TrainNotification.Type.WARNING);
            return;
        }
        boolean reverser = rejection == TrainControllerState.Rejection.TRAIN_MOVING;
        show(reverser ? "warning.reverser" : "warning.traction",
            Text.translatable(LANG + (reverser ? "reverser_blocked" : "traction_blocked")),
            Text.translatable(LANG + "rejected." + rejection.name().toLowerCase(Locale.ROOT)),
            TrainNotification.Type.WARNING);
    }

    private static void info(String id, String title, String value) {
        show(id, Text.translatable(LANG + title), Text.translatable(LANG + value), TrainNotification.Type.INFO);
    }
}
