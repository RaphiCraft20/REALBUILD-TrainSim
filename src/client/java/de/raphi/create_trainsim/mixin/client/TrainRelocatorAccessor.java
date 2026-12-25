package de.raphi.create_trainsim.mixin.client;

import com.simibubi.create.content.trains.entity.TrainRelocator;
import java.util.List;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = TrainRelocator.class, remap = false)
public interface TrainRelocatorAccessor {
    @Accessor("toVisualise")
    static List<Vec3d> createTrainsim$getVisualisation() {
        throw new AssertionError();
    }

    @Accessor("toVisualise")
    static void createTrainsim$setVisualisation(List<Vec3d> points) {
        throw new AssertionError();
    }

    @Accessor("lastHoveredPos")
    static void createTrainsim$setLastHoveredPos(BlockPos pos) {
        throw new AssertionError();
    }
}
