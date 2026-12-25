package de.raphi.create_trainsim.controller;

import com.simibubi.create.content.trains.entity.Train;
import de.raphi.create_trainsim.mainswitch.MainSwitchNetworking;
import de.raphi.create_trainsim.mainswitch.TrainStateManager;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

public final class TrainControlNetworking {
    public static final Identifier COMMAND = new Identifier("create_trainsim", "controller_command");
    public static final Identifier CONFIGURE = new Identifier("create_trainsim", "controller_configure");
    public static final Identifier QUERY = new Identifier("create_trainsim", "controller_query");
    public static final Identifier STATE = new Identifier("create_trainsim", "controller_state");
    public static final Identifier REJECTED = new Identifier("create_trainsim", "controller_rejected");

    private TrainControlNetworking() {
    }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(COMMAND, (server, player, handler, buffer, sender) -> {
            int entity = buffer.readVarInt();
            BlockPos controls = buffer.readBlockPos();
            int command = buffer.readVarInt();
            Long pressId = buffer.isReadable() ? buffer.readVarLong() : null;
            TrainControllerState.Command[] commands = TrainControllerState.Command.values();
            if (command < 0 || command >= commands.length) return;
            server.execute(() -> {
                Train train = resolve(player, entity, controls);
                if (train == null) return;
                TrainControllerState.Command action = commands[command];
                TrainControllerState.Rejection rejection = TrainStateManager.applyControllerCommand(train, action);
                if (rejection != TrainControllerState.Rejection.NONE && ServerPlayNetworking.canSend(player, REJECTED)) {
                    PacketByteBuf result = PacketByteBufs.create();
                    result.writeUuid(train.id);
                    result.writeVarInt(rejection.ordinal());
                    if (pressId != null) result.writeVarLong(pressId);
                    ServerPlayNetworking.send(player, REJECTED, result);
                }
                broadcastState(server, train);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(CONFIGURE, (server, player, handler, buffer, sender) -> {
            int entity = buffer.readVarInt();
            BlockPos controls = buffer.readBlockPos();
            int type = buffer.readVarInt();
            double acceleration = buffer.readDouble();
            int mode = buffer.readVarInt();
            int notches = buffer.readVarInt();
            TrainControllerState.Type[] types = TrainControllerState.Type.values();
            TrainControllerState.NotchMode[] modes = TrainControllerState.NotchMode.values();
            if (!validConfiguration(type, acceleration, mode, notches)) return;
            server.execute(() -> {
                Train train = resolve(player, entity, controls);
                if (train == null) return;
                TrainStateManager.configureController(train, types[type], acceleration, modes[mode], notches);
                broadcastState(server, train);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(QUERY, (server, player, handler, buffer, sender) -> {
            int entity = buffer.readVarInt();
            BlockPos controls = buffer.readBlockPos();
            server.execute(() -> {
                Train train = resolve(player, entity, controls);
                if (train != null) sendState(player, train);
            });
        });
    }

    public static boolean validConfiguration(int type, double acceleration, int mode, int notches) {
        return type >= 0 && type < TrainControllerState.Type.values().length
            && mode >= 0 && mode < TrainControllerState.NotchMode.values().length
            && Double.isFinite(acceleration)
            && acceleration >= TrainControllerState.MIN_ACCELERATION
            && acceleration <= TrainControllerState.MAX_ACCELERATION
            && notches >= 1 && notches <= TrainControllerState.MAX_NOTCHES;
    }

    public static boolean validConfiguration(int type, double acceleration, double brakeDeceleration,
            int mode, int notches) {
        return validConfiguration(type, acceleration, mode, notches)
            && Double.isFinite(brakeDeceleration)
            && brakeDeceleration >= TrainControllerState.MIN_BRAKE_DECELERATION
            && brakeDeceleration <= TrainControllerState.MAX_BRAKE_DECELERATION;
    }

    private static Train resolve(ServerPlayerEntity player, int entity, BlockPos controls) {
        return player.isDisconnected() ? null : MainSwitchNetworking.controlledTrain(player, entity, controls);
    }

    public static void broadcastState(MinecraftServer server, Train train) {
        broadcastState(server, train, false);
    }

    private static void broadcastState(MinecraftServer server, Train train, boolean emergency) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            sendState(player, train, emergency);
        }
    }

    private static void sendState(ServerPlayerEntity player, Train train) {
        sendState(player, train, false);
    }

    private static void sendState(ServerPlayerEntity player, Train train, boolean emergency) {
        if (!ServerPlayNetworking.canSend(player, STATE)) return;
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeUuid(train.id);
        packet.writeNbt(TrainStateManager.get(train).writeNetworkNbt());
        packet.writeBoolean(emergency);
        ServerPlayNetworking.send(player, STATE, packet);
    }
}
