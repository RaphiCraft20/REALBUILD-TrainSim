package de.raphi.create_trainsim.client.spawning;

import com.mojang.blaze3d.systems.RenderSystem;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.contraptions.render.ContraptionEntityRenderer;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraption;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.DimensionPalette;
import de.raphi.create_trainsim.mixin.client.CarriagePreviewAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.createmod.catnip.render.SuperByteBufferCache;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.RotationAxis;
import org.apache.commons.lang3.tuple.Pair;

final class TrainLibraryModel {
    private record Vehicle(CarriageContraptionEntity entity, CarriageContraption contraption, Box bounds,
            Direction forward, double offset) {
    }

    private final List<Vehicle> vehicles;
    private final double length;
    private final double height;
    private final double centerY;
    private final double breadth;
    private boolean rendered;

    private TrainLibraryModel(List<Vehicle> vehicles, double length, double minY, double maxY, double breadth) {
        this.vehicles = vehicles;
        this.length = length;
        this.height = maxY - minY;
        this.centerY = (minY + maxY) / 2;
        this.breadth = breadth;
    }

    static TrainLibraryModel read(NbtCompound data, MinecraftClient client) {
        if (client.world == null || client.player == null) throw new IllegalStateException("No client world");
        NbtList saved = data.getList("Vehicles", NbtElement.COMPOUND_TYPE);
        if (saved.isEmpty() || saved.size() > 32) throw new IllegalArgumentException("Invalid carriage count");
        DimensionPalette dimensions = DimensionPalette.read(data);
        List<Carriage> carriages = new ArrayList<>();
        for (int i = 0; i < saved.size(); i++) {
            carriages.add(Carriage.read(saved.getCompound(i).copy(), null, dimensions));
        }
        int[] spacing = data.getIntArray("Spacing");
        if (spacing.length != carriages.size() - 1) throw new IllegalArgumentException("Invalid carriage spacing");
        List<Integer> distances = new ArrayList<>();
        for (int value : spacing) distances.add(value);
        new Train(UUID.randomUUID(), client.player.getUuid(), null, carriages, distances, data.getBoolean("DoubleEnded"));

        List<Vehicle> vehicles = new ArrayList<>();
        double length = 0;
        double minY = Double.POSITIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        double breadth = 1;
        try {
            for (int i = 0; i < saved.size(); i++) {
                NbtCompound entityData = saved.getCompound(i).getCompound("Entity");
                Contraption loaded = Contraption.fromNBT(client.world, entityData.getCompound("Contraption").copy(), false);
                if (!(loaded instanceof CarriageContraption contraption) || contraption.getBlocks().isEmpty()
                        || contraption.getAssemblyDirection() == null) {
                    throw new IllegalArgumentException("Missing carriage structure");
                }
                Box bounds = null;
                for (BlockPos pos : contraption.getBlocks().keySet()) {
                    Box block = new Box(pos);
                    bounds = bounds == null ? block : bounds.union(block);
                }
                Direction forward = contraption.getAssemblyDirection().getOpposite();
                double vehicleLength = forward.getAxis() == Direction.Axis.X ? bounds.getXLength() : bounds.getZLength();
                double vehicleBreadth = forward.getAxis() == Direction.Axis.X ? bounds.getZLength() : bounds.getXLength();
                CarriageContraptionEntity entity = CarriageContraptionEntity.create(client.world, contraption);
                contraption.entity = entity;
                ((CarriagePreviewAccessor) entity).createTrainsim$setPreviewCarriage(carriages.get(i));
                entity.validForRender = true;
                entity.firstPositionUpdate = false;
                if (i > 0) length += 1;
                vehicles.add(new Vehicle(entity, contraption, bounds, forward, length + vehicleLength / 2));
                length += vehicleLength;
                minY = Math.min(minY, bounds.minY);
                maxY = Math.max(maxY, bounds.maxY);
                breadth = Math.max(breadth, vehicleBreadth);
            }
            return new TrainLibraryModel(vehicles, length, minY, maxY, breadth);
        } catch (RuntimeException exception) {
            vehicles.forEach(vehicle -> vehicle.contraption().resetClientContraption());
            throw exception;
        }
    }

    double width() { return length + breadth + height; }
    double height() { return height + breadth + length * 0.4; }

    void render(DrawContext context, float x, float y, float scale, float delta) {
        MatrixStack matrices = context.getMatrices();
        EntityRenderDispatcher dispatcher = MinecraftClient.getInstance().getEntityRenderDispatcher();
        matrices.push();
        matrices.translate(x, y, 150);
        matrices.scale(scale, -scale, scale);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(20));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-30));
        dispatcher.setRenderShadows(false);
        DiffuseLighting.enableGuiDepthLighting();
        RenderSystem.enableDepthTest();
        TrainLibraryRenderState.setRendering(true);
        rendered = true;
        try {
            for (Vehicle vehicle : vehicles) {
                Box bounds = vehicle.bounds();
                matrices.push();
                try {
                    matrices.translate(length / 2 - vehicle.offset(), 0, 0);
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotation((float) Math.atan2(
                        vehicle.forward().getOffsetZ(), vehicle.forward().getOffsetX())));
                    matrices.translate(0.5 - bounds.getCenter().x, 0.5 - centerY,
                        0.5 - bounds.getCenter().z);
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-vehicle.entity().getInitialYaw()));
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-vehicle.entity().getPitch(delta)));
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-vehicle.entity().getYaw(delta)));
                    matrices.translate(0, -0.5, 0);
                    dispatcher.render(vehicle.entity(), 0, 0, 0, 0, delta, matrices,
                        context.getVertexConsumers(), LightmapTextureManager.MAX_LIGHT_COORDINATE);
                } finally {
                    matrices.pop();
                }
            }
            context.draw();
        } finally {
            TrainLibraryRenderState.setRendering(false);
            dispatcher.setRenderShadows(true);
            matrices.pop();
            DiffuseLighting.disableGuiDepthLighting();
        }
    }

    void close() {
        for (Vehicle vehicle : vehicles) {
            vehicle.contraption().resetClientContraption();
            if (rendered) {
                for (RenderLayer layer : RenderLayer.getBlockLayers()) {
                    SuperByteBufferCache.getInstance().invalidate(ContraptionEntityRenderer.CONTRAPTION,
                        Pair.of(vehicle.contraption(), layer));
                }
            }
        }
    }
}
