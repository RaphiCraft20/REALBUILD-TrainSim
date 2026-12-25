package de.raphi.create_trainsim.mixin.client;

import com.simibubi.create.content.trains.entity.CarriageContraptionEntityRenderer;
import de.raphi.create_trainsim.client.spawning.TrainLibraryRenderState;
import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import net.minecraft.world.WorldAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = CarriageContraptionEntityRenderer.class, remap = false)
public abstract class BogeyPreviewRendererMixin {
    @Redirect(method = "lambda$render$1", at = @At(value = "INVOKE",
        target = "Ldev/engine_room/flywheel/api/visualization/VisualizationManager;supportsVisualization(Lnet/minecraft/world/WorldAccess;)Z",
        remap = true))
    private static boolean createTrainsim$renderPreviewBogeys(WorldAccess world) {
        return !TrainLibraryRenderState.isRendering() && VisualizationManager.supportsVisualization(world);
    }
}
