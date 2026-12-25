package de.raphi.create_trainsim.mixin.client;

import com.simibubi.create.content.contraptions.render.ContraptionEntityRenderer;
import de.raphi.create_trainsim.client.spawning.TrainLibraryRenderState;
import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import net.minecraft.world.WorldAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = ContraptionEntityRenderer.class, remap = false)
public abstract class ContraptionPreviewRendererMixin {
    @Redirect(method = "render", at = @At(value = "INVOKE",
        target = "Ldev/engine_room/flywheel/api/visualization/VisualizationManager;supportsVisualization(Lnet/minecraft/world/WorldAccess;)Z",
        remap = true))
    private boolean createTrainsim$renderPreviewBlocks(WorldAccess world) {
        return !TrainLibraryRenderState.isRendering() && VisualizationManager.supportsVisualization(world);
    }
}
