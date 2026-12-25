package de.raphi.create_trainsim.physics;

import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.NbtCompound;
import org.junit.Test;

import static de.raphi.create_trainsim.physics.VehiclePhysics.BrakeMode.*;
import static org.junit.Assert.*;

public class VehiclePhysicsNbtTest {
    @Test
    public void preservesVehiclePropertiesAndAvailableBrakeModes() {
        VehiclePhysics vehicle = new VehiclePhysics(true, 80, 4500, 300, 20, Set.of(1, 2, 3, 4),
            Map.of(G, 65.0, R, 95.0));
        assertEquals(vehicle, VehiclePhysicsNbt.read(VehiclePhysicsNbt.write(vehicle)));
    }

    @Test
    public void equipmentPersistsAndLegacyVehiclesDefaultToDisc() {
        VehiclePhysics vehicle = new VehiclePhysics(false, 40, 0, 0, 0, Set.of(), Map.of(P, 30.0),
            VehiclePhysics.BrakeEquipment.BLOCK_DOUBLE);
        NbtCompound nbt = VehiclePhysicsNbt.write(vehicle);
        assertEquals(vehicle, VehiclePhysicsNbt.read(nbt));
        nbt.remove("BrakeEquipment");
        assertEquals(VehiclePhysics.BrakeEquipment.DISC, VehiclePhysicsNbt.read(nbt).brakeEquipment());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsIncompleteVehicleData() {
        VehiclePhysicsNbt.read(new NbtCompound());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsDuplicateAxles() {
        VehiclePhysics vehicle = new VehiclePhysics(true, 80, 4500, 300, 20, Set.of(1, 2), Map.of());
        NbtCompound nbt = VehiclePhysicsNbt.write(vehicle);
        nbt.putIntArray("Axles", new int[] {1, 1});
        VehiclePhysicsNbt.read(nbt);
    }
}
