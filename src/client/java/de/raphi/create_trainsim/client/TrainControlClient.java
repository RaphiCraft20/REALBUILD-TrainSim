package de.raphi.create_trainsim.client;

import com.simibubi.create.content.contraptions.actors.trainControls.ControlsHandler;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import de.raphi.create_trainsim.controller.ControllerKeyRepeat;
import de.raphi.create_trainsim.controller.TrainControlNetworking;
import de.raphi.create_trainsim.controller.TrainControllerState;
import de.raphi.create_trainsim.client.notification.TrainNotificationConfig;
import de.raphi.create_trainsim.client.notification.TrainNotificationEvents;
import java.util.Map;
import de.raphi.create_trainsim.mainswitch.TrainState;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

public final class TrainControlClient {
    private static UUID trainId;
    private static TrainState state;
    private static final ControllerKeyRepeat KEY_REPEAT = new ControllerKeyRepeat();

    private TrainControlClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(TrainControlNetworking.STATE, (client, handler, buffer, sender) -> {
            UUID receivedId = buffer.readUuid();
            NbtCompound nbt = buffer.readNbt();
            if (nbt == null) return;
            if (buffer.isReadable()) buffer.readBoolean();
            client.execute(() -> {
                RealismTrainControlPanel.trainStateChanged(receivedId, nbt);
                if (!(ControlsHandler.getContraption() instanceof CarriageContraptionEntity entity)
                        || entity.getCarriage() == null || entity.getCarriage().train == null
                        || !receivedId.equals(entity.getCarriage().train.id)) {
                    return;
                }
                TrainState receivedState = new TrainState();
                receivedState.readNetworkNbt(nbt);
                if (state != null && receivedId.equals(trainId)) {
                    TrainNotificationEvents.stateChanged(state, receivedState);
                }
                trainId = receivedId;
                state = receivedState;
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(TrainControlNetworking.REJECTED, (client, handler, buffer, sender) -> {
            UUID receivedId = buffer.readUuid();
            int reason = buffer.readVarInt();
            Long pressId = buffer.isReadable() ? buffer.readVarLong() : null;
            TrainControllerState.Rejection[] reasons = TrainControllerState.Rejection.values();
            if (reason <= 0 || reason >= reasons.length) return;
            client.execute(() -> {
                if (ControlsHandler.getContraption() instanceof CarriageContraptionEntity entity
                        && entity.getCarriage() != null && entity.getCarriage().train != null
                        && receivedId.equals(entity.getCarriage().train.id)
                        && (pressId == null || KEY_REPEAT.reject(pressId))) {
                    TrainNotificationEvents.rejected(reasons[reason]);
                }
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            CarriageContraptionEntity entity =
                ControlsHandler.getContraption() instanceof CarriageContraptionEntity carriage ? carriage : null;
            BlockPos controls = ControlsHandler.getControlsPos();
            boolean controlling = client.player != null && client.currentScreen == null
                && entity != null && controls != null;
            for (Map.Entry<TrainControllerState.Command, net.minecraft.client.option.KeyBinding> entry
                    : TrainControllerKeybinds.all().entrySet()) {
                var binding = entry.getValue();
                TrainControllerState.Command command = entry.getKey();
                ControllerKeyRepeat.Action action = KEY_REPEAT.update(entry.getKey(),
                    controlling && binding.isPressed(), command);
                if (action != null) {
                    sendCommand(entity, controls, action);
                }
            }
        });
        HudRenderCallback.EVENT.register((context, tickDelta) -> {
            if (!TrainNotificationConfig.SHOW_DEBUG_HUD.get()) return;
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.options.hudHidden || client.player == null
                    || !(ControlsHandler.getContraption() instanceof CarriageContraptionEntity entity)
                    || entity.getCarriage() == null || entity.getCarriage().train == null) {
                return;
            }
            TrainState current = stateFor(entity.getCarriage().train.id);
            if (current == null) {
                return;
            }
            TrainControllerState controller = current.controller();
            String direction = switch (controller.direction()) {
                case FORWARD -> "FWD";
                case BACKWARD -> "BCKW";
                case NEUTRAL -> "N";
            };
            String type = switch (controller.type()) {
                case COMBINED_LEVER -> "COMB";
                case SEPARATE_LEVERS -> "SEPARATE";
                case NOTCHED_THROTTLE -> "NOTCHED";
            };
            String throttle = controller.type() == TrainControllerState.Type.NOTCHED_THROTTLE
                ? "N " + controller.notch() + "/" + controller.maxNotches()
                    + (controller.notchMode() == TrainControllerState.NotchMode.DECIMAL ? "D" : "I")
                : "THR " + Math.round(controller.throttle() * 100) + "%";
            String brake = switch (controller.brakeMode()) {
                case FAST -> Text.translatable("notification.create_trainsim.fast_brake").getString();
                case MAGNETIC -> Text.translatable("notification.create_trainsim.magnetic_brake").getString();
                case SERVICE -> "BRK " + Math.round(controller.brake() * 100) + "%";
            };
            context.drawTextWithShadow(client.textRenderer,
                Text.literal("REALBUILD  " + direction + "  " + type + "  MS "
                    + (current.isMainSwitchOn() ? "ON" : "OFF")),
                6, client.getWindow().getScaledHeight() - 42, 0xFFE0A0);
            context.drawTextWithShadow(client.textRenderer,
                Text.literal(throttle + "  " + brake
                    + (controller.tractionLocked() ? "  LOCK" : "")),
                6, client.getWindow().getScaledHeight() - 30, 0xFFE0A0);
        });
        HudRenderCallback.EVENT.register((context, tickDelta) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.options.hudHidden || client.player == null
                    || !(ControlsHandler.getContraption() instanceof CarriageContraptionEntity entity)
                    || entity.getCarriage() == null || entity.getCarriage().train == null) return;
            TrainState current = stateFor(entity.getCarriage().train.id);
            if (current == null) return;
            TrainControllerState controller = current.controller();
            Text status = controller.afbAvailable()
                ? Text.translatable("hud.create_trainsim.afb", Text.translatable(controller.afbEnabled()
                    ? "notification.create_trainsim.on" : "notification.create_trainsim.off"),
                    controller.afbTargetSpeed())
                : Text.translatable("hud.create_trainsim.afb_unavailable");
            if (controller.realbuildPhysics()) {
                status = status.copy().append(Text.literal("  |  "))
                    .append(Text.translatable("hud.create_trainsim.brake_position", controller.brakePosition().name()));
            }
            int x = (client.getWindow().getScaledWidth() - client.textRenderer.getWidth(status)) / 2;
            context.drawTextWithShadow(client.textRenderer, status, x,
                client.getWindow().getScaledHeight() - 65, 0xFFE0A0);
            if (current.wheelSlip()) {
                Text warning = Text.translatable("hud.create_trainsim.wheel_slip");
                int warningX = (client.getWindow().getScaledWidth() - client.textRenderer.getWidth(warning)) / 2;
                context.drawTextWithShadow(client.textRenderer, warning, warningX,
                    client.getWindow().getScaledHeight() - 78, 0xFF5555);
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
    }

    public static void query(CarriageContraptionEntity entity, BlockPos controls) {
        if (!ClientPlayNetworking.canSend(TrainControlNetworking.QUERY)) return;
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeVarInt(entity.getId());
        packet.writeBlockPos(controls);
        ClientPlayNetworking.send(TrainControlNetworking.QUERY, packet);
    }

    private static void sendCommand(CarriageContraptionEntity entity, BlockPos controls,
            ControllerKeyRepeat.Action action) {
        if (!ClientPlayNetworking.canSend(TrainControlNetworking.COMMAND)) {
            return;
        }
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeVarInt(entity.getId());
        packet.writeBlockPos(controls);
        packet.writeVarInt(action.command().ordinal());
        packet.writeVarLong(action.pressId());
        ClientPlayNetworking.send(TrainControlNetworking.COMMAND, packet);
    }

    public static TrainState stateFor(UUID id) {
        return id != null && id.equals(trainId) ? state : null;
    }

    public static void clear() {
        trainId = null;
        state = null;
        KEY_REPEAT.clear();
    }
}
