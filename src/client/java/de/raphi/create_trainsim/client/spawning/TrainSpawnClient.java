package de.raphi.create_trainsim.client.spawning;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.ContraptionHandlerClient;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.TrainRelocator;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import com.simibubi.create.content.trains.track.TrackBlockOutline;
import de.raphi.create_trainsim.mixin.client.TrainRelocatorAccessor;
import de.raphi.create_trainsim.spawning.FrontAnchoredTrain;
import de.raphi.create_trainsim.spawning.TrainDeletionNetworking;
import de.raphi.create_trainsim.spawning.TrainLibraryAdminNetworking;
import de.raphi.create_trainsim.spawning.TrainSpawnNetworking;
import de.raphi.create_trainsim.spawning.TrainTemplate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public final class TrainSpawnClient {
    public static final String LANG = "screen.create_trainsim.spawn.";
    private static KeyBinding menuKey;
    private static FrontAnchoredTrain preview;
    private static UUID templateId;
    private static World placementWorld;
    private static boolean valid;
    private static boolean awaiting;
    private static boolean suppressAttack;
    private static boolean deleting;
    private static CarriageContraptionEntity deletionTarget;
    private static BlockPos deletionPos;
    private static long sentAt;
    private static BlockPos target;
    private static BezierTrackPointLocation bezier;
    private static boolean direction;
    private static Vec3d look;

    private TrainSpawnClient() {
    }

    public static void register() {
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.create_trainsim.train_menu",
            InputUtil.Type.KEYSYM, InputUtil.UNKNOWN_KEY.getCode(), "category.create_trainsim.controls"));
        ClientPlayNetworking.registerGlobalReceiver(TrainSpawnNetworking.SCAN, (client, handler, buffer, sender) -> {
            int entity = buffer.readVarInt();
            UUID train = buffer.readUuid();
            String name = buffer.readString(256);
            int count = buffer.readVarInt();
            client.execute(() -> {
                cancel();
                client.setScreen(new TrainScanScreen(entity, train, name, count));
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(TrainSpawnNetworking.CATALOG, (client, handler, buffer, sender) -> {
            boolean free = buffer.readBoolean();
            NbtCompound data = buffer.readNbt();
            // Older catalog packets do not include the trailing placement-permission flag.
            boolean canSpawn = !buffer.isReadable() || buffer.readBoolean();
            client.execute(() -> {
                if (!(client.currentScreen instanceof TrainCatalogScreen screen) || data == null) return;
                screen.receive(readTemplates(data), free, canSpawn);
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(TrainLibraryAdminNetworking.CATALOG,
            (client, handler, buffer, sender) -> {
                int request = buffer.readVarInt();
                boolean open = buffer.readBoolean();
                NbtCompound data = buffer.readNbt();
                client.execute(() -> {
                    if (data == null) return;
                    List<TrainTemplate> templates = readTemplates(data);
                    if (open) {
                        cancel();
                        client.setScreen(new TrainAdminScreen(templates));
                    } else if (client.currentScreen instanceof TrainAdminScreen screen) {
                        screen.receive(request, templates);
                    } else if (client.currentScreen instanceof TrainScanScreen screen) {
                        screen.adminCatalog(request, templates);
                    }
                });
            });
        ClientPlayNetworking.registerGlobalReceiver(TrainLibraryAdminNetworking.RESULT,
            (client, handler, buffer, sender) -> {
                int request = buffer.readVarInt();
                String key = buffer.readString(64);
                boolean success = buffer.readBoolean();
                client.execute(() -> {
                    if (client.currentScreen instanceof TrainAdminScreen screen) screen.feedback(request, key, success);
                    else if (client.currentScreen instanceof TrainScanScreen screen) screen.adminFeedback(request, key, success);
                });
            });
        ClientPlayNetworking.registerGlobalReceiver(TrainSpawnNetworking.PREVIEW, (client, handler, buffer, sender) -> {
            UUID id = buffer.readUuid();
            NbtCompound data = buffer.readNbt();
            client.execute(() -> {
                if (data != null && client.currentScreen instanceof TrainCatalogScreen screen) screen.preview(id, data);
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(TrainSpawnNetworking.MODEL_DATA, (client, handler, buffer, sender) -> {
            int request = buffer.readVarInt();
            UUID id = buffer.readUuid();
            int total = buffer.readVarInt();
            if (total == 0) {
                String error = buffer.readString(64);
                client.execute(() -> {
                    if (client.currentScreen instanceof TrainCatalogScreen screen) screen.modelError(request, id, error);
                });
            } else {
                int offset = buffer.readVarInt();
                byte[] chunk = buffer.readByteArray(TrainSpawnNetworking.MODEL_CHUNK_SIZE);
                client.execute(() -> {
                    if (client.currentScreen instanceof TrainCatalogScreen screen) {
                        screen.modelChunk(request, id, total, offset, chunk);
                    }
                });
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(TrainSpawnNetworking.FEEDBACK, (client, handler, buffer, sender) -> {
            String key = buffer.readString(64);
            boolean success = buffer.readBoolean();
            client.execute(() -> {
                if (client.currentScreen instanceof TrainScanScreen screen) screen.scanFeedback(key, success);
                if (client.currentScreen instanceof TrainCatalogScreen screen) screen.feedback(key);
                if (awaiting) {
                    awaiting = false;
                    if (success || deleting && key.equals("delete_not_allowed")) cancel();
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(TrainDeletionNetworking.MODE, (client, handler, buffer, sender) -> {
            boolean allowed = buffer.readBoolean();
            client.execute(() -> {
                if (!allowed || !(client.currentScreen instanceof TrainRadialScreen)
                        || client.player == null || client.world == null) return;
                if (TrainRelocator.isRelocating()) {
                    client.player.sendMessage(text("finish_relocation"), false);
                    return;
                }
                cancel();
                deleting = true;
                placementWorld = client.world;
                suppressAttack = false;
                client.setScreen(null);
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> cancel());
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menuKey.wasPressed()) {
                if (preview != null || deleting) cancel();
                else if (client.player != null && client.currentScreen == null) client.setScreen(new TrainRadialScreen());
            }
            if (preview == null && !deleting) return;
            if (client.world != placementWorld || client.player == null || client.player.isSpectator()
                    || client.player.hasVehicle() || client.currentScreen != null || TrainRelocator.isRelocating()) {
                cancel();
                return;
            }
            if (awaiting && System.nanoTime() - sentAt > 10_000_000_000L) {
                awaiting = false;
                client.player.sendMessage(Text.translatable(LANG + "timeout"), false);
            }
            if (deleting) updateDeletionTarget(client);
            else updateTarget(client);
        });
        HudRenderCallback.EVENT.register((context, tickDelta) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (preview == null && !deleting) return;
            Text text = Text.translatable(LANG + (deleting
                ? awaiting ? "deleting" : deletionTarget != null ? "delete_hint" : "delete_aim"
                : awaiting ? "spawning" : valid ? "place_hint" : "invalid_hint"));
            var lines = client.textRenderer.wrapLines(text, context.getScaledWindowWidth() - 20);
            int y = context.getScaledWindowHeight() - 65 - (lines.size() - 1) * client.textRenderer.fontHeight;
            for (var line : lines) {
                context.drawCenteredTextWithShadow(client.textRenderer, line,
                    context.getScaledWindowWidth() / 2, y, !deleting && valid ? 0x95CD41 : 0xEA5C2B);
                y += client.textRenderer.fontHeight;
            }
        });
    }

    public static Text text(String key) {
        return Text.translatable(LANG + key);
    }

    private static List<TrainTemplate> readTemplates(NbtCompound data) {
        NbtList list = data.getList("Templates", NbtElement.COMPOUND_TYPE);
        List<TrainTemplate> templates = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) templates.add(TrainTemplate.read(list.getCompound(i)));
        return templates;
    }

    static void requestDeletion() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!ClientPlayNetworking.canSend(TrainDeletionNetworking.MODE)) {
            if (client.player != null) client.player.sendMessage(
                Text.translatable("message.create_trainsim.spawn.unavailable"), false);
            return;
        }
        ClientPlayNetworking.send(TrainDeletionNetworking.MODE, PacketByteBufs.create());
    }

    static void start(TrainTemplate template, NbtCompound data) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) return;
        if (TrainRelocator.isRelocating()) {
            client.player.sendMessage(text("finish_relocation"), false);
            return;
        }
        preview = new TrainTemplate(template.id(), template.author(), template.name(), template.category(),
            template.trainClass(), template.carriages(), template.livery(), data).create(client.player.getUuid());
        templateId = template.id();
        placementWorld = client.world;
        awaiting = false;
        suppressAttack = false;
        client.setScreen(null);
    }

    private static void updateTarget(MinecraftClient client) {
        target = null;
        bezier = null;
        valid = false;
        if (!(client.crosshairTarget instanceof BlockHitResult hit)) return;
        target = hit.getBlockPos();
        look = client.player.getRotationVec(1);
        TrackBlockOutline.BezierPointSelection curve = TrackBlockOutline.result;
        if (curve != null) {
            target = curve.blockEntity().getPos();
            bezier = curve.loc();
        }
        direction = curve != null && look.dotProduct(curve.direction()) < 0;
        TrainRelocatorAccessor.createTrainsim$setVisualisation(null);
        valid = preview.place(client.world, target, bezier, direction, look, true);
        List<Vec3d> points = TrainRelocatorAccessor.createTrainsim$getVisualisation();
        if (points == null) return;
        for (int i = 0; i < points.size() - 1; i++) {
            TrainRelocator.visualise(preview, i, points.get(i), points.get(i + 1), valid);
        }
    }

    private static void updateDeletionTarget(MinecraftClient client) {
        deletionTarget = null;
        deletionPos = null;
        var ray = ContraptionHandlerClient.getRayInputs(client.player);
        Vec3d origin = ray.getFirst();
        Vec3d end = ray.getSecond();
        if (origin.squaredDistanceTo(end) > 64) end = origin.add(end.subtract(origin).normalize().multiply(8));
        Box bounds = new Box(origin, end).expand(1);
        double nearest = Double.MAX_VALUE;
        AbstractContraptionEntity selected = null;
        for (AbstractContraptionEntity entity : client.world.getEntitiesByClass(
                AbstractContraptionEntity.class, bounds, candidate -> candidate.isAlive() && candidate.getContraption() != null)) {
            BlockHitResult hit = ContraptionHandlerClient.rayTraceContraption(origin, end, entity);
            if (hit == null) continue;
            double distance = origin.squaredDistanceTo(entity.toGlobalVector(hit.getPos(), 1));
            if (distance >= nearest) continue;
            nearest = distance;
            selected = entity;
            deletionPos = hit.getBlockPos();
        }
        if (selected instanceof CarriageContraptionEntity carriage && carriage.getCarriage() != null
                && carriage.getCarriage().train != null) deletionTarget = carriage;
    }

    public static boolean use() {
        if (preview == null && !deleting) return false;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.player.isSneaking()) {
            cancel();
            return true;
        }
        if (awaiting) return true;
        if (deleting) {
            updateDeletionTarget(client);
            if (deletionTarget == null) return true;
            PacketByteBuf packet = PacketByteBufs.create();
            packet.writeVarInt(deletionTarget.getId());
            packet.writeUuid(deletionTarget.getCarriage().train.id);
            packet.writeBlockPos(deletionPos);
            ClientPlayNetworking.send(TrainDeletionNetworking.DELETE, packet);
            awaiting = true;
            sentAt = System.nanoTime();
            return true;
        }
        updateTarget(client);
        if (!valid || target == null) return true;
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeUuid(templateId);
        packet.writeBlockPos(target);
        packet.writeBoolean(bezier != null);
        if (bezier != null) {
            packet.writeBlockPos(bezier.curveTarget());
            packet.writeVarInt(bezier.segment());
        }
        packet.writeBoolean(direction);
        packet.writeDouble(look.x);
        packet.writeDouble(look.y);
        packet.writeDouble(look.z);
        ClientPlayNetworking.send(TrainSpawnNetworking.SPAWN, packet);
        awaiting = true;
        sentAt = System.nanoTime();
        return true;
    }

    public static boolean cancel() {
        boolean active = preview != null || deleting;
        if (active) {
            suppressAttack = MinecraftClient.getInstance().options.attackKey.isPressed();
            TrainRelocatorAccessor.createTrainsim$setVisualisation(null);
            TrainRelocatorAccessor.createTrainsim$setLastHoveredPos(null);
        }
        preview = null;
        deleting = false;
        deletionTarget = null;
        deletionPos = null;
        placementWorld = null;
        templateId = null;
        target = null;
        awaiting = false;
        valid = false;
        return active;
    }

    public static boolean suppressBreaking() {
        if (!MinecraftClient.getInstance().options.attackKey.isPressed()) suppressAttack = false;
        return preview != null || deleting || suppressAttack;
    }
}
