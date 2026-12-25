package de.raphi.create_trainsim.client;

import de.raphi.create_trainsim.physics.ConsistPhysics;
import de.raphi.create_trainsim.physics.RailAdhesion;
import de.raphi.create_trainsim.physics.VehiclePhysics;
import de.raphi.create_trainsim.physics.VehiclePhysicsNbt;
import de.raphi.create_trainsim.physics.VehiclePhysicsNetworking;
import de.raphi.create_trainsim.physics.VehiclePhysicsEntry;
import de.raphi.create_trainsim.physics.VehiclePhysicsGroups;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;

public final class VehiclePhysicsScreen extends Screen {
    private static final String LANG = "screen.create_trainsim.vehicle.";
    private static int nextRequest;
    private final Screen parent;
    private final int anchor;
    private final UUID train;
    private final int index;
    private final String[] draft = { "40", "0", "0", "0", "", "", "", "" };
    private final TextFieldWidget[] fields = new TextFieldWidget[8];
    private boolean powered;
    private VehiclePhysics.BrakeEquipment brakeEquipment = VehiclePhysics.BrakeEquipment.DISC;
    private boolean loaded;
    private boolean firstInit = true;
    private boolean realbuildEnabled;
    private boolean savingRequest;
    private int pending = -1;
    private long started;
    private NbtCompound previous = new NbtCompound();
    private NbtList vehicles = new NbtList();
    private int[] axleCounts = new int[0];
    private int groupFirst;
    private int groupLast;
    private int[] groupLayout = new int[0];
    private double dryAdhesion = RailAdhesion.DRY;
    private Text status = Text.translatable(LANG + "loading");
    private ButtonWidget poweredButton;
    private ButtonWidget saveButton;
    private ButtonWidget totalsButton;
    private ButtonWidget groupButton;
    private ButtonWidget equipmentButton;

    public VehiclePhysicsScreen(Screen parent, int anchor, UUID train, int index) {
        super(Text.translatable(LANG + "title", index + 1));
        this.parent = parent;
        this.anchor = anchor;
        this.train = train;
        this.index = index;
        this.groupFirst = index;
        this.groupLast = index;
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(VehiclePhysicsNetworking.RESULT, (client, handler, buffer, sender) -> {
            int request = buffer.readVarInt();
            int result = buffer.readVarInt();
            NbtCompound data = buffer.readNbt();
            client.execute(() -> {
                if (client.currentScreen instanceof VehiclePhysicsScreen screen && screen.pending == request) {
                    screen.receive(result, data);
                }
            });
        });
    }

    @Override
    protected void init() {
        int left = width / 2 - 150;
        poweredButton = addDrawableChild(ButtonWidget.builder(Text.empty(), button -> {
            powered = !powered;
            updateControls();
        }).dimensions(left, 29, 145, 20).build());
        groupButton = addDrawableChild(ButtonWidget.builder(Text.empty(), button -> {
            if (client != null) client.setScreen(new GroupScreen());
        }).dimensions(left + 155, 29, 145, 20).build());
        equipmentButton = addDrawableChild(ButtonWidget.builder(Text.empty(), button -> {
            VehiclePhysics.BrakeEquipment[] choices = VehiclePhysics.BrakeEquipment.values();
            brakeEquipment = choices[(brakeEquipment.ordinal() + 1) % choices.length];
            updateControls();
        }).dimensions(left, 191, 300, 20).build());
        int[] xs = { left, left + 155, left, left + 155, left, left, left + 103, left + 206 };
        int[] ys = { 60, 60, 92, 92, 124, 156, 156, 156 };
        int[] widths = { 145, 145, 145, 145, 300, 94, 94, 94 };
        for (int i = 0; i < fields.length; i++) {
            TextFieldWidget field = new TextFieldWidget(textRenderer, xs[i], ys[i], widths[i], 20, Text.empty());
            field.setMaxLength(i == 4 ? 1024 : 32);
            field.setText(draft[i]);
            final int fieldIndex = i;
            field.setChangedListener(value -> draft[fieldIndex] = value);
            fields[i] = addDrawableChild(field);
        }
        int bottom = height - 24;
        addDrawableChild(ButtonWidget.builder(Text.translatable(LANG + "reload"), button -> query())
            .dimensions(left, bottom, 70, 20).build());
        saveButton = addDrawableChild(ButtonWidget.builder(Text.translatable(LANG + "save"), button -> save())
            .dimensions(left + 74, bottom, 70, 20).build());
        totalsButton = addDrawableChild(ButtonWidget.builder(Text.translatable(LANG + "totals"), button -> {
            if (client != null) client.setScreen(new VehicleSummaryScreen(this, vehicles, dryAdhesion));
        }).dimensions(left + 148, bottom, 76, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable(LANG + "back"), button -> close())
            .dimensions(left + 228, bottom, 72, 20).build());
        updateControls();
        if (firstInit) {
            firstInit = false;
            query();
        }
    }

