package de.raphi.create_trainsim.client;

import com.simibubi.create.content.trains.entity.Train;
import de.mrjulsen.mcdragonlib.client.gui.events.DLGuiStandardEvents;
import de.mrjulsen.mcdragonlib.client.gui.widgets.base.DLWindow;
import de.mrjulsen.mcdragonlib.client.gui.widgets.components.DLButton;
import de.mrjulsen.mcdragonlib.client.gui.widgets.components.DLCycleButton;
import de.mrjulsen.mcdragonlib.client.gui.widgets.components.DLNumberPicker;
import de.mrjulsen.mcdragonlib.client.gui.widgets.components.DLRichTextLabel;
import de.mrjulsen.mcdragonlib.client.gui.widgets.util.INumberFormatAdapter;
import de.raphi.create_trainsim.controller.StationTrainControlNetworking;
import de.raphi.create_trainsim.controller.TrainControlNetworking;
import de.raphi.create_trainsim.controller.TrainControllerState;
import de.raphi.create_trainsim.mainswitch.TrainState;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

public final class RealismTrainControlPanel {
    private static final String LANG = "screen.create_trainsim.settings.";
    private static final long TIMEOUT_NANOS = 10_000_000_000L;
    private static RealismTrainControlPanel active;
    private static int nextRequest;

    private final UUID trainId;
    private final BlockPos station;
    private final Consumer<Boolean> realismAccelerationVisibility;
    private final DLCycleButton<String> type;
    private final DLCycleButton<String> mode;
    private final DLCycleButton<String> afb;
    private final DLCycleButton<String> physics;
    private final DLNumberPicker acceleration;
    private final DLNumberPicker brakeDeceleration;
    private final DLNumberPicker maxSpeed;
    private final DLNumberPicker notches;
    private final DLRichTextLabel modeLabel;
    private final DLRichTextLabel notchLabel;
    private final DLRichTextLabel afbLabel;
    private final DLRichTextLabel accelerationLabel;
    private final DLRichTextLabel brakeDecelerationLabel;
    private final DLRichTextLabel status;
    private final DLButton apply;
    private final DLButton refresh;
    private int pending = -1;
    private long requestStarted;
    private boolean saving;
    private boolean updating;
    private boolean dirty;
    private boolean conflicted;
    private Configuration serverConfiguration;

    private record Configuration(TrainControllerState.Type type, double acceleration, double brakeDeceleration,
                                 TrainControllerState.NotchMode mode, int notches, boolean afbFitted, int maxSpeed,
                                 boolean realbuildPhysics) {
        static Configuration from(TrainControllerState state) {
            return new Configuration(state.type(), state.maxAcceleration(), state.maxBrakeDeceleration(),
                state.notchMode(), state.maxNotches(), state.afbFitted(), state.maxSpeed(), state.realbuildPhysics());
        }
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(StationTrainControlNetworking.RESULT,
            (client, handler, buffer, sender) -> {
                int request = buffer.readVarInt();
                UUID train = buffer.readUuid();
                int result = buffer.readVarInt();
                NbtCompound controller = result == StationTrainControlNetworking.SUCCESS ? buffer.readNbt() : null;
                client.execute(() -> {
                    if (active != null && active.pending == request && active.trainId.equals(train)) {
                        active.receive(result, controller);
                    }
                });
            });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (active != null && active.pending != -1
                    && System.nanoTime() - active.requestStarted > TIMEOUT_NANOS) {
                active.pending = -1;
                active.setEditable(false);
                active.refresh.enabled.set(active.station != null);
                active.setStatus("timeout");
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> active = null);
    }

    public static void open(DLWindow window, Train train, Consumer<Boolean> realismAccelerationVisibility) {
        active = new RealismTrainControlPanel(window, train.id, StationSettingsContext.consume(train.id),
            realismAccelerationVisibility);
        active.query();
    }

