package de.raphi.create_trainsim.spawning;

import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;

public final class TrainSpawnMaterials {
    private TrainSpawnMaterials() {
    }

    public static NbtList write(List<ItemRequirement.StackRequirement> requirements) {
        List<ItemRequirement.StackRequirement> combined = new ArrayList<>();
        for (ItemRequirement.StackRequirement requirement : requirements) {
            if (requirement.stack.isEmpty()) continue;
            boolean strict = requirement instanceof ItemRequirement.StrictNbtStackRequirement;
            ItemRequirement.StackRequirement match = combined.stream().filter(other ->
                other.usage == requirement.usage
                    && (other instanceof ItemRequirement.StrictNbtStackRequirement) == strict
                    && ItemStack.canCombine(other.stack, requirement.stack)).findFirst().orElse(null);
            if (match != null) {
                match.stack.increment(requirement.stack.getCount());
            } else {
                combined.add(strict
                    ? new ItemRequirement.StrictNbtStackRequirement(requirement.stack.copy(), requirement.usage)
                    : new ItemRequirement.StackRequirement(requirement.stack.copy(), requirement.usage));
            }
        }
        NbtList list = new NbtList();
        for (ItemRequirement.StackRequirement requirement : combined) {
            NbtCompound tag = new NbtCompound();
            // ItemStack NBT stores Count as a byte; large train bills need a separate integer.
            tag.put("Stack", requirement.stack.copyWithCount(1).writeNbt(new NbtCompound()));
            tag.putInt("Count", requirement.stack.getCount());
            tag.putBoolean("Strict", requirement instanceof ItemRequirement.StrictNbtStackRequirement);
            tag.putBoolean("Damage", requirement.usage == ItemRequirement.ItemUseType.DAMAGE);
            list.add(tag);
        }
        return list;
    }

    public static List<ItemRequirement.StackRequirement> read(NbtList list) {
        List<ItemRequirement.StackRequirement> requirements = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            NbtCompound tag = list.getCompound(i);
            ItemStack stack = ItemStack.fromNbt(tag.getCompound("Stack"));
            int count = tag.getInt("Count");
            if (stack.isEmpty() || count < 1 || count > 1_000_000) {
                throw new IllegalArgumentException("Invalid material requirement");
            }
            stack.setCount(count);
            ItemRequirement.ItemUseType usage = tag.getBoolean("Damage")
                ? ItemRequirement.ItemUseType.DAMAGE : ItemRequirement.ItemUseType.CONSUME;
            requirements.add(tag.getBoolean("Strict") ? new ItemRequirement.StrictNbtStackRequirement(stack, usage)
                : new ItemRequirement.StackRequirement(stack, usage));
        }
        requirements.sort(Comparator.comparing(requirement ->
            !(requirement instanceof ItemRequirement.StrictNbtStackRequirement)));
        return requirements;
    }

    public static List<ItemStack> payment(PlayerInventory inventory, NbtCompound data) {
        int size = inventory.main.size();
        int[] counts = new int[size];
        int[] durability = new int[size];
        for (int i = 0; i < size; i++) {
            ItemStack stack = inventory.main.get(i);
            counts[i] = stack.getCount();
            durability[i] = stack.isDamageable() ? stack.getMaxDamage() - stack.getDamage() : 0;
        }
        List<MaterialPayment.Requirement> requirements = new ArrayList<>();
        for (ItemRequirement.StackRequirement requirement : read(data.getList("Materials", NbtElement.COMPOUND_TYPE))) {
            requirements.add(new MaterialPayment.Requirement(requirement.stack.getCount(),
                requirement.usage == ItemRequirement.ItemUseType.DAMAGE,
                slot -> requirement.matches(inventory.main.get(slot))));
        }
        MaterialPayment.Plan plan = MaterialPayment.plan(counts, durability, requirements);
        if (plan == null) return null;
        List<ItemStack> slots = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            ItemStack stack = inventory.main.get(i).copy();
            if (stack.isDamageable()) stack.setDamage(stack.getDamage() + plan.damage()[i]);
            stack.setCount(plan.counts()[i]);
            slots.add(stack);
        }
        return slots;
    }
}
