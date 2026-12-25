package de.raphi.create_trainsim.physics;

import java.util.UUID;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;

public record VehiclePhysicsEntry(VehiclePhysics physics, Group group) {
    public record Group(UUID id, int index, int size, int firstAxles, int secondAxles) {
        public Group {
            if (id == null || size < 2 || index < 0 || index >= size || firstAxles < 1
                    || secondAxles < 0 || firstAxles > VehiclePhysics.MAX_AXLE_NUMBER
                    || secondAxles > VehiclePhysics.MAX_AXLE_NUMBER) {
                throw new IllegalArgumentException("Invalid vehicle group");
            }
        }
    }

    public VehiclePhysicsEntry {
        if (group != null && physics == null) throw new IllegalArgumentException("Missing grouped vehicle physics");
    }

    public NbtCompound write() {
        if (physics == null) return new NbtCompound();
        NbtCompound nbt = VehiclePhysicsNbt.write(physics);
        if (group != null) {
            nbt.putUuid("GroupId", group.id());
            nbt.putInt("GroupIndex", group.index());
            nbt.putInt("GroupSize", group.size());
            nbt.putInt("FirstAxles", group.firstAxles());
            nbt.putInt("SecondAxles", group.secondAxles());
        }
        return nbt;
    }

    public static VehiclePhysicsEntry read(NbtCompound nbt) {
        if (nbt.isEmpty()) return new VehiclePhysicsEntry(null, null);
        VehiclePhysics physics = VehiclePhysicsNbt.read(nbt);
        boolean hasGroupData = nbt.contains("GroupId") || nbt.contains("GroupIndex")
            || nbt.contains("GroupSize") || nbt.contains("FirstAxles") || nbt.contains("SecondAxles");
        if (!hasGroupData) return new VehiclePhysicsEntry(physics, null);
        if (!nbt.containsUuid("GroupId") || !nbt.contains("GroupIndex", NbtElement.INT_TYPE)
                || !nbt.contains("GroupSize", NbtElement.INT_TYPE)
                || !nbt.contains("FirstAxles", NbtElement.INT_TYPE)
                || !nbt.contains("SecondAxles", NbtElement.INT_TYPE)) {
            throw new IllegalArgumentException("Incomplete vehicle group");
        }
        return new VehiclePhysicsEntry(physics, new Group(nbt.getUuid("GroupId"), nbt.getInt("GroupIndex"),
            nbt.getInt("GroupSize"), nbt.getInt("FirstAxles"), nbt.getInt("SecondAxles")));
    }
}
