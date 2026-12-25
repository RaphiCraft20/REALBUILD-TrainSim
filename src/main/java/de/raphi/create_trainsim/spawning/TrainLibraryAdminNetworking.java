package de.raphi.create_trainsim.spawning;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public final class TrainLibraryAdminNetworking {
    public static final Identifier LIST = id("train_admin_list");
    public static final Identifier CATALOG = id("train_admin_catalog");
    public static final Identifier EDIT = id("train_admin_edit");
    public static final Identifier REMOVE = id("train_admin_remove");
    public static final Identifier RESULT = id("train_admin_result");
    private static final Map<ServerPlayerEntity, Integer> LAST_REQUEST = new WeakHashMap<>();

    private TrainLibraryAdminNetworking() {
    }

    private static Identifier id(String path) {
        return new Identifier("create_trainsim", path);
    }

    public static boolean allowed(ServerPlayerEntity player) {
        return !player.isDisconnected()
            && TrainDeletionAllowlist.get(player.getServer()).contains(player.getUuid());
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(CommandManager.literal("trainsim")
                .then(CommandManager.literal("admin")
                    .requires(source -> source.getEntity() instanceof ServerPlayerEntity player && allowed(player))
                    .executes(context -> {
                        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                        if (!allowed(player)) {
                            context.getSource().sendError(Text.translatable("message.create_trainsim.spawn.admin_not_allowed"));
                            return 0;
                        }
                        if (!ServerPlayNetworking.canSend(player, CATALOG)) {
                            context.getSource().sendError(Text.translatable("message.create_trainsim.spawn.unavailable"));
                            return 0;
                        }
                        sendCatalog(player, -1, true);
                        return 1;
                    }))));
        ServerPlayNetworking.registerGlobalReceiver(LIST, (server, player, handler, buffer, sender) -> {
            int request = buffer.readVarInt();
            server.execute(() -> {
                if (authorize(player, request)) sendCatalog(player, request, false);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(EDIT, (server, player, handler, buffer, sender) -> {
            int request = buffer.readVarInt();
            UUID id = buffer.readUuid();
            TrainTemplateLabels expected = TrainTemplateLabels.read(buffer);
            TrainTemplateLabels replacement = TrainTemplateLabels.read(buffer);
            server.execute(() -> edit(player, request, id, expected, replacement));
        });
        ServerPlayNetworking.registerGlobalReceiver(REMOVE, (server, player, handler, buffer, sender) -> {
            int request = buffer.readVarInt();
            UUID id = buffer.readUuid();
            TrainTemplateLabels expected = TrainTemplateLabels.read(buffer);
            server.execute(() -> remove(player, request, id, expected));
        });
    }

    private static boolean authorize(ServerPlayerEntity player, int request) {
        if (player.isDisconnected()) return false;
        if (!allowed(player)) {
            result(player, request, "admin_not_allowed", false);
            return false;
        }
        int now = player.getServer().getTicks();
        Integer previous = LAST_REQUEST.get(player);
        if (previous != null && now - previous < 5) {
            result(player, request, "busy", false);
            return false;
        }
        LAST_REQUEST.put(player, now);
        return true;
    }

    public static void edit(ServerPlayerEntity player, int request, UUID id, TrainTemplateLabels expected,
            TrainTemplateLabels replacement) {
        if (!authorize(player, request)) return;
        TrainTemplateStore.Result outcome;
        try {
            outcome = TrainTemplateStore.get(player.getServer()).update(id, expected, replacement);
        } catch (IllegalArgumentException exception) {
            result(player, request, "invalid", false);
            return;
        }
        finish(player, request, outcome, "edited");
    }

    public static void remove(ServerPlayerEntity player, int request, UUID id, TrainTemplateLabels expected) {
        if (!authorize(player, request)) return;
        finish(player, request, TrainTemplateStore.get(player.getServer()).remove(id, expected), "preset_removed");
    }

    private static void finish(ServerPlayerEntity player, int request, TrainTemplateStore.Result outcome, String success) {
        String key = switch (outcome) {
            case SUCCESS -> success;
            case UNAVAILABLE -> "unavailable";
            case CHANGED -> "preset_changed";
            case DUPLICATE -> "duplicate";
        };
        boolean updated = outcome == TrainTemplateStore.Result.SUCCESS;
        result(player, request, key, updated);
        sendCatalog(player, request, false);
        if (updated) TrainSpawnNetworking.broadcastCatalog(player.getServer());
    }

    private static void sendCatalog(ServerPlayerEntity player, int request, boolean open) {
        NbtList list = new NbtList();
        TrainTemplateStore.get(player.getServer()).all().forEach(template -> list.add(template.write(false)));
        NbtCompound tag = new NbtCompound();
        tag.put("Templates", list);
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeVarInt(request);
        packet.writeBoolean(open);
        packet.writeNbt(tag);
        ServerPlayNetworking.send(player, CATALOG, packet);
    }

    private static void result(ServerPlayerEntity player, int request, String key, boolean success) {
        player.sendMessage(Text.translatable("message.create_trainsim.spawn." + key), false);
        if (!ServerPlayNetworking.canSend(player, RESULT)) return;
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeVarInt(request);
        packet.writeString(key, 64);
        packet.writeBoolean(success);
        ServerPlayNetworking.send(player, RESULT, packet);
    }
}
