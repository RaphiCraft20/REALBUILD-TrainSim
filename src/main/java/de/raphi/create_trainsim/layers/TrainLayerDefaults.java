package de.raphi.create_trainsim.layers;

import java.util.Map;

public final class TrainLayerDefaults {
    public static final String JUMP = "key.jump";
    public static final String STATION_KEY = "key.keyboard.space";
    public static final String SNEAK = "key.sneak";
    public static final String SNEAK_KEY = "key.keyboard.left.shift";
    public static final String REVERSER_FORWARD = "key.create_trainsim.reverser_forward";
    public static final String REVERSER_BACKWARD = "key.create_trainsim.reverser_backward";
    public static final String THROTTLE_UP = "key.create_trainsim.throttle_up";
    public static final String THROTTLE_DOWN = "key.create_trainsim.throttle_down";
    public static final String THROTTLE_FULL = "key.create_trainsim.throttle_full";
    public static final String THROTTLE_ZERO = "key.create_trainsim.throttle_zero";
    public static final String BRAKE_APPLY = "key.create_trainsim.brake_apply";
    public static final String BRAKE_RELEASE = "key.create_trainsim.brake_release";
    public static final String FULL_BRAKE = "key.create_trainsim.full_brake";
    public static final String PARKING_BRAKE_APPLY = "key.create_trainsim.parking_brake_apply";
    public static final String PARKING_BRAKE_RELEASE = "key.create_trainsim.parking_brake_release";
    public static final String AFB_SPEED_UP = "key.create_trainsim.afb_speed_up";
    public static final String AFB_SPEED_DOWN = "key.create_trainsim.afb_speed_down";
    public static final String AFB_TOGGLE = "key.create_trainsim.afb_toggle";
    public static final String BRAKE_POSITION_G = "key.create_trainsim.brake_position_g";
    public static final String BRAKE_POSITION_P = "key.create_trainsim.brake_position_p";
    public static final String BRAKE_POSITION_R = "key.create_trainsim.brake_position_r";
    public static final String CAMERA_INTERIOR = "key.create_trainsim.camera_interior";
    public static final String CAMERA_EXTERIOR = "key.create_trainsim.camera_exterior";
    public static final String CAMERA_FREE = "key.create_trainsim.camera_free";
    public static final String CAMERA_FORWARD = "key.create_trainsim.camera_forward";
    public static final String CAMERA_BACK = "key.create_trainsim.camera_back";
    public static final String CAMERA_LEFT = "key.create_trainsim.camera_left";
    public static final String CAMERA_RIGHT = "key.create_trainsim.camera_right";
    public static final String CAMERA_UP = "key.create_trainsim.camera_up";
    public static final String CAMERA_DOWN = "key.create_trainsim.camera_down";

    private TrainLayerDefaults() {
    }

    public static void addStationApproach(Map<String, LayerAssignment> assignments) {
        addDefault(assignments, JUMP, STATION_KEY);
    }

    public static void addSneak(Map<String, LayerAssignment> assignments) {
        addDefault(assignments, SNEAK, SNEAK_KEY);
    }

    public static void addControllerDefaults(Map<String, LayerAssignment> assignments) {
        addDefault(assignments, REVERSER_FORWARD, "key.keyboard.w");
        addDefault(assignments, REVERSER_BACKWARD, "key.keyboard.s");
        addDefault(assignments, THROTTLE_UP, "key.keyboard.a");
        addDefault(assignments, THROTTLE_DOWN, "key.keyboard.d");
        addDefault(assignments, BRAKE_APPLY, "key.keyboard.semicolon");
        addDefault(assignments, BRAKE_RELEASE, "key.keyboard.apostrophe");
    }

    public static void addShortcutDefaults(Map<String, LayerAssignment> assignments) {
        addShortcut(assignments, THROTTLE_FULL, REVERSER_FORWARD);
        addShortcut(assignments, THROTTLE_ZERO, REVERSER_BACKWARD);
        addShortcut(assignments, FULL_BRAKE, BRAKE_APPLY);
    }

    private static void addShortcut(Map<String, LayerAssignment> assignments, String target, String source) {
        LayerAssignment targetAssignment = assignments.get(target);
        LayerAssignment sourceAssignment = assignments.get(source);
        if (targetAssignment != null && !targetAssignment.hasTrain()
                && sourceAssignment != null && sourceAssignment.hasTrain()
                && !sourceAssignment.train().equals("key.keyboard.unknown")) {
            targetAssignment.addTrain();
            var keys = new java.util.ArrayList<>(sourceAssignment.trainKeys());
            if (!keys.contains("key.keyboard.left.control")) keys.add(0, "key.keyboard.left.control");
            targetAssignment.setTrainKeys(keys);
        }
    }

    public static void addParkingBrakeDefaults(Map<String, LayerAssignment> assignments) {
        addDefault(assignments, PARKING_BRAKE_APPLY, "key.keyboard.y");
        addDefault(assignments, PARKING_BRAKE_RELEASE, "key.keyboard.u");
    }

    public static void addAfbDefaults(Map<String, LayerAssignment> assignments) {
        addDefault(assignments, AFB_SPEED_UP, "key.keyboard.r");
        addDefault(assignments, AFB_SPEED_DOWN, "key.keyboard.f");
        addDefault(assignments, AFB_TOGGLE, "key.keyboard.v");
    }

    public static void addBrakePositionDefaults(Map<String, LayerAssignment> assignments) {
        addChord(assignments, BRAKE_POSITION_G, "key.keyboard.g");
        addChord(assignments, BRAKE_POSITION_P, "key.keyboard.p");
        addChord(assignments, BRAKE_POSITION_R, "key.keyboard.r");
    }

    private static void addChord(Map<String, LayerAssignment> assignments, String id, String key) {
        LayerAssignment assignment = assignments.get(id);
        if (assignment != null && !assignment.hasTrain()) {
            assignment.addTrain();
            assignment.setTrainKeys(java.util.List.of("key.keyboard.left.control", key));
        }
    }

    public static void addCameraDefaults(Map<String, LayerAssignment> assignments) {
        addDefault(assignments, CAMERA_INTERIOR, "key.keyboard.1");
        addDefault(assignments, CAMERA_EXTERIOR, "key.keyboard.2");
        addDefault(assignments, CAMERA_FREE, "key.keyboard.3");
        addDefault(assignments, CAMERA_FORWARD, "key.keyboard.up");
        addDefault(assignments, CAMERA_BACK, "key.keyboard.down");
        addDefault(assignments, CAMERA_LEFT, "key.keyboard.left");
        addDefault(assignments, CAMERA_RIGHT, "key.keyboard.right");
        addDefault(assignments, CAMERA_UP, "key.keyboard.page.up");
        addDefault(assignments, CAMERA_DOWN, "key.keyboard.page.down");
    }

    private static void addDefault(Map<String, LayerAssignment> assignments, String id, String key) {
        LayerAssignment assignment = assignments.get(id);
        if (assignment != null && !assignment.hasTrain()) {
            assignment.addTrain();
            assignment.setTrain(key);
        }
    }
}
