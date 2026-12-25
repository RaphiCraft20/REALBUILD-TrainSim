package de.raphi.create_trainsim.client.spawning;

import com.simibubi.create.Create;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import de.raphi.create_trainsim.spawning.TrainLibrarySelection;
import de.raphi.create_trainsim.spawning.TrainLibrarySelection.ClassKey;
import de.raphi.create_trainsim.spawning.TrainSpawnMaterials;
import de.raphi.create_trainsim.spawning.TrainSpawnNetworking;
import de.raphi.create_trainsim.spawning.TrainTemplate;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtTagSizeTracker;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;

final class TrainCatalogScreen extends Screen {
    private static int nextRequest;
    private static final long TIMEOUT = 10_000_000_000L;
    private record Card(ClassKey key, TrainTemplate template, int x, int y, int width, int height) {}

    private List<TrainTemplate> templates = List.of();
    private List<ClassKey> classes = List.of();
    private final List<Card> cards = new ArrayList<>();
    private final Map<UUID, TrainLibraryModel> models = new HashMap<>();
    private final Set<UUID> failed = new HashSet<>();
    private List<ItemRequirement.StackRequirement> materials = List.of();
    private ClassKey trainClass;
    private String carriages;
    private String livery;
    private TrainTemplate selected;
    private NbtCompound previewData;
    private UUID pendingPreview;
    private UUID pendingModel;
    private int modelRequest;
    private byte[] modelBytes;
    private int modelReceived;
    private long modelSentAt;
    private long lastModelSent;
    private long sentAt;
    private Text status = TrainSpawnClient.text("loading");
    private boolean requested;
    private boolean free;
    private boolean canSpawn;
    private boolean loading = true;
    private int page;
    private int carriagePage;
    private int liveryPage;
    private int materialPage;
    private int pageSize;
    private int columns;
    private int cardWidth;
    private int cardHeight;
    private int gridLeft;
    private String search = "";

    TrainCatalogScreen() {
        super(TrainSpawnClient.text("library"));
    }

    @Override
    protected void init() {
        if (requested) clearModels();
        rebuild();
        if (!requested) {
            requested = true;
            sentAt = System.nanoTime();
            if (ClientPlayNetworking.canSend(TrainSpawnNetworking.LIST)) {
                ClientPlayNetworking.send(TrainSpawnNetworking.LIST, PacketByteBufs.create());
            } else feedback("unavailable");
        }
    }

    void receive(List<TrainTemplate> values, boolean free, boolean canSpawn) {
        templates = List.copyOf(values);
        this.free = free;
        this.canSpawn = canSpawn;
        clearModels();
        pendingPreview = null;
        previewData = null;
        if (trainClass != null && TrainLibrarySelection.carriages(templates, trainClass).isEmpty()) {
            trainClass = null;
        }
        if (trainClass != null) {
            List<String> setups = TrainLibrarySelection.carriages(templates, trainClass);
            if (!setups.contains(carriages)) carriages = setups.get(0);
            List<String> liveries = TrainLibrarySelection.liveries(templates, trainClass, carriages);
            if (!liveries.contains(livery)) livery = TrainLibrarySelection.preferredLivery(liveries);
            updateSelected();
        }
        loading = false;
        status = TrainSpawnClient.text(values.isEmpty() ? "empty" : "choose_class");
        rebuild();
    }

    void preview(UUID id, NbtCompound data) {
        if (!id.equals(pendingPreview) || selected == null || !id.equals(selected.id())) return;
        pendingPreview = null;
        previewData = data;
        materials = TrainSpawnMaterials.read(data.getList("Materials", NbtElement.COMPOUND_TYPE));
        materialPage = 0;
        status = TrainSpawnClient.text(free ? "free" : "materials_hint");
        clearModels();
        rebuild();
    }

    void feedback(String key) {
        loading = false;
        pendingPreview = null;
        status = Text.translatable("message.create_trainsim.spawn." + key);
        rebuild();
    }

    private void updateSelected() {
        selected = TrainLibrarySelection.select(templates, trainClass, carriages, livery);
    }

    private void openClass(ClassKey key) {
        trainClass = key;
        carriages = TrainLibrarySelection.carriages(templates, key).get(0);
        livery = TrainLibrarySelection.preferredLivery(TrainLibrarySelection.liveries(templates, key, carriages));
        carriagePage = liveryPage = 0;
        updateSelected();
        clearModels();
        rebuild();
    }