    private void updateControls() {
        poweredButton.setMessage(Text.translatable(LANG + (powered ? "powered" : "unpowered")));
        poweredButton.active = loaded && pending == -1;
        groupButton.setMessage(Text.translatable(LANG + "group_button", groupFirst + 1, groupLast + 1));
        groupButton.active = loaded && pending == -1;
        equipmentButton.setMessage(Text.translatable(LANG + "equipment",
            Text.translatable(LANG + "equipment_" + brakeEquipment.name().toLowerCase(Locale.ROOT))));
        equipmentButton.active = loaded && pending == -1;
        for (int i = 0; i < fields.length; i++) {
            fields[i].setEditable(loaded && pending == -1 && (i == 0 || i >= 5 || powered));
        }
        saveButton.active = loaded && pending == -1;
        totalsButton.active = loaded && pending == -1;
    }

    private PacketByteBuf beginRequest(boolean save) {
        if (pending != -1) return null;
        if (!ClientPlayNetworking.canSend(save ? VehiclePhysicsNetworking.SAVE_V2 : VehiclePhysicsNetworking.QUERY_V2)) {
            status = Text.translatable(LANG + "unavailable");
            return null;
        }
        pending = ++nextRequest;
        if (pending == -1) pending = ++nextRequest;
        started = System.nanoTime();
        savingRequest = save;
        status = Text.translatable(LANG + (save ? "saving" : "loading"));
        updateControls();
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeVarInt(pending);
        packet.writeVarInt(anchor);
        packet.writeUuid(train);
        packet.writeVarInt(index);
        return packet;
    }

    private void query() {
        PacketByteBuf packet = beginRequest(false);
        if (packet != null) ClientPlayNetworking.send(VehiclePhysicsNetworking.QUERY_V2, packet);
    }

    private void save() {
        VehiclePhysics value;
        try {
            Set<Integer> axles = new HashSet<>();
            if (powered && !draft[4].isBlank()) {
                for (String token : draft[4].split(",", -1)) {
                    if (!axles.add(Integer.parseInt(token.trim()))) throw new IllegalArgumentException("Duplicate axle");
                }
            }
            Map<VehiclePhysics.BrakeMode, Double> brakes = new EnumMap<>(VehiclePhysics.BrakeMode.class);
            for (int i = 0; i < 3; i++) {
                if (!draft[5 + i].isBlank()) {
                    brakes.put(VehiclePhysics.BrakeMode.values()[i], Double.parseDouble(draft[5 + i].trim()));
                }
            }
            value = new VehiclePhysics(powered, Double.parseDouble(draft[0].trim()),
                powered ? Double.parseDouble(draft[1].trim()) : 0,
                powered ? Double.parseDouble(draft[2].trim()) : 0,
                powered ? Double.parseDouble(draft[3].trim()) : 0, axles, brakes, brakeEquipment);
        } catch (IllegalArgumentException exception) {
            status = Text.translatable(LANG + "invalid");
            return;
        }
        PacketByteBuf packet = beginRequest(true);
        if (packet == null) return;
        packet.writeNbt(previous);
        NbtCompound proposed = new NbtCompound();
        proposed.put("Physics", VehiclePhysicsNbt.write(value));
        proposed.putInt("First", groupFirst);
        proposed.putInt("Last", groupLast);
        proposed.putIntArray("Layouts", groupLayout);
        packet.writeNbt(proposed);
        ClientPlayNetworking.send(VehiclePhysicsNetworking.SAVE_V2, packet);
    }

