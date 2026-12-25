package de.raphi.create_trainsim.spawning;

import java.util.UUID;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import org.junit.Test;

import static org.junit.Assert.*;

public class TrainTemplateTest {
    @Test
    public void metadataRoundTripsWithoutLeakingStructureToCatalog() {
        NbtCompound structure = new NbtCompound();
        structure.putString("PrivateStructure", "blocks");
        TrainTemplate template = new TrainTemplate(UUID.randomUUID(), UUID.randomUUID(),
            " Express ", "Passenger", "Class 101", "6 coaches", "Red", structure);
        assertEquals("Express", template.name());
        assertFalse(template.write(false).contains("Data"));
        assertEquals(template, TrainTemplate.read(template.write(true)));
    }

    @Test
    public void previewExcludesEntityAndCargoWithoutMutatingSavedTemplate() {
        NbtCompound vehicle = new NbtCompound();
        vehicle.put("Entity", new NbtCompound());
        vehicle.put("EntityPositioning", new NbtList());
        vehicle.put("Passengers", new NbtCompound());
        vehicle.putInt("Spacing", 8);
        NbtList vehicles = new NbtList();
        vehicles.add(vehicle);
        NbtCompound data = new NbtCompound();
        data.put("Vehicles", vehicles);
        TrainTemplate template = new TrainTemplate(UUID.randomUUID(), UUID.randomUUID(),
            "Express", "Passenger", "Class 101", "6 coaches", "Red", data);
        NbtCompound preview = template.preview().getList("Vehicles", 10).getCompound(0);
        assertFalse(preview.contains("Entity"));
        assertFalse(preview.contains("EntityPositioning"));
        assertFalse(preview.contains("Passengers"));
        assertEquals(8, preview.getInt("Spacing"));
        assertTrue(vehicle.contains("Entity"));
    }

    @Test
    public void modelPreviewRetainsStructureWithoutChangingTheSavedTrain() {
        NbtCompound contraption = new NbtCompound();
        contraption.putString("Blocks", "structure");
        NbtCompound entity = new NbtCompound();
        entity.put("Contraption", contraption);
        entity.putString("Motion", "private");
        NbtCompound vehicle = new NbtCompound();
        vehicle.put("Entity", entity);
        vehicle.put("Passengers", new NbtList());
        vehicle.put("EntityPositioning", new NbtCompound());
        NbtList vehicles = new NbtList();
        vehicles.add(vehicle);
        NbtCompound data = new NbtCompound();
        data.put("Vehicles", vehicles);
        data.put("Materials", new NbtList());
        data.put("RealismSettings", new NbtCompound());
        data.put("ControllerConfiguration", new NbtCompound());
        NbtCompound original = data.copy();
        TrainTemplate template = new TrainTemplate(UUID.randomUUID(), UUID.randomUUID(),
            "Express", "Passenger", "Class 101", "6", "Default", data);

        NbtCompound preview = template.modelPreview();
        NbtCompound result = preview.getList("Vehicles", 10).getCompound(0);
        assertEquals(contraption, result.getCompound("Entity").getCompound("Contraption"));
        assertFalse(result.getCompound("Entity").contains("Motion"));
        assertFalse(result.contains("Passengers"));
        assertFalse(result.contains("EntityPositioning"));
        assertFalse(preview.contains("Materials"));
        assertFalse(preview.contains("RealismSettings"));
        assertFalse(preview.contains("ControllerConfiguration"));
        result.getCompound("Entity").getCompound("Contraption").putString("Blocks", "changed");
        assertEquals(original, data);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsBlankClass() {
        new TrainTemplate(UUID.randomUUID(), UUID.randomUUID(), "Express", "Passenger", " ", "6", "Red",
            new NbtCompound());
    }
}
