package de.raphi.create_trainsim.physics;

import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import de.raphi.create_trainsim.controller.TrainControlNetworking;
import de.raphi.create_trainsim.controller.TrainPhysicsConfig;
import de.raphi.create_trainsim.mainswitch.TrainStateManager;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

public final class VehiclePhysicsNetworking {
    public static final Identifier QUERY = new Identifier("create_trainsim", "vehicle_physics_query");
    public static final Identifier SAVE = new Identifier("create_trainsim", "vehicle_physics_save");
    public static final Identifier QUERY_V2 = new Identifier("create_trainsim", "vehicle_physics_query_v2");
    public static final Identifier SAVE_V2 = new Identifier("create_trainsim", "vehicle_physics_save_v2");
    public static final Identifier RESULT = new Identifier("create_trainsim", "vehicle_physics_result");
    public static final int SUCCESS = 0;
    public static final int UNAVAILABLE = 1;
    public static final int INVALID = 2;
    public static final int CONFLICT = 3;

    private VehiclePhysicsNetworking() {
    }

    public static void register() {
        registerRequest(QUERY, false);
        registerRequest(SAVE, true);
        registerGroupedRequest(QUERY_V2, false);
        registerGroupedRequest(SAVE_V2, true);
    }

    private static void registerRequest(Identifier channel, boolean save) {
        ServerPlayNetworking.registerGlobalReceiver(channel, (server, player, handler, buffer, sender) -> {
            int request = buffer.readVarInt();
            int anchor = buffer.readVarInt();
            UUID trainId = buffer.readUuid();
            int index = buffer.readVarInt();
            NbtCompound previous = save ? buffer.readNbt() : null;
            NbtCompound proposed = save ? buffer.readNbt() : null;
            server.execute(() -> {
                if (player.isDisconnected()) return;
                Train train = resolve(player, anchor, trainId);
                if (train == null || index < 0 || index >= train.carriages.size()) {
                    reply(player, request, UNAVAILABLE, null, index);
                    return;
                }
                if (train.carriages.stream().anyMatch(carriage ->
                        ((VehiclePhysicsHolder) carriage).createTrainsim$getVehicleGroup() != null)) {
                    reply(player, request, UNAVAILABLE, null, index);
                    return;
                }
                VehiclePhysicsHolder vehicle = (VehiclePhysicsHolder) train.carriages.get(index);
                if (save) {
                    VehiclePhysics existing = vehicle.createTrainsim$getVehiclePhysics();
                    NbtCompound expected = existing == null ? new NbtCompound() : VehiclePhysicsNbt.write(existing);
                    if (previous == null || !expected.equals(previous)) {
                        reply(player, request, CONFLICT, train, index);
                        return;
                    }
                    try {
                        if (proposed == null) throw new IllegalArgumentException("Missing vehicle physics");
                        vehicle.createTrainsim$setVehiclePhysics(VehiclePhysicsNbt.read(proposed));
                    } catch (IllegalArgumentException exception) {
                        reply(player, request, INVALID, train, index);
                        return;
                    }
                    Create.RAILWAYS.markTracksDirty();
                    TrainControlNetworking.broadcastState(server, train);
                }
                reply(player, request, SUCCESS, train, index);
            });
        });
    }

    private static void registerGroupedRequest(Identifier channel, boolean save) {
        ServerPlayNetworking.registerGlobalReceiver(channel, (server, player, handler, buffer, sender) -> {
            int request = buffer.readVarInt();
            int anchor = buffer.readVarInt();
            UUID trainId = buffer.readUuid();
            int index = buffer.readVarInt();
            NbtCompound previous = save ? buffer.readNbt() : null;
            NbtCompound proposed = save ? buffer.readNbt() : null;
            server.execute(() -> {
                if (player.isDisconnected()) return;
                Train train = resolve(player, anchor, trainId);
                if (train == null || index < 0 || index >= train.carriages.size()) {
                    reply(player, request, UNAVAILABLE, null, index);
                    return;
                }
                if (save) {
                    NbtCompound current = new NbtCompound();
                    current.put("Vehicles", writeEntries(TrainVehiclePhysics.entries(train)));
                    if (previous == null || !current.equals(previous)) {
                        reply(player, request, CONFLICT, train, index);
                        return;
                    }
                    try {
                        applyGroup(train, index, proposed);
                    } catch (IllegalArgumentException exception) {
                        reply(player, request, INVALID, train, index);
                        return;
                    }
                    if (TrainVehiclePhysics.consist(train).isEmpty()) {
                        TrainStateManager.get(train).controller().configureRealbuildPhysics(false);
                    }
                    Create.RAILWAYS.markTracksDirty();
                    TrainControlNetworking.broadcastState(server, train);
                }
                reply(player, request, SUCCESS, train, index);
            });
        });
    }

