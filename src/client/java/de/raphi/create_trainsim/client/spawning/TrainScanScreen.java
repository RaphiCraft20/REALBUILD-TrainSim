package de.raphi.create_trainsim.client.spawning;

import de.raphi.create_trainsim.spawning.TrainSpawnNetworking;
import de.raphi.create_trainsim.spawning.TrainTemplate;
import de.raphi.create_trainsim.spawning.TrainTemplateLabels;
import de.raphi.create_trainsim.spawning.TrainLibraryAdminNetworking;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;

final class TrainScanScreen extends Screen {
    private static final String[] LABELS = { "name", "category", "class", "carriages", "livery" };
    private final int entity;
    private final UUID train;
    private final String[] draft;
    private final TrainAdminScreen admin;
    private final TrainTemplate original;
    private Text status = TrainSpawnClient.text("scan_hint");
    private ButtonWidget save;
    private boolean pending;
    private long sentAt;
    private int request = -1;
    private boolean denied;

    TrainScanScreen(int entity, UUID train, String name, int count) {
        super(TrainSpawnClient.text("scan_title"));
        this.entity = entity;
        this.train = train;
        admin = null;
        original = null;
        draft = new String[] { name.substring(0, Math.min(name.length(), TrainTemplate.MAX_TEXT)),
            TrainSpawnClient.text("default_category").getString(), "", count > 1 ? Integer.toString(count - 1) : "0",
            TrainSpawnClient.text("default_livery").getString() };
    }

    TrainScanScreen(TrainTemplate template, TrainAdminScreen admin) {
        super(TrainSpawnClient.text("edit_title"));
        this.admin = admin;
        original = template;
        entity = 0;
        train = template.id();
        draft = new String[] { template.name(), template.category(), template.trainClass(),
            template.carriages(), template.livery() };
        status = TrainSpawnClient.text("edit_hint");
    }

    @Override
    protected void init() {
        int left = width / 2 - 160;
        for (int i = 0; i < draft.length; i++) {
            int index = i;
            TextFieldWidget field = new TextFieldWidget(textRenderer, left + 95, 38 + i * 28, 225, 20,
                TrainSpawnClient.text(LABELS[i]));
            field.setMaxLength(TrainTemplate.MAX_TEXT);
            field.setText(draft[i]);
            field.setChangedListener(value -> {
                draft[index] = value;
                updateSave();
            });
            addDrawableChild(field);
        }
        save = addDrawableChild(ButtonWidget.builder(TrainSpawnClient.text(admin == null ? "save" : "save_changes"), button -> save())
            .dimensions(left, height - 28, 155, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("gui.cancel"), button -> close())
            .dimensions(left + 165, height - 28, 155, 20).build());
        updateSave();
    }

    private void updateSave() {
        if (save != null) save.active = !pending && !denied && Arrays.stream(draft).noneMatch(String::isBlank);
    }

    private void save() {
        var channel = admin == null ? TrainSpawnNetworking.SAVE : TrainLibraryAdminNetworking.EDIT;
        if (!ClientPlayNetworking.canSend(channel)) {
            feedback("unavailable", false);
            return;
        }
        PacketByteBuf packet = PacketByteBufs.create();
        if (admin == null) {
            packet.writeVarInt(entity);
            packet.writeUuid(train);
        } else {
            request = admin.beginRequest();
            packet.writeVarInt(request);
            packet.writeUuid(original.id());
            original.labels().write(packet);
        }
        new TrainTemplateLabels(draft[0].strip(), draft[1].strip(), draft[2].strip(),
            draft[3].strip(), draft[4].strip()).write(packet);
        ClientPlayNetworking.send(channel, packet);
        pending = true;
        sentAt = System.nanoTime();
        status = TrainSpawnClient.text("saving");
        updateSave();
    }

    void adminFeedback(int request, String key, boolean success) {
        if (admin == null || this.request != request) return;
        admin.feedback(request, key, success);
        if (key.equals("admin_not_allowed")) denied = true;
        feedback(key, success);
    }

    void adminCatalog(int request, List<TrainTemplate> templates) {
        if (admin != null) admin.receive(request, templates);
    }

    @Override
    public void close() {
        if (admin == null) super.close();
        else client.setScreen(admin);
    }

    void scanFeedback(String key, boolean success) {
        if (admin == null) feedback(key, success);
    }

    private void feedback(String key, boolean success) {
        pending = false;
        if (success) {
            close();
            return;
        }
        status = Text.translatable("message.create_trainsim.spawn." + key);
        updateSave();
    }

    @Override
    public void tick() {
        if (pending && System.nanoTime() - sentAt > 10_000_000_000L) {
            pending = false;
            status = TrainSpawnClient.text("timeout");
            updateSave();
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 15, 0xFFFFFF);
        for (int i = 0; i < draft.length; i++) {
            context.drawTextWithShadow(textRenderer, TrainSpawnClient.text(LABELS[i]),
                width / 2 - 160, 44 + i * 28, 0xCCCCCC);
        }
        context.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(status.getString(), width - 20),
            width / 2, height - 43, 0xCCCCCC);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
