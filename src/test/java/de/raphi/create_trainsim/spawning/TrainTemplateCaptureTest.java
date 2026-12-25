package de.raphi.create_trainsim.spawning;

import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import java.lang.reflect.Field;
import java.util.ArrayList;
import net.minecraftforge.common.ForgeConfigSpec;
import org.junit.Test;

import static org.junit.Assert.*;

public class TrainTemplateCaptureTest {
    @Test
    public void unsupportedMaterialsAreDisabledByDefault() throws Exception {
        Field field = TrainSpawnConfig.class.getDeclaredField("SPEC");
        field.setAccessible(true);
        ForgeConfigSpec spec = (ForgeConfigSpec) field.get(null);
        assertEquals(false, ((ForgeConfigSpec.ValueSpec) spec.getSpec()
            .get("trainSpawning.allowUnsupportedMaterials")).getDefault());
    }

    @Test
    public void unsupportedRequirementsAreRejectedByDefaultPolicy() {
        var materials = new ArrayList<ItemRequirement.StackRequirement>();
        try {
            TrainTemplateCapture.addMaterialRequirement(materials, ItemRequirement.INVALID, false);
            fail("Unsupported material must be rejected");
        } catch (IllegalArgumentException exception) {
            assertEquals("unsupported_material", exception.getMessage());
        }
        assertTrue(materials.isEmpty());
    }

    @Test
    public void permittingUnsupportedRequirementsKeepsKnownCosts() {
        var materials = new ArrayList<ItemRequirement.StackRequirement>();
        var known = new ItemRequirement.StackRequirement(null, ItemRequirement.ItemUseType.CONSUME);
        TrainTemplateCapture.addMaterialRequirement(materials, new ItemRequirement(known), true);
        TrainTemplateCapture.addMaterialRequirement(materials, ItemRequirement.INVALID, true);
        TrainTemplateCapture.addMaterialRequirement(materials, new ItemRequirement(known), false);
        assertEquals(2, materials.size());
        assertSame(known, materials.get(0));
        assertSame(known, materials.get(1));
    }
}