    private static void applyGroup(Train train, int index, NbtCompound proposed) {
        if (proposed == null || !proposed.contains("First", NbtElement.INT_TYPE)
                || !proposed.contains("Last", NbtElement.INT_TYPE)
                || !proposed.contains("Layouts", NbtElement.INT_ARRAY_TYPE)
                || !proposed.contains("Physics", NbtElement.COMPOUND_TYPE)) {
            throw new IllegalArgumentException("Incomplete vehicle group");
        }
        int first = proposed.getInt("First");
        int last = proposed.getInt("Last");
        if (first < 0 || last < first || last >= train.carriages.size() || index < first || index > last) {
            throw new IllegalArgumentException("Invalid group range");
        }
        int size = last - first + 1;
        int[] layout = proposed.getIntArray("Layouts");
        if (layout.length != size * 2) throw new IllegalArgumentException("Invalid group layout");
        VehiclePhysics physics = VehiclePhysicsNbt.read(proposed.getCompound("Physics"));
        List<VehiclePhysicsEntry> entries = TrainVehiclePhysics.entries(train);
        boolean splittingToSingle = size == 1 && entries.get(index).group() != null;
        for (int i = 0; i < size; i++) {
            Carriage carriage = train.carriages.get(first + i);
            int firstAxles = layout[i * 2];
            int secondAxles = layout[i * 2 + 1];
            if ((size > 1 || splittingToSingle) && (firstAxles < 1 || firstAxles > VehiclePhysics.MAX_AXLE_NUMBER
                    || secondAxles < 0 || secondAxles > VehiclePhysics.MAX_AXLE_NUMBER
                    || carriage.isOnTwoBogeys() != (secondAxles > 0))) {
                throw new IllegalArgumentException("Invalid bogey layout");
            }
        }
        if (splittingToSingle && physics.drivenAxles().stream().anyMatch(axle -> axle > layout[0] + layout[1])) {
            throw new IllegalArgumentException("Driven axle outside section");
        }
        List<VehiclePhysicsEntry> updated = VehiclePhysicsGroups.regroup(entries,
            first, last, physics, layout, size > 1 ? UUID.randomUUID() : null);
        for (int i = 0; i < updated.size(); i++) {
            VehiclePhysicsHolder holder = (VehiclePhysicsHolder) train.carriages.get(i);
            holder.createTrainsim$setVehiclePhysics(updated.get(i).physics());
            holder.createTrainsim$setVehicleGroup(updated.get(i).group());
        }
    }

    private static NbtList writeEntries(List<VehiclePhysicsEntry> entries) {
        NbtList result = new NbtList();
        for (VehiclePhysicsEntry entry : entries) result.add(entry.write());
        return result;
    }

    private static Train resolve(ServerPlayerEntity player, int anchor, UUID expectedTrain) {
        if (player.isSpectator()
                || !(player.getServerWorld().getEntityById(anchor) instanceof CarriageContraptionEntity entity)
                || entity.isRemoved() || entity.getCarriage() == null
                || !entity.getBoundingBox().expand(8).contains(player.getPos())
                || !player.getServerWorld().canPlayerModifyAt(player, entity.getBlockPos())) return null;
        Train train = entity.getCarriage().train;
        return train != null && !train.invalid && train.id.equals(expectedTrain)
            && Create.RAILWAYS.trains.get(train.id) == train ? train : null;
    }

    private static void reply(ServerPlayerEntity player, int request, int status, Train train, int index) {
        if (!ServerPlayNetworking.canSend(player, RESULT)) return;
        PacketByteBuf result = PacketByteBufs.create();
        result.writeVarInt(request);
        result.writeVarInt(status);
        if (train != null) {
            NbtCompound state = new NbtCompound();
            state.putInt("Index", index);
            state.putBoolean("Enabled", TrainStateManager.get(train).controller().realbuildPhysics());
            state.putDouble("DryAdhesion", TrainPhysicsConfig.DRY_ADHESION.get());
            NbtList vehicles = new NbtList();
            int[] axleCounts = new int[train.carriages.size() * 2];
            int i = 0;
            for (Carriage carriage : train.carriages) {
                VehiclePhysicsHolder holder = (VehiclePhysicsHolder) carriage;
                vehicles.add(new VehiclePhysicsEntry(holder.createTrainsim$getVehiclePhysics(),
                    holder.createTrainsim$getVehicleGroup()).write());
                axleCounts[i++] = TrainVehiclePhysics.axleCount(carriage.leadingBogey());
                int second = carriage.isOnTwoBogeys() ? TrainVehiclePhysics.axleCount(carriage.trailingBogey()) : 0;
                axleCounts[i++] = carriage.isOnTwoBogeys() && second == 0 ? -1 : second;
            }
            state.put("Vehicles", vehicles);
            state.putIntArray("AxleCounts", axleCounts);
            result.writeNbt(state);
        } else {
            result.writeNbt(null);
        }
        ServerPlayNetworking.send(player, RESULT, result);
    }
}
