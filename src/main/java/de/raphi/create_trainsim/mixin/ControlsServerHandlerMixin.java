package de.raphi.create_trainsim.mixin;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.actors.trainControls.ControlsServerHandler;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import de.raphi.create_trainsim.controller.StationApproach;
import de.raphi.create_trainsim.mainswitch.MainSwitchNetworking;
import java.util.ArrayList;
import java.util.Collection;
import java.util.UUID;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = ControlsServerHandler.class, remap = false)
public abstract class ControlsServerHandlerMixin {
    // Create reserves controls 0-5; its timeout keeps this inert marker alive between client keepalives.
    @Unique
    private static final int createTrainsim$KEEPALIVE = 6;

    @ModifyVariable(method = "receivePressed", at = @At("HEAD"), argsOnly = true)
    private static Collection<Integer> createTrainsim$keepTrainControlsActive(Collection<Integer> keys,
            WorldAccess world, AbstractContraptionEntity entity, BlockPos controlsPos, UUID playerId,
            Collection<Integer> originalKeys, boolean pressed) {
        PlayerEntity player = world.getPlayerByUuid(playerId);
        if (!pressed || !(entity instanceof CarriageContraptionEntity)
                || !(player instanceof ServerPlayerEntity serverPlayer)
                || MainSwitchNetworking.controlledTrain(serverPlayer, entity.getId(), controlsPos) == null) {
            return keys;
        }
        Collection<Integer> result = new ArrayList<>(keys);
        if (!result.contains(createTrainsim$KEEPALIVE)) {
            result.add(createTrainsim$KEEPALIVE);
        }
        return result;
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/contraptions/AbstractContraptionEntity;control",
            remap = false))
    private static boolean createTrainsim$ignoreFormerDriver(AbstractContraptionEntity entity, BlockPos controlsPos,
            Collection<Integer> keys, PlayerEntity player) {
        if (entity instanceof CarriageContraptionEntity
                && !entity.getControllingPlayer().filter(player.getUuid()::equals).isPresent()) {
            return true;
        }
        boolean active = entity.control(controlsPos, keys, player);
        if (active && entity instanceof CarriageContraptionEntity carriage && carriage.getCarriage() != null
                && player instanceof ServerPlayerEntity driver && !driver.isSpectator()) {
            StationApproach.control(driver, carriage.getCarriage().train);
        }
        return active;
    }
}
