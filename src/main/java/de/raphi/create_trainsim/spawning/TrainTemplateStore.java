package de.raphi.create_trainsim.spawning;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;

public final class TrainTemplateStore extends PersistentState {
    public enum Result { SUCCESS, UNAVAILABLE, CHANGED, DUPLICATE }

    public static final int LIMIT = 256;
    private final Map<UUID, TrainTemplate> templates = new LinkedHashMap<>();

    public static TrainTemplateStore get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(
            TrainTemplateStore::read, TrainTemplateStore::new, "create_trainsim_train_templates");
    }

    static TrainTemplateStore read(NbtCompound tag) {
        TrainTemplateStore store = new TrainTemplateStore();
        NbtList list = tag.getList("Templates", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            TrainTemplate template = TrainTemplate.read(list.getCompound(i));
            store.templates.put(template.id(), template);
        }
        return store;
    }

    public Collection<TrainTemplate> all() {
        return templates.values();
    }

    public TrainTemplate find(UUID id) {
        return templates.get(id);
    }

    public void add(TrainTemplate template) {
        if (templates.size() >= LIMIT) throw new IllegalArgumentException("Template library full");
        templates.put(template.id(), template);
        markDirty();
    }

    public boolean hasLabels(TrainTemplateLabels labels, UUID except) {
        return templates.values().stream().anyMatch(template -> !template.id().equals(except)
            && template.labels().matchesIgnoringCase(labels));
    }

    public Result update(UUID id, TrainTemplateLabels expected, TrainTemplateLabels replacement) {
        TrainTemplate current = templates.get(id);
        if (current == null) return Result.UNAVAILABLE;
        if (!current.labels().equals(expected)) return Result.CHANGED;
        TrainTemplate updated = current.withLabels(replacement);
        if (hasLabels(updated.labels(), id)) return Result.DUPLICATE;
        templates.put(id, updated);
        markDirty();
        return Result.SUCCESS;
    }

    public Result remove(UUID id, TrainTemplateLabels expected) {
        TrainTemplate current = templates.get(id);
        if (current == null) return Result.UNAVAILABLE;
        if (!current.labels().equals(expected)) return Result.CHANGED;
        templates.remove(id);
        markDirty();
        return Result.SUCCESS;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound tag) {
        NbtList list = new NbtList();
        templates.values().forEach(template -> list.add(template.write(true)));
        tag.put("Templates", list);
        return tag;
    }
}