    private void receive(int result, NbtCompound data) {
        pending = -1;
        if (result != VehiclePhysicsNetworking.SUCCESS || data == null || data.getInt("Index") != index) {
            status = Text.translatable(LANG + (result == VehiclePhysicsNetworking.CONFLICT ? "conflict"
                : result == VehiclePhysicsNetworking.INVALID ? "invalid" : "unavailable"));
            if (result == VehiclePhysicsNetworking.CONFLICT || result == VehiclePhysicsNetworking.UNAVAILABLE) loaded = false;
            updateControls();
            return;
        }
        boolean physicsDisabled = savingRequest && realbuildEnabled && !data.getBoolean("Enabled");
        NbtList received = data.getList("Vehicles", NbtElement.COMPOUND_TYPE);
        if (index < 0 || index >= received.size()) {
            loaded = false;
            status = Text.translatable(LANG + "unavailable");
            updateControls();
            return;
        }
        double receivedDryAdhesion = data.contains("DryAdhesion", NbtElement.DOUBLE_TYPE)
            ? data.getDouble("DryAdhesion") : RailAdhesion.DRY;
        if (!Double.isFinite(receivedDryAdhesion) || receivedDryAdhesion <= 0) {
            loaded = false;
            status = Text.translatable(LANG + "invalid_server");
            updateControls();
            return;
        }
        dryAdhesion = receivedDryAdhesion;
        realbuildEnabled = data.getBoolean("Enabled");
        int[] receivedAxles = data.getIntArray("AxleCounts");
        if (receivedAxles.length != received.size() * 2) {
            loaded = false;
            status = Text.translatable(LANG + "invalid_server");
            updateControls();
            return;
        }
        vehicles = received.copy();
        axleCounts = receivedAxles;
        previous = new NbtCompound();
        previous.put("Vehicles", vehicles.copy());
        NbtCompound selected = received.getCompound(index);
        if (!selected.isEmpty()) {
            try {
                List<VehiclePhysicsEntry> entries = readEntries(received);
                VehiclePhysicsGroups.vehicles(entries);
                VehiclePhysicsEntry entry = entries.get(index);
                VehiclePhysics value = entry.physics();
                VehiclePhysicsEntry.Group group = entry.group();
                groupFirst = group == null ? index : index - group.index();
                groupLast = group == null ? index : groupFirst + group.size() - 1;
                groupLayout = new int[(groupLast - groupFirst + 1) * 2];
                for (int i = groupFirst; i <= groupLast; i++) {
                    VehiclePhysicsEntry.Group part = entries.get(i).group();
                    groupLayout[(i - groupFirst) * 2] = part == null ? axleCounts[i * 2] : part.firstAxles();
                    groupLayout[(i - groupFirst) * 2 + 1] = part == null ? axleCounts[i * 2 + 1] : part.secondAxles();
                }
                powered = value.powered();
                brakeEquipment = value.brakeEquipment();
                draft[0] = number(value.massTonnes());
                draft[1] = number(value.powerKw());
                draft[2] = number(value.startingEffortKn());
                draft[3] = number(value.drivenAxleLoadTonnes());
                draft[4] = value.drivenAxles().stream().sorted().map(String::valueOf)
                    .collect(java.util.stream.Collectors.joining(","));
                for (int i = 0; i < 3; i++) {
                    Double weight = value.brakeWeightsTonnes().get(VehiclePhysics.BrakeMode.values()[i]);
                    draft[5 + i] = weight == null ? "" : number(weight);
                }
            } catch (IllegalArgumentException exception) {
                loaded = false;
                status = Text.translatable(LANG + "invalid_server");
                updateControls();
                return;
            }
        } else {
            groupFirst = index;
            groupLast = index;
            groupLayout = new int[] { axleCounts[index * 2], axleCounts[index * 2 + 1] };
        }
        for (int i = 0; i < fields.length; i++) fields[i].setText(draft[i]);
        loaded = true;
        status = Text.translatable(LANG + (physicsDisabled ? "group_incomplete"
            : selected.isEmpty() ? "not_configured" : "loaded"));
        updateControls();
    }

