package de.raphi.create_trainsim.spawning;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.simibubi.create.AllPackets;
import com.simibubi.create.Create;
import com.simibubi.create.content.contraptions.ContraptionHandlerClient;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TrainPacket;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.command.argument.GameProfileArgumentType;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

public final class TrainDeletionNetworking {
    public static final Identifier MODE = new Identifier("create_trainsim", "train_delete_mode");
    public static final Identifier DELETE = new Identifier("create_trainsim", "train_delete");
    private static final Map<ServerPlayerEntity, Integer> LAST_REQUEST = new WeakHashMap<>();

    private TrainDeletionNetworking() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(CommandManager.literal("trainsim")
                .then(CommandManager.literal("delete-admin")
                    .requires(source -> source.hasPermissionLevel(2))
                    .then(CommandManager.literal("add")
                        .then(CommandManager.argument("player", GameProfileArgumentType.gameProfile())
                            .executes(context -> updateAllowlist(context, true))))
                    .then(CommandManager.literal("remove")
                        .then(CommandManager.argument("player", GameProfileArgumentType.gameProfile())
                            .executes(context -> updateAllowlist(context, false))))
                    .then(CommandManager.literal("list").executes(context -> {
                        Map<UUID, String> entries = TrainDeletionAllowlist.get(context.getSource().getServer()).entries();
                        String names = entries.entrySet().stream().sorted(Map.Entry.comparingByValue())
                            .map(entry -> entry.getValue() + " (" + entry.getKey() + ")")
                            .collect(Collectors.joining(", "));
                        context.getSource().sendFeedback(() -> Text.translatable(
                            "commands.create_trainsim.delete_admin.list", entries.size(), names), false);
                        return entries.size();
                    })))));
        ServerPlayNetworking.registerGlobalReceiver(MODE, (server, player, handler, buffer, sender) ->
            server.execute(() -> {
                boolean allowed = authorize(player);
                PacketByteBuf packet = PacketByteBufs.create();
                packet.writeBoolean(allowed);
                ServerPlayNetworking.send(player, MODE, packet);
            }));
        ServerPlayNetworking.registerGlobalReceiver(DELETE, (server, player, handler, buffer, sender) -> {
            int entity = buffer.readVarInt();
            UUID train = buffer.readUuid();
            BlockPos localPos = buffer.readBlockPos();
            server.execute(() -> delete(player, entity, train, localPos));
        });
    }

    private static int updateAllowlist(CommandContext<ServerCommandSource> context, boolean add)
            throws CommandSyntaxException {
        TrainDeletionAllowlist allowlist = TrainDeletionAllowlist.get(context.getSource().getServer());
        int changed = 0;
        for (GameProfile profile : GameProfileArgumentType.getProfileArgument(context, "player")) {
            boolean updated = add ? allowlist.add(profile.getId(), profile.getName()) : allowlist.remove(profile.getId());
            if (updated) changed++;
            String result = add ? updated ? "added" : "already_added" : updated ? "removed" : "not_added";
            context.getSource().sendFeedback(() -> Text.translatable(
                "commands.create_trainsim.delete_admin." + result, profile.getName()), true);
        }
        return changed;
    }

    private static boolean authorize(ServerPlayerEntity player) {
        if (player.isDisconnected()) return false;
        if (!TrainDeletionAllowlist.get(player.getServer()).contains(player.getUuid())) {
            TrainSpawnNetworking.feedback(player, "delete_not_allowed", false);
            return false;
        }
        if (player.isSpectator() || player.hasVehicle()) {
            TrainSpawnNetworking.feedback(player, "delete_unavailable", false);
            return false;
        }
        return true;
    }

    public static void delete(ServerPlayerEntity player, int entityId, UUID expected, BlockPos localPos) {
        if (!authorize(player)) return;
        int now = player.getServer().getTicks();
        Integer previous = LAST_REQUEST.get(player);
        if (previous != null && now - previous < 5) {
            TrainSpawnNetworking.feedback(player, "busy", false);
            return;
        }
        LAST_REQUEST.put(player, now);
        if (!(player.getServerWorld().getEntityById(entityId) instanceof CarriageContraptionEntity entity)
                || entity.isRemoved() || entity.getCarriage() == null || entity.getContraption() == null
                || !isTargeted(player, entity, localPos)) {
            TrainSpawnNetworking.feedback(player, "delete_target", false);
            return;
        }
        Train train = entity.getCarriage().train;
        if (train == null || train.invalid || !train.id.equals(expected) || Create.RAILWAYS.trains.get(expected) != train) {
            TrainSpawnNetworking.feedback(player, "delete_target", false);
            return;
        }
        train.navigation.cancelNavigation();
        if (train.getCurrentStation() != null) train.getCurrentStation().cancelReservation(train);
        train.invalid = true;
        train.carriages.forEach(carriage -> carriage.forEachPresentEntity(car -> {
            car.stopControlling(BlockPos.ORIGIN);
            car.removeAllPassengers();
            car.discard();
        }));
        Create.RAILWAYS.removeTrain(train.id);
        Create.RAILWAYS.signalEdgeGroups.values().forEach(group -> group.trains.remove(train));
        AllPackets.getChannel().sendToClientsInServer(new TrainPacket(train, false), player.getServer());
        Create.RAILWAYS.markTracksDirty();
        TrainSpawnNetworking.feedback(player, "deleted", true);
    }

    private static boolean isTargeted(ServerPlayerEntity player, CarriageContraptionEntity entity, BlockPos localPos) {
        Vec3d origin = player.getEyePos();
        Vec3d end = origin.add(player.getRotationVector().multiply(8));
        // This Create helper is common-side despite its containing class's name.
        BlockHitResult hit = ContraptionHandlerClient.rayTraceContraption(origin, end, entity);
        if (hit == null || !hit.getBlockPos().equals(localPos)) return false;
        Vec3d globalHit = entity.toGlobalVector(hit.getPos(), 1);
        BlockHitResult obstruction = player.getServerWorld().raycast(new RaycastContext(
            origin, globalHit, RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));
        return obstruction.getType() == HitResult.Type.MISS
            || origin.squaredDistanceTo(obstruction.getPos()) + 0.01 >= origin.squaredDistanceTo(globalHit);
    }
}