    static void trainStateChanged(UUID trainId, NbtCompound nbt) {
        if (active == null || active.pending != -1 || active.serverConfiguration == null
                || !active.trainId.equals(trainId)) return;
        TrainState state = new TrainState();
        state.readNbt(nbt);
        Configuration received = Configuration.from(state.controller());
        if (received.equals(active.serverConfiguration)) return;
        if (active.dirty) {
            active.conflicted = true;
            active.apply.enabled.set(false);
            active.setStatus("changed_elsewhere");
        } else {
            active.showState(state.controller());
            active.setStatus("updated");
        }
    }

    private RealismTrainControlPanel(DLWindow window, UUID trainId, BlockPos station,
            Consumer<Boolean> realismAccelerationVisibility) {
        this.trainId = trainId;
        this.station = station;
        this.realismAccelerationVisibility = realismAccelerationVisibility;
        window.setSize(500, 325);
        label(window, 10, 198, 225, "title");
        brakeDecelerationLabel = label(window, 245, 198, 150, "brake_deceleration");
        brakeDeceleration = window.addComponent(new DLNumberPicker(405, 194, 85, 20));
        brakeDeceleration.min.set(TrainControllerState.MIN_BRAKE_DECELERATION);
        brakeDeceleration.max.set(TrainControllerState.MAX_BRAKE_DECELERATION);
        brakeDeceleration.step.set(0.1);
        brakeDeceleration.format.set(new INumberFormatAdapter.DecimalNumberFormat(2));
        label(window, 10, 220, 80, "type");
        type = window.addComponent(new DLCycleButton<>(90, 216, 145, 20));
        for (TrainControllerState.Type value : TrainControllerState.Type.values()) {
            type.items.add(Text.translatable(LANG + "type." + value.name().toLowerCase(java.util.Locale.ROOT)).getString());
        }
        type.textFormat.set(src -> Text.literal(src.selectedItem.get().orElse("")));
        type.selectedIndex.set(0);

        accelerationLabel = label(window, 245, 220, 150, "acceleration");
        acceleration = window.addComponent(new DLNumberPicker(405, 216, 85, 20));
        acceleration.min.set(TrainControllerState.MIN_ACCELERATION);
        acceleration.max.set(TrainControllerState.MAX_ACCELERATION);
        acceleration.step.set(0.1);
        acceleration.format.set(new INumberFormatAdapter.DecimalNumberFormat(2));

        modeLabel = label(window, 10, 246, 80, "notch_mode");
        mode = window.addComponent(new DLCycleButton<>(90, 242, 100, 20));
        for (TrainControllerState.NotchMode value : TrainControllerState.NotchMode.values()) {
            mode.items.add(Text.translatable(LANG + "mode." + value.name().toLowerCase(java.util.Locale.ROOT)).getString());
        }
        mode.textFormat.set(src -> Text.literal(src.selectedItem.get().orElse("")));
        mode.selectedIndex.set(0);
        notchLabel = label(window, 200, 246, 125, "notches");
        notches = window.addComponent(new DLNumberPicker(325, 242, 65, 20));
        notches.min.set(1.0);
        notches.max.set((double) TrainControllerState.MAX_NOTCHES);
        notches.step.set(1.0);
        notches.format.set(new INumberFormatAdapter.DecimalNumberFormat(0));
        afbLabel = label(window, 10, 246, 80, "afb");
        afb = window.addComponent(new DLCycleButton<>(90, 242, 145, 20));
        afb.items.add(Text.translatable(LANG + "afb_disabled").getString());
        afb.items.add(Text.translatable(LANG + "afb_enabled").getString());
        afb.textFormat.set(src -> Text.literal(src.selectedItem.get().orElse("")));
        afb.selectedIndex.set(0);
        apply = window.addComponent(new DLButton(405, 242, 85, 20));
        apply.text.set(Text.translatable(LANG + "apply"));
        label(window, 10, 272, 235, "max_speed");
        maxSpeed = window.addComponent(new DLNumberPicker(245, 267, 85, 20));
        maxSpeed.min.set(0.0);
        maxSpeed.max.set((double) TrainControllerState.MAX_CONFIGURED_SPEED);
        maxSpeed.step.set(1.0);
        maxSpeed.format.set(new INumberFormatAdapter.DecimalNumberFormat(0));
        physics = window.addComponent(new DLCycleButton<>(335, 267, 155, 20));
        physics.items.add(Text.translatable(LANG + "physics_legacy").getString());
        physics.items.add(Text.translatable(LANG + "physics_realbuild").getString());
        physics.textFormat.set(src -> Text.literal(src.selectedItem.get().orElse("")));
        physics.selectedIndex.set(0);
        status = label(window, 10, 299, 300, "loading");
        refresh = window.addComponent(new DLButton(325, 294, 100, 20));
        refresh.text.set(Text.translatable(LANG + "reload"));

        type.addEventListener(DLCycleButton.SelectedItemChanged.class, (src, event) -> {
            updateVisibility();
            markDirty();
            return false;
        });
        mode.addEventListener(DLCycleButton.SelectedItemChanged.class, (src, event) -> {
            markDirty();
            return false;
        });
        afb.addEventListener(DLCycleButton.SelectedItemChanged.class, (src, event) -> {
            markDirty();
            return false;
        });
        physics.addEventListener(DLCycleButton.SelectedItemChanged.class, (src, event) -> {
            updateVisibility();
            markDirty();
            return false;
        });
        acceleration.addEventListener(DLNumberPicker.ValueChangedEvent.class, (src, event) -> {
            markDirty();
            return false;
        });
        brakeDeceleration.addEventListener(DLNumberPicker.ValueChangedEvent.class, (src, event) -> {
            markDirty();
            return false;
        });
        maxSpeed.addEventListener(DLNumberPicker.ValueChangedEvent.class, (src, event) -> {
            markDirty();
            return false;
        });
        notches.addEventListener(DLNumberPicker.ValueChangedEvent.class, (src, event) -> {
            markDirty();
            return false;
        });
        apply.addEventListener(DLGuiStandardEvents.ClickEvent.class, (src, event) -> {
            save();
            return false;
        });
        refresh.addEventListener(DLGuiStandardEvents.ClickEvent.class, (src, event) -> {
            query();
            return false;
        });
        window.addEventListener(DLGuiStandardEvents.CloseEvent.class, (src, event) -> {
            if (active == this) active = null;
            return false;
        });
        updateVisibility();
        setEditable(false);
    }

