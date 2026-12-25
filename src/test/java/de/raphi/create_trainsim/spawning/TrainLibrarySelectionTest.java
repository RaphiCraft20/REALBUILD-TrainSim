package de.raphi.create_trainsim.spawning;

import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.NbtCompound;
import org.junit.Test;

import static org.junit.Assert.*;

public class TrainLibrarySelectionTest {
    private static TrainTemplate template(String name, String category, String trainClass, String setup, String livery) {
        return new TrainTemplate(UUID.randomUUID(), UUID.randomUUID(), name, category, trainClass, setup, livery,
            new NbtCompound());
    }

    @Test
    public void representativeUsesFirstSetupDefaultLiveryAndFirstPresetName() {
        TrainTemplate expected = template("Alpha", "Passenger", "101", "A", "Default");
        List<TrainTemplate> values = List.of(
            template("Earlier", "Passenger", "101", "B", "Default"),
            template("Zebra", "Passenger", "101", "A", "Default"),
            template("Another", "Passenger", "101", "A", "Blue"),
            expected,
            template("Other class", "Freight", "101", "A", "Default"));
        TrainLibrarySelection.ClassKey key = new TrainLibrarySelection.ClassKey("Passenger", "101");
        assertEquals(expected, TrainLibrarySelection.representative(values, key));
        assertEquals(List.of("A", "B"), TrainLibrarySelection.carriages(values, key));
        assertEquals(2, TrainLibrarySelection.classes(values).size());
    }

    @Test
    public void fallsBackAlphabeticallyAndRecognizesGermanDefault() {
        assertEquals("Amber", TrainLibrarySelection.preferredLivery(List.of("Red", "Amber")));
        assertEquals("Standard", TrainLibrarySelection.preferredLivery(List.of("Amber", "Standard")));
        assertNull(TrainLibrarySelection.preferredLivery(List.of()));
    }
}
