package de.raphi.create_trainsim.spawning;

import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.contraptions.minecart.TrainCargoManager;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import com.simibubi.create.content.schematics.SchematicProcessor;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraption;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.DimensionPalette;
import de.raphi.create_trainsim.mainswitch.TrainStateManager;
import java.util.ArrayList;
import java.util.List;
import net.Realism.Interfaces.ITrainInterface;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.TransferVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.structure.StructureTemplate.StructureBlockInfo;
import net.minecraft.structure.StructurePlacementData;
import net.minecraft.world.World;

public final class TrainTemplateCapture {
    private TrainTemplateCapture() {
    }

    public static NbtCompound capture(Train train, World world) {
        if (train.carriages.size() > 32) throw new IllegalArgumentException("too_large");
        if (train.carriages.isEmpty() || Math.abs(train.speed) > 0.001
                || train.derailed || train.graph == null || train.invalid) {
            throw new IllegalArgumentException("scan_unavailable");
        }
        DimensionPalette dimensions = new DimensionPalette();
        dimensions.encode(world.getRegistryKey());
        NbtList vehicles = new NbtList();
        List<ItemRequirement.StackRequirement> materials = new ArrayList<>();
        boolean allowUnsupported = TrainSpawnConfig.ALLOW_UNSUPPORTED_MATERIALS.get();
        int blocks = 0;
        for (Carriage carriage : train.carriages) {
            CarriageContraptionEntity entity = carriage.anyAvailableEntity();
            if (entity == null || entity.isRemoved() || entity.getWorld() != world || carriage.presentInMultipleDimensions()
                    || !(entity.getContraption() instanceof CarriageContraption contraption)
                    || !contraption.notInPortal()) {
                throw new IllegalArgumentException("scan_unavailable");
            }
            blocks += contraption.getBlocks().size();
            if (blocks > 32768) throw new IllegalArgumentException("too_large");
            NbtCompound vehicle = carriage.write(dimensions);
            NbtCompound structure = contraption.writeNBT(false).copy();
            if (!structure.getList("SubContraptions", NbtElement.COMPOUND_TYPE).isEmpty()) {
                throw new IllegalArgumentException("subcontraptions");
            }
            sanitiseStructure(world, structure, contraption, materials, allowUnsupported);
            NbtCompound savedEntity = vehicle.getCompound("Entity");
            savedEntity.remove("UUID");
            savedEntity.remove("Passengers");
            savedEntity.remove("Motion");
            savedEntity.remove("Pos");
            savedEntity.put("Contraption", structure);
            vehicle.remove("Passengers");
            vehicle.putBoolean("Stalled", false);
            vehicle.putBoolean("FrontConductor", false);
            vehicle.putBoolean("BackConductor", false);

            Contraption clean = Contraption.fromNBT(world, structure.copy(), false);
            TrainCargoManager cargo = new TrainCargoManager();
            for (StructureBlockInfo info : clean.getBlocks().values()) {
                BlockEntity be = info.nbt() == null ? null
                    : BlockEntity.createFromNbt(info.pos(), info.state(), info.nbt());
                cargo.addBlock(world, info.state(), info.pos(), info.pos(), be);
            }
            cargo.initialize();
            NbtCompound position = new NbtCompound();
            position.putInt("Dim", 0);
            cargo.write(position, false);
            NbtList positioning = new NbtList();
            positioning.add(position);
            vehicle.put("EntityPositioning", positioning);
            vehicles.add(vehicle);
        }
        NbtCompound data = new NbtCompound();
        data.put("Vehicles", vehicles);
        data.putIntArray("Spacing", train.carriageSpacing);
        data.putBoolean("DoubleEnded", train.doubleEnded);
        data.put("RealismSettings", ((ITrainInterface) train).realism$getSettings().savetoNBT());
        data.put("ControllerConfiguration", TrainStateManager.get(train).controller().writeConfigurationNbt());
        dimensions.write(data);
        data.put("Materials", TrainSpawnMaterials.write(materials));
        if (data.getSizeInBytes() > 8 * 1024 * 1024) throw new IllegalArgumentException("too_large");
        return data;
    }

    private static void sanitiseStructure(World world, NbtCompound structure, CarriageContraption contraption,
            List<ItemRequirement.StackRequirement> materials, boolean allowUnsupported) {
        NbtList blocks = structure.getCompound("Blocks").getList("BlockList", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < blocks.size(); i++) {
            NbtCompound entry = blocks.getCompound(i);
            StructureBlockInfo info = contraption.getBlocks().get(net.minecraft.util.math.BlockPos.fromLong(entry.getLong("Pos")));
            if (info == null) throw new IllegalArgumentException("scan_unavailable");
            NbtCompound original = entry.contains("Data", NbtElement.COMPOUND_TYPE) ? entry.getCompound("Data") : null;
            StructureBlockInfo processed = SchematicProcessor.INSTANCE.process(world, info.pos(), info.pos(), info,
                new StructureBlockInfo(info.pos(), info.state(), original == null ? null : original.copy()),
                new StructurePlacementData());
            NbtCompound safe = processed == null ? null : processed.nbt();
            if (safe != null) {
                safe.remove("LootTable");
                safe.remove("LootTableSeed");
                safe.remove("Book");
                safe.remove("RecordItem");
                BlockEntity empty = BlockEntity.createFromNbt(info.pos(), info.state(), safe);
                if (empty != null) {
                    empty.setWorld(world);
                    if (empty instanceof Inventory inventory) inventory.clear();
                    drain(ItemStorage.SIDED.find(world, info.pos(), info.state(), empty, null));
                    drain(FluidStorage.SIDED.find(world, info.pos(), info.state(), empty, null));
                    safe = empty.createNbtWithId();
                }
            }
            entry.remove("Data");
            entry.remove("UpdateTag");
            if (safe != null) entry.put("Data", safe);
            BlockEntity clean = safe == null ? null : BlockEntity.createFromNbt(info.pos(), info.state(), safe);
            ItemRequirement requirement = ItemRequirement.of(info.state(), clean);
            addMaterialRequirement(materials, requirement, allowUnsupported);
        }
        for (String key : List.of("Passengers", "SubContraptions", "Storage", "FluidStorage", "items", "fluids")) {
            structure.remove(key);
        }
        NbtList actors = structure.getList("Actors", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < actors.size(); i++) {
            NbtCompound actor = actors.getCompound(i);
            for (String key : List.copyOf(actor.getKeys())) {
                if (!key.equals("Pos")) actor.remove(key);
            }
        }
        structure.putBoolean("Stalled", false);
        structure.putBoolean("BottomlessSupply", false);
    }

    static void addMaterialRequirement(List<ItemRequirement.StackRequirement> materials,
            ItemRequirement requirement, boolean allowUnsupported) {
        if (requirement.isInvalid()) {
            if (!allowUnsupported) throw new IllegalArgumentException("unsupported_material");
            return;
        }
        materials.addAll(requirement.getRequiredItems());
    }

    private static <T extends TransferVariant<?>> void drain(Storage<T> storage) {
        if (storage == null) return;
        try (Transaction transaction = Transaction.openOuter()) {
            for (StorageView<T> view : storage) {
                if (!view.isResourceBlank() && view.getAmount() > 0) {
                    storage.extract(view.getResource(), view.getAmount(), transaction);
                }
            }
            for (StorageView<T> view : storage) {
                if (!view.isResourceBlank() && view.getAmount() > 0) {
                    throw new IllegalArgumentException("unsafe_storage");
                }
            }
            transaction.commit();
        }
    }
}