    private static DLRichTextLabel label(DLWindow window, int x, int y, int width, String key) {
        DLRichTextLabel label = window.addComponent(new DLRichTextLabel(x, y, width, 18));
        label.text.get().set(Text.translatable(LANG + key).getString());
        return label;
    }

    private void updateVisibility() {
        boolean visible = type.selectedIndex.get() == TrainControllerState.Type.NOTCHED_THROTTLE.ordinal();
        modeLabel.visible.set(visible);
        mode.visible.set(visible);
        notchLabel.visible.set(visible);
        notches.visible.set(visible);
        afbLabel.visible.set(!visible);
        afb.visible.set(!visible);
        boolean legacy = physics.selectedIndex.get() == 0;
        accelerationLabel.visible.set(legacy);
        acceleration.visible.set(legacy);
        brakeDecelerationLabel.visible.set(legacy);
        brakeDeceleration.visible.set(legacy);
        realismAccelerationVisibility.accept(legacy);
    }

    private void setEditable(boolean enabled) {
        type.enabled.set(enabled);
        acceleration.enabled.set(enabled);
        brakeDeceleration.enabled.set(enabled);
        maxSpeed.enabled.set(enabled);
        mode.enabled.set(enabled);
        notches.enabled.set(enabled);
        afb.enabled.set(enabled);
        physics.enabled.set(enabled);
        apply.enabled.set(enabled && !conflicted);
    }

