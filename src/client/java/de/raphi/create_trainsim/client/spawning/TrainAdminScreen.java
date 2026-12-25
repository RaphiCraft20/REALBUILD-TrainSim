package de.raphi.create_trainsim.client.spawning;

import de.raphi.create_trainsim.spawning.TrainLibraryAdminNetworking;
import de.raphi.create_trainsim.spawning.TrainTemplate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;

final class TrainAdminScreen extends Screen {
    private static int nextRequest;
    private final List<ButtonWidget> rowButtons = new ArrayList<>();
    private List<TrainTemplate> templates;
    private TrainTemplate selected;
    private ButtonWidget edit;
    private ButtonWidget remove;
    private ButtonWidget refresh;
    private ButtonWidget previous;
    private ButtonWidget next;
    private Text status = TrainSpawnClient.text("admin_hint");
    private String search = "";
    private int page;
    private int pageSize;
    private int pageCount = 1;
    private int request = -1;
    private boolean waiting;
    private boolean denied;
    private long sentAt;

    TrainAdminScreen(List<TrainTemplate> templates) {
        super(TrainSpawnClient.text("admin_title"));
        this.templates = List.copyOf(templates);
    }

    @Override
    protected void init() {
        pageSize = Math.max(1, (height - 170) / 24);
        int contentWidth = Math.min(420, width - 20);
        int left = (width - contentWidth) / 2;
        int half = (contentWidth - 10) / 2;
        TextFieldWidget filter = new TextFieldWidget(textRenderer, left, 36, contentWidth, 20,
            TrainSpawnClient.text("search"));
        filter.setPlaceholder(TrainSpawnClient.text("search"));
        filter.setText(search);
        filter.setChangedListener(value -> {
            search = value;
            page = 0;
            rebuildRows();
        });
        addDrawableChild(filter);
        previous = addDrawableChild(ButtonWidget.builder(Text.literal("<"), button -> {
            page--;
            rebuildRows();
        }).dimensions(left, height - 80, 35, 20).build());
        next = addDrawableChild(ButtonWidget.builder(Text.literal(">"), button -> {
            page++;
            rebuildRows();
        }).dimensions(left + contentWidth - 35, height - 80, 35, 20).build());
        edit = addDrawableChild(ButtonWidget.builder(TrainSpawnClient.text("edit"), button ->
            client.setScreen(new TrainScanScreen(selected, this)))
            .dimensions(left, height - 54, half, 20).build());
        remove = addDrawableChild(ButtonWidget.builder(TrainSpawnClient.text("remove_preset"), button -> confirmRemoval())
            .dimensions(left + half + 10, height - 54, half, 20).build());
        refresh = addDrawableChild(ButtonWidget.builder(TrainSpawnClient.text("refresh"), button -> refresh())
            .dimensions(left, height - 28, half, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("gui.done"), button -> close())
            .dimensions(left + half + 10, height - 28, half, 20).build());
        rebuildRows();
    }

    private void rebuildRows() {
        if (edit == null) return;
        for (ButtonWidget button : rowButtons) remove(button);
        rowButtons.clear();
        String query = search.toLowerCase(Locale.ROOT);
        List<TrainTemplate> rows = templates.stream().filter(template ->
            Stream.of(template.name(), template.category(), template.trainClass(), template.carriages(),
                template.livery(), template.author().toString())
                .anyMatch(value -> value.toLowerCase(Locale.ROOT).contains(query)))
            .sorted(Comparator.comparing(TrainTemplate::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(template -> template.id().toString())).toList();
        pageCount = Math.max(1, (rows.size() + pageSize - 1) / pageSize);
        page = Math.max(0, Math.min(page, pageCount - 1));
        int contentWidth = Math.min(420, width - 20);
        int left = (width - contentWidth) / 2;
        for (int i = 0; i < pageSize && page * pageSize + i < rows.size(); i++) {
            TrainTemplate template = rows.get(page * pageSize + i);
            String label = (selected != null && selected.id().equals(template.id()) ? "> " : "")
                + template.name() + " | " + template.trainClass();
            Text details = Text.literal(template.name() + "\n" + template.category() + " / " + template.trainClass()
                + "\n" + template.carriages() + " / " + template.livery() + "\n"
                + TrainSpawnClient.text("author").getString() + ": " + template.author());
            ButtonWidget button = ButtonWidget.builder(
                Text.literal(textRenderer.trimToWidth(label, contentWidth - 15)), clicked -> {
                    selected = template;
                    rebuildRows();
                }).dimensions(left, 64 + i * 24, contentWidth, 20).tooltip(Tooltip.of(details)).build();
            button.active = !waiting && !denied;
            rowButtons.add(addDrawableChild(button));
        }
        edit.active = remove.active = selected != null && !waiting && !denied;
        refresh.active = !waiting && !denied;
        previous.active = page > 0 && !waiting;
        next.active = page + 1 < pageCount && !waiting;
    }

    int beginRequest() {
        request = ++nextRequest;
        waiting = true;
        sentAt = System.nanoTime();
        status = TrainSpawnClient.text("loading");
        rebuildRows();
        return request;
    }

    private void refresh() {
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeVarInt(beginRequest());
        ClientPlayNetworking.send(TrainLibraryAdminNetworking.LIST, packet);
    }

    private void confirmRemoval() {
        TrainTemplate template = selected;
        client.setScreen(new ConfirmScreen(confirmed -> {
            client.setScreen(this);
            if (!confirmed) return;
            PacketByteBuf packet = PacketByteBufs.create();
            packet.writeVarInt(beginRequest());
            packet.writeUuid(template.id());
            template.labels().write(packet);
            ClientPlayNetworking.send(TrainLibraryAdminNetworking.REMOVE, packet);
        }, TrainSpawnClient.text("remove_title"),
            Text.translatable(TrainSpawnClient.LANG + "remove_confirm", template.name())));
    }

    void receive(int request, List<TrainTemplate> values) {
        if (this.request != request) return;
        templates = List.copyOf(values);
        if (selected != null) {
            var id = selected.id();
            selected = templates.stream().filter(template -> template.id().equals(id)).findFirst().orElse(null);
        }
        waiting = false;
        this.request = -1;
        if (status.equals(TrainSpawnClient.text("loading"))) status = TrainSpawnClient.text("admin_hint");
        rebuildRows();
    }

    void feedback(int request, String key, boolean success) {
        if (this.request != request) return;
        waiting = false;
        status = Text.translatable("message.create_trainsim.spawn." + key);
        if (key.equals("admin_not_allowed")) denied = true;
        if (success && key.equals("preset_removed")) selected = null;
        rebuildRows();
    }

    @Override
    public void tick() {
        if (waiting && System.nanoTime() - sentAt > 10_000_000_000L) {
            waiting = false;
            status = TrainSpawnClient.text("timeout");
            rebuildRows();
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 12, 0xFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(status.getString(), width - 20),
            width / 2, height - 99, 0xCCCCCC);
        context.drawCenteredTextWithShadow(textRenderer, (page + 1) + " / " + pageCount,
            width / 2, height - 74, 0xFFFFFF);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
