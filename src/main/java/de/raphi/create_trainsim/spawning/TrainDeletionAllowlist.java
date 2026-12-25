package de.raphi.create_trainsim.spawning;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;

public final class TrainDeletionAllowlist extends PersistentState {
    private final Map<UUID, String> players = new LinkedHashMap<>();

    public static TrainDeletionAllowlist get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(
            TrainDeletionAllowlist::read, TrainDeletionAllowlist::new, "create_trainsim_train_deletion_admins");
    }

    static TrainDeletionAllowlist read(NbtCompound tag) {
        TrainDeletionAllowlist allowlist = new TrainDeletionAllowlist();
        NbtList list = tag.getList("Players", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            NbtCompound player = list.getCompound(i);
            allowlist.players.put(player.getUuid("Id"), player.getString("Name"));
        }
        return allowlist;
    }

    public boolean contains(UUID id) {
        return players.containsKey(id);
    }

    public Map<UUID, String> entries() {
        return Map.copyOf(players);
    }

    public boolean add(UUID id, String name) {
        String previous = players.put(id, name);
        if (!name.equals(previous)) markDirty();
        return previous == null;
    }

    public boolean remove(UUID id) {
        if (players.remove(id) == null) return false;
        markDirty();
        return true;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound tag) {
        NbtList list = new NbtList();
        players.forEach((id, name) -> {
            NbtCompound player = new NbtCompound();
            player.putUuid("Id", id);
            player.putString("Name", name);
            list.add(player);
        });
        tag.put("Players", list);
        return tag;
    }
}