    private static List<VehiclePhysicsEntry> readEntries(NbtList data) {
        List<VehiclePhysicsEntry> entries = new ArrayList<>();
        for (int i = 0; i < data.size(); i++) entries.add(VehiclePhysicsEntry.read(data.getCompound(i)));
        return entries;
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, "%s", value);
    }

    @Override
    public void tick() {
        if (pending != -1 && System.nanoTime() - started > 10_000_000_000L) {
            pending = -1;
            loaded = false;
            status = Text.translatable(LANG + "timeout");
            updateControls();
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        int left = width / 2 - 150;
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, 0xffffff);
        String[] labels = { "mass", "power", "effort", "axle_load", "axles", "brake_g", "brake_p", "brake_r" };
        for (int i = 0; i < fields.length; i++) {
            context.drawTextWithShadow(textRenderer, Text.translatable(LANG + labels[i]),
                fields[i].getX(), fields[i].getY() - 10, 0xffffff);
        }
        context.drawTextWithShadow(textRenderer, status, left, 179, 0xffff80);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(parent);
    }

    private final class GroupScreen extends Screen {
        private TextFieldWidget first;
        private TextFieldWidget last;
        private TextFieldWidget layout;
        private Text message = Text.translatable(LANG + "group_warning");

        private GroupScreen() {
            super(Text.translatable(LANG + "group_title"));
        }

        @Override
        protected void init() {
            int left = width / 2 - 150;
            first = addDrawableChild(new TextFieldWidget(textRenderer, left, 45, 145, 20, Text.empty()));
            last = addDrawableChild(new TextFieldWidget(textRenderer, left + 155, 45, 145, 20, Text.empty()));
            first.setMaxLength(6);
            last.setMaxLength(6);
            first.setText(Integer.toString(groupFirst + 1));
            last.setText(Integer.toString(groupLast + 1));
            layout = addDrawableChild(new TextFieldWidget(textRenderer, left, 85, 300, 20, Text.empty()));
            layout.setMaxLength(1024);
            layout.setText(formatLayout(groupLayout));
            addDrawableChild(ButtonWidget.builder(Text.translatable(LANG + "group_detect"), button -> detect())
                .dimensions(left, 110, 145, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.translatable(LANG + "group_apply"), button -> apply())
                .dimensions(left + 155, 110, 145, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.translatable(LANG + "back"), button -> close())
                .dimensions(width / 2 - 50, height - 24, 100, 20).build());
        }

        private int[] range() {
            int start = Integer.parseInt(first.getText().trim()) - 1;
            int end = Integer.parseInt(last.getText().trim()) - 1;
            if (start < 0 || end < start || end >= vehicles.size() || index < start || index > end) {
                throw new IllegalArgumentException("Invalid range");
            }
            return new int[] { start, end };
        }

        private void detect() {
            try {
                int[] range = range();
                int[] counts = new int[(range[1] - range[0] + 1) * 2];
                System.arraycopy(axleCounts, range[0] * 2, counts, 0, counts.length);
                layout.setText(formatLayout(counts));
                message = Text.translatable(LANG + "group_detected");
            } catch (IllegalArgumentException exception) {
                message = Text.translatable(LANG + "group_invalid");
            }
        }

        private void apply() {
            try {
                int[] range = range();
                String[] parts = layout.getText().split(",", -1);
                if (parts.length != range[1] - range[0] + 1) throw new IllegalArgumentException("Invalid layout");
                int[] counts = new int[parts.length * 2];
                for (int i = 0; i < parts.length; i++) {
                    String[] bogeys = parts[i].trim().split("/", -1);
                    if (bogeys.length > 2) throw new IllegalArgumentException("Invalid bogeys");
                    counts[i * 2] = Integer.parseInt(bogeys[0].trim());
                    counts[i * 2 + 1] = bogeys.length == 2 ? Integer.parseInt(bogeys[1].trim()) : 0;
                    boolean hasTwo = axleCounts[(range[0] + i) * 2 + 1] != 0;
                    if (counts[i * 2] < 1 || counts[i * 2] > VehiclePhysics.MAX_AXLE_NUMBER
                            || counts[i * 2 + 1] < 0 || counts[i * 2 + 1] > VehiclePhysics.MAX_AXLE_NUMBER
                            || hasTwo != (counts[i * 2 + 1] > 0)) throw new IllegalArgumentException("Invalid axles");
                }
                groupFirst = range[0];
                groupLast = range[1];
                groupLayout = counts;
                close();
            } catch (IllegalArgumentException exception) {
                message = Text.translatable(LANG + "group_invalid");
            }
        }

        private String formatLayout(int[] counts) {
            List<String> parts = new ArrayList<>();
            for (int i = 0; i + 1 < counts.length; i += 2) {
                String part = counts[i] <= 0 ? "?" : Integer.toString(counts[i]);
                if (counts[i + 1] != 0) part += "/" + (counts[i + 1] < 0 ? "?" : counts[i + 1]);
                parts.add(part);
            }
            return String.join(",", parts);
        }

        @Override
        public void render(DrawContext context, int mouseX, int mouseY, float delta) {
            renderBackground(context);
            int left = width / 2 - 150;
            context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, 0xffffff);
            context.drawTextWithShadow(textRenderer, Text.translatable(LANG + "group_first"), left, 35, 0xffffff);
            context.drawTextWithShadow(textRenderer, Text.translatable(LANG + "group_last"), left + 155, 35, 0xffffff);
            context.drawTextWithShadow(textRenderer, Text.translatable(LANG + "group_layout"), left, 75, 0xffffff);
            context.drawCenteredTextWithShadow(textRenderer, Text.translatable(LANG + "group_help"),
                width / 2, 137, 0xffffff);
            context.drawCenteredTextWithShadow(textRenderer, message, width / 2, 151, 0xffff80);
            super.render(context, mouseX, mouseY, delta);
        }

        @Override
        public void close() {
            if (client != null) client.setScreen(VehiclePhysicsScreen.this);
        }
    }

    private static final class VehicleSummaryScreen extends Screen {
        private final Screen parent;
        private final NbtList vehicles;
        private final double dryAdhesion;
        private String speedInput = "";
        private TextFieldWidget speed;

        private VehicleSummaryScreen(Screen parent, NbtList vehicles, double dryAdhesion) {
            super(Text.translatable(LANG + "summary"));
            this.parent = parent;
            this.vehicles = vehicles.copy();
            this.dryAdhesion = dryAdhesion;
        }

        @Override
        protected void init() {
            speed = addDrawableChild(new TextFieldWidget(textRenderer, width / 2 + 40, 150, 100, 20,
                Text.translatable(LANG + "gradient_speed")));
            speed.setMaxLength(32);
            speed.setText(speedInput);
            speed.setChangedListener(value -> speedInput = value);
            addDrawableChild(ButtonWidget.builder(Text.translatable(LANG + "back"), button -> close())
                .dimensions(width / 2 - 50, height - 24, 100, 20).build());
        }

        private Text gradientEstimate(ConsistPhysics consist) {
            if (speedInput.isBlank()) return Text.translatable(LANG + "gradient_enter_speed");
            double kmh;
            try {
                kmh = Double.parseDouble(speedInput.trim());
            } catch (NumberFormatException exception) {
                return Text.translatable(LANG + "gradient_invalid_speed");
            }
            if (!Double.isFinite(kmh) || kmh < 0) return Text.translatable(LANG + "gradient_invalid_speed");
            double gradient = consist.maximumGradientPermille(kmh / 3.6, dryAdhesion);
            if (gradient == 0) return Text.translatable(LANG + "gradient_no_traction");
            return Text.translatable(LANG + "gradient_result", String.format(Locale.ROOT, "%.2f", gradient),
                String.format(Locale.ROOT, "%.2f", gradient / 10));
        }

        @Override
        public void render(DrawContext context, int mouseX, int mouseY, float delta) {
            renderBackground(context);
            context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, 0xffffff);
            List<VehiclePhysics> configured = new ArrayList<>();
            try {
                int configuredCarriages = 0;
                for (VehiclePhysicsGroups.Vehicle vehicle : VehiclePhysicsGroups.vehicles(readEntries(vehicles))) {
                    if (vehicle.physics() != null) {
                        configured.add(vehicle.physics());
                        configuredCarriages += vehicle.end() - vehicle.first();
                    }
                }
                int y = 30;
                context.drawCenteredTextWithShadow(textRenderer,
                    Text.translatable(LANG + "configured", configuredCarriages, vehicles.size()), width / 2, y, 0xffff80);
                ConsistPhysics consist = configured.isEmpty() ? null : new ConsistPhysics(configured);
                if (consist != null) {
                    String[] keys = { "total_mass", "total_power", "specific_power", "total_effort" };
                    double[] values = { consist.massTonnes(), consist.powerKw(), consist.specificPowerKwPerTonne(),
                        consist.startingEffortKn() };
                    for (int i = 0; i < keys.length; i++) {
                        y += 15;
                        context.drawCenteredTextWithShadow(textRenderer,
                            Text.translatable(LANG + keys[i], String.format(Locale.ROOT, "%.2f", values[i])),
                            width / 2, y, 0xffffff);
                    }
                    for (VehiclePhysics.BrakeMode mode : VehiclePhysics.BrakeMode.values()) {
                        y += 15;
                        context.drawCenteredTextWithShadow(textRenderer, Text.translatable(LANG + "total_brake",
                            mode.name(), String.format(Locale.ROOT, "%.2f", consist.brakeWeightsTonnes().get(mode)),
                            String.format(Locale.ROOT, "%.2f", consist.brakePercentage(mode))), width / 2, y, 0xffffff);
                    }
                }
                context.drawTextWithShadow(textRenderer, Text.translatable(LANG + "gradient_speed"),
                    width / 2 - 145, 156, 0xffffff);
                Text estimate = consist != null && configuredCarriages == vehicles.size()
                    ? gradientEstimate(consist) : Text.translatable(LANG + "gradient_incomplete");
                context.drawCenteredTextWithShadow(textRenderer, estimate, width / 2, 178, 0xffffff);
                context.drawCenteredTextWithShadow(textRenderer, Text.translatable(LANG + "gradient_assumptions"),
                    width / 2, 193, 0xffff80);
            } catch (IllegalArgumentException exception) {
                context.drawCenteredTextWithShadow(textRenderer, Text.translatable(LANG + "invalid_server"),
                    width / 2, 30, 0xff5555);
            }
            super.render(context, mouseX, mouseY, delta);
        }

        @Override
        public void close() {
            if (client != null) client.setScreen(parent);
        }
    }
}
