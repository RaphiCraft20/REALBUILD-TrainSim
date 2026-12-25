package de.raphi.create_trainsim.physics;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;

public final class VehiclePhysicsNbt {
    private VehiclePhysicsNbt() {
    }

    public static NbtCompound write(VehiclePhysics physics) {
        NbtCompound nbt = new NbtCompound();
        nbt.putBoolean("Powered", physics.powered());
        nbt.putDouble("Mass", physics.massTonnes());
        nbt.putDouble("Power", physics.powerKw());
        nbt.putDouble("Effort", physics.startingEffortKn());
        nbt.putDouble("AxleLoad", physics.drivenAxleLoadTonnes());
        nbt.putIntArray("Axles", physics.drivenAxles().stream().mapToInt(Integer::intValue).sorted().toArray());
        NbtCompound brakes = new NbtCompound();
        physics.brakeWeightsTonnes().forEach((mode, weight) -> brakes.putDouble(mode.name(), weight));
        nbt.put("Brakes", brakes);
        nbt.putString("BrakeEquipment", physics.brakeEquipment().name());
        return nbt;
    }

    public static VehiclePhysics read(NbtCompound nbt) {
        if (!nbt.contains("Powered", NbtElement.BYTE_TYPE)
                || !nbt.contains("Mass", NbtElement.NUMBER_TYPE)
                || !nbt.contains("Power", NbtElement.NUMBER_TYPE)
                || !nbt.contains("Effort", NbtElement.NUMBER_TYPE)
                || !nbt.contains("AxleLoad", NbtElement.NUMBER_TYPE)
                || !nbt.contains("Axles", NbtElement.INT_ARRAY_TYPE)
                || !nbt.contains("Brakes", NbtElement.COMPOUND_TYPE)) {
            throw new IllegalArgumentException("Incomplete vehicle physics");
        }
        int[] axles = nbt.getIntArray("Axles");
        if (axles.length > VehiclePhysics.MAX_AXLE_NUMBER
                || Arrays.stream(axles).distinct().count() != axles.length) {
            throw new IllegalArgumentException("Invalid axle list");
        }
        NbtCompound brakes = nbt.getCompound("Brakes");
        Map<VehiclePhysics.BrakeMode, Double> weights = new EnumMap<>(VehiclePhysics.BrakeMode.class);
        for (String key : brakes.getKeys()) {
            VehiclePhysics.BrakeMode mode = VehiclePhysics.BrakeMode.valueOf(key);
            if (!brakes.contains(key, NbtElement.NUMBER_TYPE)) {
                throw new IllegalArgumentException("Invalid brake weight");
            }
            weights.put(mode, brakes.getDouble(key));
        }
        VehiclePhysics.BrakeEquipment equipment = nbt.contains("BrakeEquipment")
            ? VehiclePhysics.BrakeEquipment.valueOf(nbt.getString("BrakeEquipment"))
            : VehiclePhysics.BrakeEquipment.DISC;
        return new VehiclePhysics(nbt.getBoolean("Powered"), nbt.getDouble("Mass"), nbt.getDouble("Power"),
            nbt.getDouble("Effort"), nbt.getDouble("AxleLoad"),
            Arrays.stream(axles).boxed().collect(Collectors.toSet()), weights, equipment);
    }
}