    private void rebuild() {
        clearChildren();
        cards.clear();
        if (previewData != null) buildMaterials();
        else if (trainClass != null) buildDetail();
        else buildGrid();
        int left = 10;
        addDrawableChild(ButtonWidget.builder(Text.translatable("gui.back"), button -> back())
            .dimensions(left, height - 27, 74, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("gui.cancel"), button -> close())
            .dimensions(width - 84, height - 27, 74, 20).build());
    }

    private void buildGrid() {
        int areaWidth = Math.max(100, width - 32);
        columns = Math.max(1, Math.min(4, areaWidth / 115));
        cardWidth = Math.min(150, (areaWidth - (columns - 1) * 8) / columns);
        cardHeight = 82;
        int rows = Math.max(1, (height - 135) / (cardHeight + 8));
        pageSize = Math.min(12, columns * rows);
        gridLeft = (width - (columns * cardWidth + (columns - 1) * 8)) / 2;
        TextFieldWidget filter = new TextFieldWidget(textRenderer, gridLeft, 35,
            Math.min(220, width - gridLeft - 10), 20, TrainSpawnClient.text("search"));
        filter.setPlaceholder(TrainSpawnClient.text("search"));
        filter.setText(search);
        filter.setChangedListener(value -> {
            search = value;
            page = 0;
            clearModels();
            rebuild();
            setFocused(filterReplacement());
        });
        addDrawableChild(filter);
        classes = TrainLibrarySelection.classes(templates).stream()
            .filter(key -> key.label().toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))).toList();
        page = Math.max(0, Math.min(page, Math.max(0, (classes.size() - 1) / pageSize)));
        for (int i = 0; i < pageSize && page * pageSize + i < classes.size(); i++) {
            ClassKey key = classes.get(page * pageSize + i);
            int x = gridLeft + (i % columns) * (cardWidth + 8);
            int y = 62 + (i / columns) * (cardHeight + 8);
            cards.add(new Card(key, TrainLibrarySelection.representative(templates, key), x, y, cardWidth, cardHeight));
            ButtonWidget button = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> openClass(key))
                .dimensions(x, y, cardWidth, cardHeight).tooltip(Tooltip.of(Text.literal(key.label()))).build());
            button.active = !loading;
        }
        addPageControls(page, classes.size(), pageSize, height - 71, change -> {
            page += change;
            clearModels();
            rebuild();
        });
    }

    private TextFieldWidget filterReplacement() {
        return children().stream().filter(TextFieldWidget.class::isInstance)
            .map(TextFieldWidget.class::cast).findFirst().orElse(null);
    }

    private void buildDetail() {
        int left = 12;
        int panelWidth = Math.max(90, Math.min(170, width / 3));
        int available = Math.max(2, (height - 137) / 2);
        int rows = Math.max(1, (available - 34) / 22);
        List<String> setups = TrainLibrarySelection.carriages(templates, trainClass);
        List<String> liveries = TrainLibrarySelection.liveries(templates, trainClass, carriages);
        carriagePage = Math.min(carriagePage, Math.max(0, (setups.size() - 1) / rows));
        liveryPage = Math.min(liveryPage, Math.max(0, (liveries.size() - 1) / rows));
        addOptions(setups, carriages, carriagePage, rows, left, 46, panelWidth, value -> {
            carriages = value;
            List<String> choices = TrainLibrarySelection.liveries(templates, trainClass, carriages);
            if (!choices.contains(livery)) livery = TrainLibrarySelection.preferredLivery(choices);
            liveryPage = 0;
            updateSelected();
            clearModels();
            rebuild();
        }, change -> { carriagePage += change; rebuild(); });
        addOptions(liveries, livery, liveryPage, rows, left, 46 + available, panelWidth, value -> {
            livery = value;
            updateSelected();
            clearModels();
            rebuild();
        }, change -> { liveryPage += change; rebuild(); });
        ButtonWidget choose = addDrawableChild(ButtonWidget.builder(TrainSpawnClient.text("choose_train"),
            button -> prepare()).dimensions(width / 2 - 60, height - 27, 120, 20).build());
        choose.active = selected != null && pendingPreview == null && !loading;
    }

    private interface Change { void accept(int value); }
    private interface Choice { void accept(String value); }

    private void addOptions(List<String> values, String current, int currentPage, int rows, int x, int y,
            int w, Choice select, Change change) {
        for (int i = 0; i < rows && currentPage * rows + i < values.size(); i++) {
            String value = values.get(currentPage * rows + i);
            String label = (value.equals(current) ? "> " : "") + value;
            ButtonWidget option = addDrawableChild(ButtonWidget.builder(Text.literal(textRenderer.trimToWidth(label, w - 12)),
                b -> select.accept(value)).dimensions(x, y + 12 + i * 22, w, 20)
                .tooltip(Tooltip.of(Text.literal(value))).build());
            option.active = pendingPreview == null;
        }
        if (values.size() > rows) {
            int py = y + 12 + rows * 22;
            ButtonWidget prev = addDrawableChild(ButtonWidget.builder(Text.literal("<"), b -> change.accept(-1))
                .dimensions(x, py, 30, 18).build());
            prev.active = currentPage > 0;
            ButtonWidget next = addDrawableChild(ButtonWidget.builder(Text.literal(">"), b -> change.accept(1))
                .dimensions(x + w - 30, py, 30, 18).build());
            next.active = (currentPage + 1) * rows < values.size();
        }
    }

    private void buildMaterials() {
        int rows = Math.max(1, (height - 115) / 22);
        materialPage = Math.min(materialPage, Math.max(0, (materials.size() - 1) / rows));
        for (int i = 0; i < rows && materialPage * rows + i < materials.size(); i++) {
            ItemRequirement.StackRequirement item = materials.get(materialPage * rows + i);
            String label = item.stack.getCount() + " x " + item.stack.getName().getString();
            if (item.usage == ItemRequirement.ItemUseType.DAMAGE) label += " (" + TrainSpawnClient.text("durability").getString() + ")";
            addDrawableChild(ButtonWidget.builder(Text.literal(textRenderer.trimToWidth(label, Math.min(330, width - 40))),
                b -> {}).dimensions(Math.max(10, (width - 350) / 2), 46 + i * 22, Math.min(350, width - 20), 20).build()).active = false;
        }
        addPageControls(materialPage, materials.size(), rows, height - 71, change -> { materialPage += change; rebuild(); });
        ButtonWidget place = addDrawableChild(ButtonWidget.builder(TrainSpawnClient.text("place"),
            b -> TrainSpawnClient.start(selected, previewData)).dimensions(width / 2 - 60, height - 27, 120, 20).build());
        place.active = canSpawn;
        if (!canSpawn) place.setTooltip(Tooltip.of(Text.translatable("message.create_trainsim.spawn.not_allowed")));
    }

    private void addPageControls(int current, int count, int size, int y, Change change) {
        ButtonWidget prev = addDrawableChild(ButtonWidget.builder(Text.literal("<"), b -> change.accept(-1))
            .dimensions(width / 2 - 75, y, 35, 20).build());
        prev.active = current > 0;
        ButtonWidget next = addDrawableChild(ButtonWidget.builder(Text.literal(">"), b -> change.accept(1))
            .dimensions(width / 2 + 40, y, 35, 20).build());
        next.active = (current + 1) * size < count;
    }

    private void prepare() {
        if (selected == null || pendingPreview != null) return;
        pendingPreview = selected.id();
        sentAt = System.nanoTime();
        status = TrainSpawnClient.text("loading");
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeUuid(selected.id());
        ClientPlayNetworking.send(TrainSpawnNetworking.PREPARE, packet);
        rebuild();
    }

    private void back() {
        pendingPreview = null;
        if (previewData != null) {
            previewData = null;
        } else if (trainClass != null) {
            trainClass = null;
            selected = null;
            clearModels();
        } else {
            client.setScreen(new TrainRadialScreen());
            return;
        }
        status = TrainSpawnClient.text("choose_class");
        rebuild();
    }

    private void clearModels() {
        models.values().forEach(TrainLibraryModel::close);
        models.clear();
        failed.clear();
        pendingModel = null;
        modelBytes = null;
    }

    private void requestModel(UUID id) {
        if (!ClientPlayNetworking.canSend(TrainSpawnNetworking.MODEL_REQUEST)) {
            failed.add(id);
            status = Text.translatable("message.create_trainsim.spawn.unavailable");
            return;
        }
        pendingModel = id;
        modelRequest = ++nextRequest;
        modelReceived = 0;
        modelBytes = null;
        modelSentAt = lastModelSent = System.nanoTime();
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeVarInt(modelRequest);
        packet.writeUuid(id);
        ClientPlayNetworking.send(TrainSpawnNetworking.MODEL_REQUEST, packet);
    }

    void modelError(int request, UUID id, String error) {
        if (request != modelRequest || !id.equals(pendingModel)) return;
        failed.add(id);
        pendingModel = null;
        modelBytes = null;
        status = error.equals("invalid") ? TrainSpawnClient.text("model_error")
            : Text.translatable("message.create_trainsim.spawn." + error);
    }

    void modelChunk(int request, UUID id, int total, int offset, byte[] chunk) {
        if (request != modelRequest || !id.equals(pendingModel)) return;
        if (total <= 0 || total > TrainSpawnNetworking.MAX_MODEL_BYTES || offset != modelReceived
                || chunk.length == 0 || chunk.length > total - offset
                || modelBytes != null && modelBytes.length != total) {
            modelError(request, id, "invalid");
            return;
        }
        if (modelBytes == null) modelBytes = new byte[total];
        System.arraycopy(chunk, 0, modelBytes, offset, chunk.length);
        modelReceived += chunk.length;
        if (modelReceived != total) return;
        try (DataInputStream input = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(modelBytes)))) {
            NbtCompound data = NbtIo.read(input, new NbtTagSizeTracker(64L * 1024 * 1024));
            models.put(id, TrainLibraryModel.read(data, client));
        } catch (IOException | RuntimeException exception) {
            Create.LOGGER.error("Could not load train library model {}", id, exception);
            failed.add(id);
            status = TrainSpawnClient.text("model_error");
        } finally {
            pendingModel = null;
            modelBytes = null;
        }
    }

    @Override
    public void tick() {
        if ((loading || pendingPreview != null) && System.nanoTime() - sentAt > TIMEOUT) {
            loading = false;
            pendingPreview = null;
            status = TrainSpawnClient.text("timeout");
            rebuild();
        }
        if (pendingModel != null && System.nanoTime() - modelSentAt > TIMEOUT) {
            modelError(modelRequest, pendingModel, "unavailable");
        }
        if (previewData != null || loading || pendingModel != null || System.nanoTime() - lastModelSent < 350_000_000L) return;
        List<TrainTemplate> wanted = trainClass == null
            ? cards.stream().map(Card::template).filter(t -> t != null).toList()
            : selected == null ? List.of() : List.of(selected);
        for (TrainTemplate template : wanted) {
            if (!models.containsKey(template.id()) && !failed.contains(template.id())) {
                requestModel(template.id());
                break;
            }
        }
    }

    private void drawModel(DrawContext context, TrainTemplate template, int x, int y, int w, int h, float maxScale, float delta) {
        if (template == null) return;
        TrainLibraryModel model = models.get(template.id());
        if (model == null) {
            Text label = TrainSpawnClient.text(failed.contains(template.id()) ? "model_error" : "model_loading");
            context.drawCenteredTextWithShadow(textRenderer, label, x + w / 2, y + h / 2, 0xBBBBBB);
            return;
        }
        float scale = (float) Math.min(maxScale, Math.min((w - 8) / model.width(), (h - 8) / model.height()));
        context.enableScissor(x, y, x + w, y + h);
        try {
            model.render(context, x + w / 2f, y + h / 2f, scale, delta);
        } catch (RuntimeException exception) {
            Create.LOGGER.error("Could not render train library model {}", template.id(), exception);
            models.remove(template.id()).close();
            failed.add(template.id());
            status = TrainSpawnClient.text("model_error");
        } finally {
            context.disableScissor();
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 12, 0xFFFFFF);
        if (previewData != null) {
            context.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(selected.name() + " - "
                + TrainSpawnClient.text("materials").getString(), width - 20), width / 2, 29, 0xAADDCC);
        } else if (trainClass != null) {
            context.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(trainClass.label(), width - 20),
                width / 2, 29, 0xAADDCC);
            int panelWidth = Math.max(90, Math.min(170, width / 3));
            int available = Math.max(2, (height - 137) / 2);
            context.drawTextWithShadow(textRenderer, TrainSpawnClient.text("carriages"), 12, 46, 0xE5C991);
            context.drawTextWithShadow(textRenderer, TrainSpawnClient.text("livery"), 12, 46 + available, 0xE5C991);
            int x = panelWidth + 22;
            int w = width - x - 12;
            int h = Math.max(20, height - 120);
            context.fill(x, 46, x + w, 46 + h, 0xAA30261E);
            drawModel(context, selected, x, 46, w, h, 28, delta);
        } else {
            for (Card card : cards) {
                context.fill(card.x() + 2, card.y() + 2, card.x() + card.width() - 2, card.y() + card.height() - 18, 0xDD30261E);
                drawModel(context, card.template(), card.x() + 3, card.y() + 3, card.width() - 6, card.height() - 22, 12, delta);
                context.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(card.key().name(), card.width() - 8),
                    card.x() + card.width() / 2, card.y() + card.height() - 13, 0xFFFFFF);
            }
            context.drawCenteredTextWithShadow(textRenderer, (page + 1) + " / " + Math.max(1, (classes.size() + pageSize - 1) / pageSize),
                width / 2, height - 65, 0xFFFFFF);
        }
        context.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(status.getString(), width - 20),
            width / 2, height - 43, 0xCCCCCC);
    }

    @Override
    public void removed() {
        clearModels();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
