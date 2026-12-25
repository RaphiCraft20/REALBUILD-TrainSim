package de.raphi.create_trainsim.spawning;

import com.simibubi.create.AllPackets;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TrainPacket;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import de.raphi.create_trainsim.controller.TrainControlNetworking;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.Realism.Interfaces.ITrainInterface;
import net.Realism.RNetworking;
import net.Realism.network.TrainSettingsUpdatePacket;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public final class TrainSpawnNetworking {
    public static final Identifier LIST = id("train_library");
    public static final Identifier CATALOG = id("train_catalog");
    public static final Identifier SCAN = id("train_scan");
    public static final Identifier SAVE = id("train_template_save");
    public static final Identifier PREPARE = id("train_prepare");
    public static final Identifier PREVIEW = id("train_preview");
    public static final Identifier MODEL_REQUEST = id("train_model_request");
    public static final Identifier MODEL_DATA = id("train_model_data");
    public static final int MODEL_CHUNK_SIZE = 24 * 1024;
    public static final int MAX_MODEL_BYTES = 9 * 1024 * 1024;
    public static final Identifier SPAWN = id("train_spawn");
    public static final Identifier FEEDBACK = id("train_spawn_feedback");
    public static final Item SCANNING_SCHEDULE = new Item(new Item.Settings().maxCount(1));
    private static final Map<ServerPlayerEntity, Integer> LAST_REQUEST = new WeakHashMap<>();
    private static final Map<ServerPlayerEntity, Integer> LAST_MODEL_REQUEST = new WeakHashMap<>();

    private TrainSpawnNetworking() {
    }

    private static Identifier id(String path) {
        return new Identifier("create_trainsim", path);
    }

    public static boolean privileged(ServerPlayerEntity player) {
        return player.isCreative() || player.hasPermissionLevel(2);
    }

    private static boolean allowed(ServerPlayerEntity player) {
        return !player.isSpectator() && (privileged(player)
            || TrainSpawnConfig.MODE.get() == TrainSpawnConfig.Mode.SURVIVAL_MATERIALS
                && player.getAbilities().allowModifyWorld);
    }

    private static boolean begin(ServerPlayerEntity player) {
        return begin(player, true);
    }

    private static boolean begin(ServerPlayerEntity player, boolean requireSpawnPermission) {
        if (player.isDisconnected()) return false;
        if (requireSpawnPermission && !allowed(player)) {
            feedback(player, "not_allowed", false);
            return false;
        }
        int now = player.getServer().getTicks();
        Integer previous = LAST_REQUEST.get(player);
        if (previous != null && now - previous < 5) {
            feedback(player, "busy", false);
            return false;
        }
        LAST_REQUEST.put(player, now);
        return true;
    }

    public static void register() {
        TrainSpawnConfig.register();
        TrainDeletionNetworking.register();
        TrainLibraryAdminNetworking.register();
        Registry.register(Registries.ITEM, id("train_schematic"), SCANNING_SCHEDULE);
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> entries.add(SCANNING_SCHEDULE));
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!player.getStackInHand(hand).isOf(SCANNING_SCHEDULE)
                    || !(entity instanceof CarriageContraptionEntity carriage)) return ActionResult.PASS;
            if (world.isClient) return ActionResult.SUCCESS;
            scan((ServerPlayerEntity) player, carriage.getId());
            return ActionResult.SUCCESS;
        });
        ServerPlayNetworking.registerGlobalReceiver(LIST, (server, player, handler, buffer, sender) ->
            server.execute(() -> {
                if (begin(player, false)) sendCatalog(player);
            }));
        ServerPlayNetworking.registerGlobalReceiver(SAVE, (server, player, handler, buffer, sender) -> {
            int entity = buffer.readVarInt();
            UUID trainId = buffer.readUuid();
            String name = buffer.readString(TrainTemplate.MAX_TEXT);
            String category = buffer.readString(TrainTemplate.MAX_TEXT);
            String trainClass = buffer.readString(TrainTemplate.MAX_TEXT);
            String carriages = buffer.readString(TrainTemplate.MAX_TEXT);
            String livery = buffer.readString(TrainTemplate.MAX_TEXT);
            server.execute(() -> {
                if (!begin(player)) return;
                Train train = resolve(player, entity, trainId);
                if (train == null || !holdingSchedule(player)) {
                    feedback(player, "scan_unavailable", false);
                    return;
                }
                TrainTemplateStore store = TrainTemplateStore.get(server);
                if (store.all().size() >= TrainTemplateStore.LIMIT) {
                    feedback(player, "library_full", false);
                    return;
                }
                try {
                    TrainTemplate metadata = new TrainTemplate(UUID.randomUUID(), player.getUuid(), name,
                        category, trainClass, carriages, livery, new NbtCompound());
                    if (store.hasLabels(metadata.labels(), null)) {
                        feedback(player, "duplicate", false);
                        return;
                    }
                    NbtCompound data = TrainTemplateCapture.capture(train, player.getServerWorld());
                    store.add(new TrainTemplate(metadata.id(), metadata.author(), metadata.name(), metadata.category(),
                        metadata.trainClass(), metadata.carriages(), metadata.livery(), data));
                    feedback(player, "saved", true);
                    broadcastCatalog(server);
                } catch (IllegalArgumentException exception) {
                    String reason = exception.getMessage();
                    feedback(player, reason != null && List.of("scan_unavailable", "too_large", "subcontraptions", "unsupported_material", "unsafe_storage")
                        .contains(reason) ? reason : "invalid", false);
                }
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(PREPARE, (server, player, handler, buffer, sender) -> {
            UUID id = buffer.readUuid();
            server.execute(() -> {
                if (!begin(player, false)) return;
                TrainTemplate template = TrainTemplateStore.get(server).find(id);
                if (template == null) {
                    feedback(player, "unavailable", false);
                    return;
                }
                PacketByteBuf packet = PacketByteBufs.create();
                packet.writeUuid(id);
                packet.writeNbt(template.preview());
                if (packet.readableBytes() > 1_000_000) {
                    packet.release();
                    feedback(player, "too_large", false);
                    return;
                }
                ServerPlayNetworking.send(player, PREVIEW, packet);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(MODEL_REQUEST, (server, player, handler, buffer, sender) -> {
            int request = buffer.readVarInt();
            UUID id = buffer.readUuid();
            server.execute(() -> {
                if (player.isDisconnected()) return;
                int now = server.getTicks();
                Integer previous = LAST_MODEL_REQUEST.get(player);
                if (previous != null && now - previous < 5) {
                    sendModelError(player, request, id, "busy");
                    return;
                }
                LAST_MODEL_REQUEST.put(player, now);
                TrainTemplate template = TrainTemplateStore.get(server).find(id);
                if (template == null) {
                    sendModelError(player, request, id, "unavailable");
                    return;
                }
                try {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    NbtIo.writeCompressed(template.modelPreview(), bytes);
                    byte[] data = bytes.toByteArray();
                    if (data.length > MAX_MODEL_BYTES) {
                        sendModelError(player, request, id, "too_large");
                        return;
                    }
                    for (int offset = 0; offset < data.length; offset += MODEL_CHUNK_SIZE) {
                        int end = Math.min(data.length, offset + MODEL_CHUNK_SIZE);
                        PacketByteBuf packet = PacketByteBufs.create();
                        packet.writeVarInt(request);
                        packet.writeUuid(id);
                        packet.writeVarInt(data.length);
                        packet.writeVarInt(offset);
                        packet.writeByteArray(Arrays.copyOfRange(data, offset, end));
                        ServerPlayNetworking.send(player, MODEL_DATA, packet);
                    }
                } catch (IOException exception) {
                    Create.LOGGER.error("Could not encode train library model {}", id, exception);
                    sendModelError(player, request, id, "unavailable");
                }
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(SPAWN, (server, player, handler, buffer, sender) -> {
            UUID id = buffer.readUuid();
            BlockPos pos = buffer.readBlockPos();
            BezierTrackPointLocation bezier = buffer.readBoolean()
                ? new BezierTrackPointLocation(buffer.readBlockPos(), buffer.readVarInt()) : null;
            boolean direction = buffer.readBoolean();
            Vec3d look = new Vec3d(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
            server.execute(() -> spawn(player, id, pos, bezier, direction, look));
        });
    }

    private static void sendModelError(ServerPlayerEntity player, int request, UUID id, String error) {
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeVarInt(request);
        packet.writeUuid(id);
        packet.writeVarInt(0);
        packet.writeString(error, 64);
        ServerPlayNetworking.send(player, MODEL_DATA, packet);
    }

    private static void sendCatalog(ServerPlayerEntity player) {
        NbtList list = new NbtList();
        TrainTemplateStore.get(player.getServer()).all().forEach(template -> list.add(template.write(false)));
        NbtCompound tag = new NbtCompound();
        tag.put("Templates", list);
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeBoolean(privileged(player));
        packet.writeNbt(tag);
        packet.writeBoolean(allowed(player));
        ServerPlayNetworking.send(player, CATALOG, packet);
    }

    public static void broadcastCatalog(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (ServerPlayNetworking.canSend(player, CATALOG)) sendCatalog(player);
        }
    }

    public static void scan(ServerPlayerEntity player, int entityId) {
        if (!begin(player) || !holdingSchedule(player)) return;
        Train train = resolve(player, entityId, null);
        if (train == null) {
            feedback(player, "scan_unavailable", false);
            return;
        }
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeVarInt(entityId);
        packet.writeUuid(train.id);
        String name = train.name.getString();
        packet.writeString(name.substring(0, Math.min(256, name.length())), 256);
        packet.writeVarInt(train.carriages.size());
        ServerPlayNetworking.send(player, SCAN, packet);
    }

    private static boolean holdingSchedule(ServerPlayerEntity player) {
        return player.getMainHandStack().isOf(SCANNING_SCHEDULE)
            || player.getOffHandStack().isOf(SCANNING_SCHEDULE);
    }

    private static Train resolve(ServerPlayerEntity player, int entityId, UUID expected) {
        if (!(player.getServerWorld().getEntityById(entityId) instanceof CarriageContraptionEntity entity)
                || entity.isRemoved() || entity.getCarriage() == null
                || !entity.getBoundingBox().expand(8).contains(player.getPos())
                || !player.getServerWorld().canPlayerModifyAt(player, entity.getBlockPos())) return null;
        Train train = entity.getCarriage().train;
        return train != null && !train.invalid && (expected == null || train.id.equals(expected))
            && (privileged(player) || player.getUuid().equals(train.owner))
            && Create.RAILWAYS.trains.get(train.id) == train ? train : null;
    }

    private static void spawn(ServerPlayerEntity player, UUID id, BlockPos pos, BezierTrackPointLocation bezier,
            boolean direction, Vec3d look) {
        if (!begin(player)) return;
        TrainTemplate template = TrainTemplateStore.get(player.getServer()).find(id);
        if (template == null) {
            feedback(player, "unavailable", false);
            return;
        }
        if (!Double.isFinite(look.lengthSquared()) || look.lengthSquared() < 0.9 || look.lengthSquared() > 1.1
                || !player.getEyePos().isInRange(Vec3d.ofCenter(pos), bezier == null ? 8 : 32)
                || !player.getServerWorld().isChunkLoaded(pos)
                || !player.getServerWorld().canPlayerModifyAt(player, pos) || player.hasVehicle()) {
            feedback(player, "invalid_placement", false);
            return;
        }
        List<ItemStack> payment = privileged(player) ? List.of()
            : TrainSpawnMaterials.payment(player.getInventory(), template.data());
        if (payment == null) {
            feedback(player, "missing_materials", false);
            return;
        }
        FrontAnchoredTrain train = template.create(player.getUuid());
        if (!train.place(player.getServerWorld(), pos, bezier, direction, look, true)
                || !train.place(player.getServerWorld(), pos, bezier, direction, look, false)) {
            feedback(player, "invalid_placement", false);
            return;
        }
        boolean[] valid = { true };
        train.forEachTravellingPoint(point -> {
            BlockPos location = BlockPos.ofFloored(point.getPosition(train.graph));
            if (!player.getServerWorld().isChunkLoaded(location)
                    || !player.getServerWorld().canPlayerModifyAt(player, location)
                    || !player.getServerWorld().getWorldBorder().contains(location)) valid[0] = false;
        });
        if (!valid[0]) {
            feedback(player, "invalid_placement", false);
            return;
        }
        Create.RAILWAYS.addTrain(train);
        AllPackets.getChannel().sendToClientsInServer(new TrainPacket(train, true), player.getServer());
        for (Carriage carriage : train.carriages) carriage.manageEntities(player.getServerWorld());
        if (train.invalid || train.carriages.stream().anyMatch(carriage -> carriage.anyAvailableEntity() == null)) {
            for (Carriage carriage : train.carriages) carriage.forEachPresentEntity(entity -> entity.discard());
            Create.RAILWAYS.removeTrain(train.id);
            AllPackets.getChannel().sendToClientsInServer(new TrainPacket(train, false), player.getServer());
            Create.RAILWAYS.markTracksDirty();
            feedback(player, "invalid_placement", false);
            return;
        }
        if (!payment.isEmpty()) {
            for (int i = 0; i < payment.size(); i++) player.getInventory().main.set(i, payment.get(i));
            player.getInventory().markDirty();
            player.currentScreenHandler.sendContentUpdates();
        }
        Create.RAILWAYS.markTracksDirty();
        RNetworking.sendToAll(new TrainSettingsUpdatePacket(
            ((ITrainInterface) (Train) train).realism$getSettings(), train.id));
        TrainControlNetworking.broadcastState(player.getServer(), train);
        feedback(player, "spawned", true);
    }

    static void feedback(ServerPlayerEntity player, String key, boolean success) {
        player.sendMessage(Text.translatable("message.create_trainsim.spawn." + key), false);
        if (!ServerPlayNetworking.canSend(player, FEEDBACK)) return;
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeString(key);
        packet.writeBoolean(success);
        ServerPlayNetworking.send(player, FEEDBACK, packet);
    }
}
