package de.raphi.create_trainsim.layers;

import com.google.gson.Gson;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public class LayerAssignmentTest {
    private static final String UNBOUND = "key.keyboard.unknown";

    @Test
    public void sameAndDifferentKeysRemainIndependent() {
        LayerAssignment assignment = new LayerAssignment("key.keyboard.m", null);
        assertEquals("key.keyboard.m", assignment.active(false, UNBOUND));
        assertEquals(UNBOUND, assignment.active(true, UNBOUND));
        assignment.addTrain();
        assertEquals("key.keyboard.m", assignment.active(true, UNBOUND));
        assignment.setTrain("key.keyboard.i");
        assertEquals("key.keyboard.m", assignment.active(false, UNBOUND));
        assertEquals("key.keyboard.i", assignment.active(true, UNBOUND));
        assignment.addTrain();
        assertEquals("key.keyboard.i", assignment.active(true, UNBOUND));
    }

    @Test
    public void unbindingAndRemovalOnlyAffectTheirOwnLayer() {
        LayerAssignment assignment = new LayerAssignment("key.keyboard.e", "key.keyboard.i");
        assignment.setNormal(UNBOUND);
        assertEquals(UNBOUND, assignment.active(false, UNBOUND));
        assertEquals("key.keyboard.i", assignment.active(true, UNBOUND));
        assignment.setNormal("key.keyboard.e");
        assignment.setTrain(UNBOUND);
        assertTrue(assignment.hasTrain());
        assertEquals("key.keyboard.e", assignment.active(false, UNBOUND));
        assertEquals(UNBOUND, assignment.active(true, UNBOUND));
        assignment.removeTrain();
        assertFalse(assignment.hasTrain());
        assertEquals("key.keyboard.e", assignment.active(false, UNBOUND));
    }

    @Test
    public void trainOnlyAndNormalOnlyAssignmentsRoundTrip() {
        Gson gson = new Gson();
        LayerAssignment trainOnly = new LayerAssignment(UNBOUND, "key.keyboard.h");
        LayerAssignment restored = gson.fromJson(gson.toJson(trainOnly), LayerAssignment.class);
        assertEquals(UNBOUND, restored.active(false, UNBOUND));
        assertEquals("key.keyboard.h", restored.active(true, UNBOUND));
        LayerAssignment normalOnly = new LayerAssignment("key.keyboard.m", null);
        restored = gson.fromJson(gson.toJson(normalOnly), LayerAssignment.class);
        assertFalse(restored.hasTrain());
        assertEquals("key.keyboard.m", restored.active(false, UNBOUND));
        assertEquals(UNBOUND, restored.active(true, UNBOUND));
    }

    @Test
    public void legacyConfigurationRetainsBothAssignments() {
        LayerAssignment restored = new Gson().fromJson(
            "{\"normal\":\"key.keyboard.m\",\"train\":\"key.mouse.left\"}", LayerAssignment.class);
        assertEquals("key.keyboard.m", restored.active(false, UNBOUND));
        assertEquals("key.mouse.left", restored.active(true, UNBOUND));
    }

    @Test
    public void combinationsPersistAndSingleKeyReplacementClearsThem() {
        LayerAssignment assignment = new LayerAssignment("key.keyboard.q", "key.keyboard.w");
        assignment.setTrainKeys(List.of("key.keyboard.left.control", "key.keyboard.w"));
        LayerAssignment restored = new Gson().fromJson(new Gson().toJson(assignment), LayerAssignment.class);
        assertEquals(List.of("key.keyboard.left.control", "key.keyboard.w"), restored.trainKeys());
        assertEquals("key.keyboard.w", restored.active(true, UNBOUND));
        restored.setTrain("key.keyboard.x");
        assertEquals(List.of("key.keyboard.x"), restored.trainKeys());
        restored.removeTrain();
        assertEquals(List.of(), restored.trainKeys());
    }
}
