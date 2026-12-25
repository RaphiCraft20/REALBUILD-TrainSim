package de.raphi.create_trainsim.spawning;

import java.util.UUID;
import net.minecraft.nbt.NbtCompound;
import org.junit.Test;

import static de.raphi.create_trainsim.spawning.TrainTemplateStore.Result.*;
import static org.junit.Assert.*;

public class TrainTemplateStoreTest {
    private TrainTemplate template(String name) {
        NbtCompound data = new NbtCompound();
        NbtCompound settings = new NbtCompound();
        settings.putDouble("CustomAcceleration", 0.8);
        data.put("RealismSettings", settings);
        data.putIntArray("Structure", new int[] {1, 2, 3});
        return new TrainTemplate(UUID.randomUUID(), UUID.randomUUID(), name, "Passenger", "101", "6 coaches", "Red", data);
    }

    @Test
    public void editingPersistsAllLabelsButPreservesIdentityAuthorAndData() {
        TrainTemplateStore store = new TrainTemplateStore();
        TrainTemplate original = template("Express");
        store.add(original);
        store.setDirty(false);
        TrainTemplateLabels labels = new TrainTemplateLabels(" Renamed ", "Freight", "102", "10 wagons", "Blue");
        assertEquals(SUCCESS, store.update(original.id(), original.labels(), labels));
        assertTrue(store.isDirty());
        TrainTemplate edited = TrainTemplateStore.read(store.writeNbt(new NbtCompound())).find(original.id());
        assertEquals(original.id(), edited.id());
        assertEquals(original.author(), edited.author());
        assertEquals(original.data(), edited.data());
        assertEquals(new TrainTemplateLabels("Renamed", "Freight", "102", "10 wagons", "Blue"), edited.labels());
    }

    @Test
    public void duplicatesAndInvalidEditsLeaveTheOriginalUntouched() {
        TrainTemplateStore store = new TrainTemplateStore();
        TrainTemplate original = template("Express");
        TrainTemplate other = template("Regional");
        store.add(original);
        store.add(other);
        assertEquals(DUPLICATE, store.update(original.id(), original.labels(),
            new TrainTemplateLabels(" regional ", "passenger", "101", "6 COACHES", "RED")));
        assertThrows(IllegalArgumentException.class, () -> store.update(original.id(), original.labels(),
            new TrainTemplateLabels("", "Passenger", "101", "6 coaches", "Red")));
        assertEquals(original, store.find(original.id()));
    }

    @Test
    public void concurrentEditsAndRemovalsCannotOverwriteAnUpdatedPreset() {
        TrainTemplateStore store = new TrainTemplateStore();
        TrainTemplate original = template("Express");
        store.add(original);
        TrainTemplateLabels labels = new TrainTemplateLabels("Updated", "Passenger", "101", "6 coaches", "Red");
        assertEquals(SUCCESS, store.update(original.id(), original.labels(), labels));
        assertEquals(CHANGED, store.update(original.id(), original.labels(), original.labels()));
        assertEquals(CHANGED, store.remove(original.id(), original.labels()));
        assertEquals(labels, store.find(original.id()).labels());
        assertEquals(UNAVAILABLE, store.remove(UUID.randomUUID(), labels));
    }

    @Test
    public void removalPersistsAndDoesNotAffectOtherPlayersPresets() {
        TrainTemplateStore store = new TrainTemplateStore();
        TrainTemplate first = template("Express");
        TrainTemplate second = template("Regional");
        store.add(first);
        store.add(second);
        store.setDirty(false);
        assertEquals(SUCCESS, store.remove(first.id(), first.labels()));
        assertTrue(store.isDirty());
        TrainTemplateStore restored = TrainTemplateStore.read(store.writeNbt(new NbtCompound()));
        assertNull(restored.find(first.id()));
        assertEquals(second, restored.find(second.id()));
        assertEquals(UNAVAILABLE, restored.remove(first.id(), first.labels()));
    }
}
