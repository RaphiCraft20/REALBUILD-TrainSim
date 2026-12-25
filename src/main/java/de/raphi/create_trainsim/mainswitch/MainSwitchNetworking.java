package de.raphi.create_trainsim.mainswitch;

import com.simibubi.create.Create;
import com.simibubi.create.content.contraptions.actors.trainControls.ControlsBlock;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import de.raphi.create_trainsim.controller.TrainControlNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.structure.StructureTemplate.StructureBlockInfo;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public final class MainSwitchNetworking {
    public static final Identifier TOGGLE = new Identifier("create_trainsim", "toggle_main_switch");
    public static final Identifier QUERY = new Identifier("create_trainsim", "query_main_switch");
    public static final Identifier STATE = new Identifier("create_trainsim", "main_switch_state");

    private MainSwitchNetworking() {
    }

    public static void register() {
        registerRequest(TOGGLE, true);
        registerRequest(QUERY, false);
    }

    private static void registerRequest(Identifier channel, boolean toggle) {
        ServerPlayNetworking.registerGlobalReceiver(channel, (server, player, handler, buffer, responseSender) -> {
            int entityId = buffer.readVarInt();
            BlockPos controlsPos = buffer.readBlockPos();
            server.execute(() -> {
                if (player.isDisconnected()) {
                    return;
                }
                Train train = controlledTrain(player, entityId, controlsPos);
                if (train == null) {
                    return;
                }
                if (toggle) {
                    TrainStateManager.toggleMainSwitch(train);
                    TrainControlNetworking.broadcastState(server, train);
                    for (ServerPlayerEntity recipient : server.getPlayerManager().getPlayerList()) {
                        if (ServerPlayNetworking.canSend(recipient, STATE)) {
                            sendState(recipient, train);
                        }
                    }
                } else {
                    sendState(player, train);
                }
            });
        });
    }

    public static Train controlledTrain(ServerPlayerEntity player, int entityId, BlockPos controlsPos) {
        if (player.isSpectator()
                || !(player.getServerWorld().getEntityById(entityId) instanceof CarriageContraptionEntity entity)
                || entity.isRemoved()
                || !entity.getControllingPlayer().filter(player.getUuid()::equals).isPresent()
                || entity.getCarriage() == null || entity.getContraption() == null) {
            return null;
        }
        StructureBlockInfo info = entity.getContraption().getBlocks().get(controlsPos);
        if (info == null) {
            return null;
        }
        Block block = info.state().getBlock();
        if (!isRecognizedControl(block instanceof ControlsBlock, info.state().isIn(GrenzzeichenCabSupport.CABS))
                || !entity.toGlobalVector(Vec3d.ofCenter(controlsPos), 1).isInRange(player.getPos(), 8)) {
            return null;
        }
        Train train = entity.getCarriage().train;
        return train != null && !train.invalid && Create.RAILWAYS.trains.get(train.id) == train ? train : null;
    }

    static boolean isRecognizedControl(boolean createControl, boolean grenzzeichenCab) {
        return createControl || grenzzeichenCab;
    }

    private static void sendState(ServerPlayerEntity player, Train train) {
        PacketByteBuf buffer = PacketByteBufs.create();
        buffer.writeUuid(train.id);
        buffer.writeBoolean(TrainStateManager.isMainSwitchOn(train));
        ServerPlayNetworking.send(player, STATE, buffer);
    }
}
