package de.raphi.create_trainsim.mixin;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import de.raphi.create_trainsim.spawning.TrainSpawnNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AbstractContraptionEntity.class, remap = false)
public abstract class TrainScanningMixin {
    @Inject(method = "handlePlayerInteraction", at = @At("HEAD"), cancellable = true)
    private void createTrainsim$scanTrain(PlayerEntity player, BlockPos pos, Direction face, Hand hand,
            CallbackInfoReturnable<Boolean> callback) {
        if (hand == null || !player.getStackInHand(hand).isOf(TrainSpawnNetworking.SCANNING_SCHEDULE)
                || !((Object) this instanceof CarriageContraptionEntity entity)) return;
        if (player instanceof ServerPlayerEntity serverPlayer) {
            TrainSpawnNetworking.scan(serverPlayer, entity.getId());
        }
        callback.setReturnValue(true);
    }
}
