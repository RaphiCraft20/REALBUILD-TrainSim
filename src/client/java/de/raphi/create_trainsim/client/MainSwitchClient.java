package de.raphi.create_trainsim.client;

import com.simibubi.create.content.contraptions.actors.trainControls.ControlsHandler;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import de.raphi.create_trainsim.mainswitch.MainSwitchNetworking;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

public final class MainSwitchClient {
    private static int previousEntity = -1;
    private static BlockPos previousControls;
    private static boolean awaitingState;
    private static int queryCooldown;

    private MainSwitchClient() {
    }

    public static void register() {
        KeyBinding key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.create_trainsim.main_switch", InputUtil.Type.KEYSYM, InputUtil.UNKNOWN_KEY.getCode(),
            "category.create_trainsim.controls"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            CarriageContraptionEntity entity = controlledCarriage();
            BlockPos controls = ControlsHandler.getControlsPos();
            if (client.player == null || entity == null || controls == null) {
                TrainControlClient.clear();
                previousEntity = -1;
                previousControls = null;
                awaitingState = false;
                while (key.wasPressed()) {
                    // Discard presses made outside a train.
                }
                return;
            }
            if (entity.getId() != previousEntity || !controls.equals(previousControls)) {
                previousEntity = entity.getId();
                previousControls = controls;
                TrainControlClient.clear();
                awaitingState = true;
                queryCooldown = 0;
            }
            if (awaitingState && queryCooldown-- <= 0) {
                sendRequest(MainSwitchNetworking.QUERY, entity, controls);
                TrainControlClient.query(entity, controls);
                queryCooldown = 20;
            }
            while (key.wasPressed()) {
                sendRequest(MainSwitchNetworking.TOGGLE, entity, controls);
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(MainSwitchNetworking.STATE, (client, handler, buffer, sender) -> {
            UUID trainId = buffer.readUuid();
            buffer.readBoolean();
            client.execute(() -> {
                CarriageContraptionEntity entity = controlledCarriage();
                if (client.player != null && entity != null && entity.getCarriage() != null
                        && entity.getCarriage().train != null && trainId.equals(entity.getCarriage().train.id)) {
                    awaitingState = false;
                }
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            previousEntity = -1;
            previousControls = null;
            awaitingState = false;
        });
    }

    private static CarriageContraptionEntity controlledCarriage() {
        return ControlsHandler.getContraption() instanceof CarriageContraptionEntity entity ? entity : null;
    }

    private static void sendRequest(Identifier channel, CarriageContraptionEntity entity, BlockPos controls) {
        if (ClientPlayNetworking.canSend(channel)) {
            PacketByteBuf buffer = PacketByteBufs.create();
            buffer.writeVarInt(entity.getId());
            buffer.writeBlockPos(controls);
            ClientPlayNetworking.send(channel, buffer);
        }
    }
}
