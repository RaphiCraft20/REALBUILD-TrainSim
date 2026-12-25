package de.raphi.create_trainsim.controller;

import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.station.GlobalStation;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import de.raphi.create_trainsim.mainswitch.TrainStateManager;
import de.raphi.create_trainsim.physics.TrainVehiclePhysics;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

public final class StationTrainControlNetworking {
    public static final Identifier QUERY = new Identifier("create_trainsim", "station_controller_query");
    public static final Identifier CONFIGURE = new Identifier("create_trainsim", "station_controller_configure");
    public static final Identifier CONFIGURE_V2 = new Identifier("create_trainsim", "station_controller_configure_v2");
    public static final Identifier CONFIGURE_V3 = new Identifier("create_trainsim", "station_controller_configure_v3");
    public static final Identifier CONFIGURE_V4 = new Identifier("create_trainsim", "station_controller_configure_v4");
    public static final Identifier CONFIGURE_V5 = new Identifier("create_trainsim", "station_controller_configure_v5");
    public static final Identifier RESULT = new Identifier("create_trainsim", "station_controller_result");
    public static final int SUCCESS = 0;
    public static final int NOT_AVAILABLE = 1;
    public static final int INVALID_CONFIGURATION = 2;
    private static final double MAX_DISTANCE_SQUARED = 64;

    private StationTrainControlNetworking() {
    }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(QUERY, (server, player, handler, buffer, sender) -> {
            int request = buffer.readVarInt();
            BlockPos pos = buffer.readBlockPos();
            UUID trainId = buffer.readUuid();
            server.execute(() -> {
                if (player.isDisconnected()) return;
                Train train = resolveStationTrain(player, pos, trainId);
                sendResult(player, request, trainId, train == null ? NOT_AVAILABLE : SUCCESS, train);
            });
        });
        registerConfigure(CONFIGURE, false, false, false, false);
        registerConfigure(CONFIGURE_V2, true, false, false, false);
        registerConfigure(CONFIGURE_V3, true, true, false, false);
        registerConfigure(CONFIGURE_V4, true, true, true, false);
        registerConfigure(CONFIGURE_V5, true, true, true, true);
    }

    private static void registerConfigure(Identifier channel, boolean includesBrake, boolean includesAfb,
            boolean includesMaxSpeed, boolean includesPhysics) {
        ServerPlayNetworking.registerGlobalReceiver(channel, (server, player, handler, buffer, sender) -> {
            int request = buffer.readVarInt();
            BlockPos pos = buffer.readBlockPos();
            UUID trainId = buffer.readUuid();
            int type = buffer.readVarInt();
            double acceleration = buffer.readDouble();
            int mode = buffer.readVarInt();
            int notches = buffer.readVarInt();
            double brakeDeceleration = includesBrake ? buffer.readDouble() : 0;
            boolean afbFitted = includesAfb && buffer.readBoolean();
            int maxSpeed = includesMaxSpeed ? buffer.readVarInt() : 0;
            boolean physics = includesPhysics && buffer.readBoolean();
            server.execute(() -> {
                if (player.isDisconnected()) return;
                Train train = resolveStationTrain(player, pos, trainId);
                if (train == null) {
                    sendResult(player, request, trainId, NOT_AVAILABLE, null);
                } else if (!(includesBrake
                        ? TrainControlNetworking.validConfiguration(type, acceleration, brakeDeceleration, mode, notches)
                        : TrainControlNetworking.validConfiguration(type, acceleration, mode, notches))
                        || (includesMaxSpeed && (maxSpeed < 0 || maxSpeed > TrainControllerState.MAX_CONFIGURED_SPEED))
                        || (physics && TrainVehiclePhysics.consist(train).isEmpty())) {
                    sendResult(player, request, trainId, INVALID_CONFIGURATION, null);
                } else {
                    if (includesBrake) {
                        TrainStateManager.configureController(train, TrainControllerState.Type.values()[type],
                            acceleration, brakeDeceleration, TrainControllerState.NotchMode.values()[mode], notches);
                    } else {
                        TrainStateManager.configureController(train, TrainControllerState.Type.values()[type],
                            acceleration, TrainControllerState.NotchMode.values()[mode], notches);
                    }
                    if (includesAfb) {
                        TrainStateManager.configureAfb(train, afbFitted);
                    }
                    if (includesMaxSpeed) TrainStateManager.configureMaxSpeed(train, maxSpeed);
                    if (includesPhysics) {
                        TrainStateManager.get(train).controller().configureRealbuildPhysics(physics);
                        Create.RAILWAYS.markTracksDirty();
                    }
                    sendResult(player, request, trainId, SUCCESS, train);
                    TrainControlNetworking.broadcastState(server, train);
                }
            });
        });
    }

    private static Train resolveStationTrain(ServerPlayerEntity player, BlockPos pos, UUID trainId) {
        ServerWorld world = player.getServerWorld();
        if (player.isSpectator() || !world.isChunkLoaded(pos)
                || player.squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)
                    > MAX_DISTANCE_SQUARED
                || !world.canPlayerModifyAt(player, pos)
                || !(world.getBlockEntity(pos) instanceof StationBlockEntity stationBlock)) {
            return null;
        }
        GlobalStation station = stationBlock.getStation();
        Train train = station == null ? null : station.getPresentTrain();
        return train != null && !train.invalid && train.id.equals(trainId)
            && Create.RAILWAYS.trains.get(train.id) == train ? train : null;
    }

    private static void sendResult(ServerPlayerEntity player, int request, UUID trainId, int status, Train train) {
        if (!ServerPlayNetworking.canSend(player, RESULT)) return;
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeVarInt(request);
        packet.writeUuid(trainId);
        packet.writeVarInt(status);
        if (status == SUCCESS) {
            packet.writeNbt(TrainStateManager.get(train).controller().writeNbt());
        }
        ServerPlayNetworking.send(player, RESULT, packet);
    }
}
