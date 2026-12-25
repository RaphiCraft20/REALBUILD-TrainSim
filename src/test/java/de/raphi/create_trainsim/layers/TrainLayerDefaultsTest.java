package de.raphi.create_trainsim.layers;

import java.util.HashMap;
import java.util.Map;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class TrainLayerDefaultsTest {
    @Test
    public void brakePositionChordsPreserveCustomAssignments() {
        Map<String, LayerAssignment> assignments = new HashMap<>();
        assignments.put(TrainLayerDefaults.BRAKE_POSITION_G, new LayerAssignment("key.keyboard.unknown", null));
        assignments.put(TrainLayerDefaults.BRAKE_POSITION_P, new LayerAssignment("key.keyboard.unknown", null));
        assignments.put(TrainLayerDefaults.BRAKE_POSITION_R, new LayerAssignment("key.keyboard.unknown", "key.keyboard.x"));
        TrainLayerDefaults.addBrakePositionDefaults(assignments);
        assertEquals(List.of("key.keyboard.left.control", "key.keyboard.g"),
            assignments.get(TrainLayerDefaults.BRAKE_POSITION_G).trainKeys());
        assertEquals(List.of("key.keyboard.left.control", "key.keyboard.p"),
            assignments.get(TrainLayerDefaults.BRAKE_POSITION_P).trainKeys());
        assertEquals(List.of("key.keyboard.x"), assignments.get(TrainLayerDefaults.BRAKE_POSITION_R).trainKeys());
    }
    @Test
    public void shortcutDefaultsFollowExistingAssignmentsWithoutOverwritingCustomBindings() {
        Map<String, LayerAssignment> assignments = new HashMap<>();
        assignments.put(TrainLayerDefaults.REVERSER_FORWARD, new LayerAssignment("key.keyboard.unknown", "key.keyboard.x"));
        assignments.put(TrainLayerDefaults.REVERSER_BACKWARD, new LayerAssignment("key.keyboard.unknown", "key.keyboard.s"));
        assignments.put(TrainLayerDefaults.BRAKE_APPLY, new LayerAssignment("key.keyboard.unknown", "key.keyboard.semicolon"));
        assignments.put(TrainLayerDefaults.THROTTLE_FULL, new LayerAssignment("key.keyboard.unknown", null));
        assignments.put(TrainLayerDefaults.THROTTLE_ZERO, new LayerAssignment("key.keyboard.unknown", "key.keyboard.z"));
        assignments.put(TrainLayerDefaults.FULL_BRAKE, new LayerAssignment("key.keyboard.unknown", null));
        TrainLayerDefaults.addShortcutDefaults(assignments);
        assertEquals(List.of("key.keyboard.left.control", "key.keyboard.x"),
            assignments.get(TrainLayerDefaults.THROTTLE_FULL).trainKeys());
        assertEquals(List.of("key.keyboard.z"), assignments.get(TrainLayerDefaults.THROTTLE_ZERO).trainKeys());
        assertEquals(List.of("key.keyboard.left.control", "key.keyboard.semicolon"),
            assignments.get(TrainLayerDefaults.FULL_BRAKE).trainKeys());
    }

    @Test
    public void addsSpaceWithoutChangingNormalKey() {
        Map<String, LayerAssignment> assignments = new HashMap<>();
        LayerAssignment jump = new LayerAssignment("key.keyboard.j", null);
        assignments.put(TrainLayerDefaults.JUMP, jump);

        TrainLayerDefaults.addStationApproach(assignments);

        assertEquals("key.keyboard.j", jump.normal());
        assertEquals("key.keyboard.space", jump.train());
    }

    @Test
    public void preservesExistingTrainKeyIncludingUnbound() {
        Map<String, LayerAssignment> assignments = new HashMap<>();
        LayerAssignment jump = new LayerAssignment("key.keyboard.space", "key.keyboard.unknown");
        assignments.put(TrainLayerDefaults.JUMP, jump);

        TrainLayerDefaults.addStationApproach(assignments);

        assertEquals("key.keyboard.unknown", jump.train());
    }

    @Test
    public void addsSneakWithoutChangingNormalKey() {
        Map<String, LayerAssignment> assignments = new HashMap<>();
        LayerAssignment sneak = new LayerAssignment("key.keyboard.c", null);
        assignments.put(TrainLayerDefaults.SNEAK, sneak);

        TrainLayerDefaults.addSneak(assignments);

        assertEquals("key.keyboard.c", sneak.normal());
        assertEquals("key.keyboard.left.shift", sneak.train());
    }

    @Test
    public void preservesCustomizedAndUnboundSneakKeys() {
        Map<String, LayerAssignment> assignments = new HashMap<>();
        LayerAssignment sneak = new LayerAssignment("key.keyboard.left.shift", "key.keyboard.c");
        assignments.put(TrainLayerDefaults.SNEAK, sneak);

        TrainLayerDefaults.addSneak(assignments);
        assertEquals("key.keyboard.c", sneak.train());
        sneak.setTrain("key.keyboard.unknown");
        TrainLayerDefaults.addSneak(assignments);
        assertEquals("key.keyboard.unknown", sneak.train());
    }

    @Test
    public void parkingBrakeDefaultsPreserveNormalAndExistingTrainAssignments() {
        Map<String, LayerAssignment> assignments = new HashMap<>();
        LayerAssignment apply = new LayerAssignment("key.keyboard.unknown", null);
        LayerAssignment release = new LayerAssignment("key.keyboard.j", "key.keyboard.unknown");
        assignments.put(TrainLayerDefaults.PARKING_BRAKE_APPLY, apply);
        assignments.put(TrainLayerDefaults.PARKING_BRAKE_RELEASE, release);
        TrainLayerDefaults.addParkingBrakeDefaults(assignments);
        assertEquals("key.keyboard.unknown", apply.normal());
        assertEquals("key.keyboard.y", apply.train());
        assertEquals("key.keyboard.j", release.normal());
        assertEquals("key.keyboard.unknown", release.train());

        release.removeTrain();
        TrainLayerDefaults.addParkingBrakeDefaults(assignments);
        assertEquals("key.keyboard.u", release.train());
    }

    @Test
    public void afbDefaultsAreIndependentOfNormalAndExistingAssignments() {
        Map<String, LayerAssignment> assignments = new HashMap<>();
        LayerAssignment up = new LayerAssignment("key.keyboard.unknown", null);
        LayerAssignment down = new LayerAssignment("key.keyboard.g", "key.keyboard.unknown");
        LayerAssignment toggle = new LayerAssignment("key.keyboard.unknown", null);
        assignments.put(TrainLayerDefaults.AFB_SPEED_UP, up);
        assignments.put(TrainLayerDefaults.AFB_SPEED_DOWN, down);
        assignments.put(TrainLayerDefaults.AFB_TOGGLE, toggle);
        TrainLayerDefaults.addAfbDefaults(assignments);
        assertEquals("key.keyboard.unknown", up.normal());
        assertEquals("key.keyboard.r", up.train());
        assertEquals("key.keyboard.g", down.normal());
        assertEquals("key.keyboard.unknown", down.train());
        assertEquals("key.keyboard.v", toggle.train());
    }

    @Test
    public void cameraDefaultsPreserveNormalAndCustomizedTrainKeys() {
        Map<String, LayerAssignment> assignments = new HashMap<>();
        LayerAssignment interior = new LayerAssignment("key.keyboard.unknown", null);
        LayerAssignment exterior = new LayerAssignment("key.keyboard.k", "key.keyboard.unknown");
        LayerAssignment free = new LayerAssignment("key.keyboard.unknown", null);
        LayerAssignment forward = new LayerAssignment("key.keyboard.unknown", null);
        LayerAssignment up = new LayerAssignment("key.keyboard.unknown", null);
        assignments.put(TrainLayerDefaults.CAMERA_INTERIOR, interior);
        assignments.put(TrainLayerDefaults.CAMERA_EXTERIOR, exterior);
        assignments.put(TrainLayerDefaults.CAMERA_FREE, free);
        assignments.put(TrainLayerDefaults.CAMERA_FORWARD, forward);
        assignments.put(TrainLayerDefaults.CAMERA_UP, up);

        TrainLayerDefaults.addCameraDefaults(assignments);

        assertEquals("key.keyboard.1", interior.train());
        assertEquals("key.keyboard.k", exterior.normal());
        assertEquals("key.keyboard.unknown", exterior.train());
        assertEquals("key.keyboard.3", free.train());
        assertEquals("key.keyboard.up", forward.train());
        assertEquals("key.keyboard.page.up", up.train());
    }
}