    private void markDirty() {
        if (!updating && serverConfiguration != null) {
            dirty = true;
            setStatus(conflicted ? "changed_elsewhere" : "unsaved");
        }
    }

    private void setStatus(String key) {
        status.text.get().set(Text.translatable(LANG + key).getString());
    }

    private PacketByteBuf beginRequest(boolean save) {
        if (station == null) {
            setStatus("no_station");
            refresh.enabled.set(false);
            return null;
        }
        if (!ClientPlayNetworking.canSend(StationTrainControlNetworking.QUERY)
                || !ClientPlayNetworking.canSend(StationTrainControlNetworking.CONFIGURE_V5)) {
            setStatus("unavailable");
            return null;
        }
        pending = ++nextRequest;
        if (pending == -1) pending = ++nextRequest;
        saving = save;
        requestStarted = System.nanoTime();
        setEditable(false);
        refresh.enabled.set(false);
        setStatus(save ? "saving" : "loading");
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeVarInt(pending);
        packet.writeBlockPos(station);
        packet.writeUuid(trainId);
        return packet;
    }

    private void query() {
        PacketByteBuf packet = beginRequest(false);
        if (packet != null) ClientPlayNetworking.send(StationTrainControlNetworking.QUERY, packet);
    }

    private void save() {
        double count = notches.value.get();
        int selectedType = type.selectedIndex.get();
        int selectedMode = mode.selectedIndex.get();
        double maximum = acceleration.value.get();
        double braking = brakeDeceleration.value.get();
        double speed = maxSpeed.value.get();
        if (!Double.isFinite(count) || count != Math.rint(count)
                || !Double.isFinite(speed) || speed != Math.rint(speed)
                || speed < 0 || speed > TrainControllerState.MAX_CONFIGURED_SPEED
                || !TrainControlNetworking.validConfiguration(selectedType, maximum, braking, selectedMode, (int) count)) {
            setStatus("invalid");
            return;
        }
        PacketByteBuf packet = beginRequest(true);
        if (packet == null) return;
        packet.writeVarInt(selectedType);
        packet.writeDouble(maximum);
        packet.writeVarInt(selectedMode);
        packet.writeVarInt((int) count);
        packet.writeDouble(braking);
        packet.writeBoolean(afb.selectedIndex.get() == 1);
        packet.writeVarInt((int) speed);
        packet.writeBoolean(physics.selectedIndex.get() == 1);
        ClientPlayNetworking.send(StationTrainControlNetworking.CONFIGURE_V5, packet);
    }

    private void receive(int result, NbtCompound nbt) {
        pending = -1;
        refresh.enabled.set(true);
        if (result != StationTrainControlNetworking.SUCCESS || nbt == null) {
            setEditable(false);
            setStatus(result == StationTrainControlNetworking.INVALID_CONFIGURATION ? "invalid" : "not_available");
            return;
        }
        TrainControllerState state = new TrainControllerState();
        state.readNbt(nbt);
        showState(state);
        setEditable(true);
        setStatus(saving ? "saved" : "loaded");
    }

    private void showState(TrainControllerState state) {
        updating = true;
        type.selectedIndex.set(state.type().ordinal());
        acceleration.value.set(state.maxAcceleration());
        brakeDeceleration.value.set(state.maxBrakeDeceleration());
        maxSpeed.value.set((double) state.maxSpeed());
        mode.selectedIndex.set(state.notchMode().ordinal());
        notches.value.set((double) state.maxNotches());
        afb.selectedIndex.set(state.afbFitted() ? 1 : 0);
        physics.selectedIndex.set(state.realbuildPhysics() ? 1 : 0);
        updating = false;
        dirty = false;
        conflicted = false;
        serverConfiguration = Configuration.from(state);
        updateVisibility();
    }
}
