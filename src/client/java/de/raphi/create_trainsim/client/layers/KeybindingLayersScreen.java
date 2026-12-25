package de.raphi.create_trainsim.client.layers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.util.InputUtil;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

public final class KeybindingLayersScreen extends Screen {
    private final Screen parent;
    private boolean selecting;
    private boolean normalView;
    private String search = "";
    private int page;
    private KeyBinding editing;
    private List<KeyBinding> visible = List.of();
    private int rows;
    private TextFieldWidget searchField;
    private boolean searchChanged;
    private final Set<InputUtil.Key> editingDown = new LinkedHashSet<>();
    private final Set<InputUtil.Key> editingKeys = new LinkedHashSet<>();

    public KeybindingLayersScreen(Screen parent) {
        super(Text.translatable("screen.create_trainsim.layers"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int left = width / 2 - 155;
        rows = Math.max(1, (height - 145) / 24);
        searchField = new TextFieldWidget(textRenderer, left, 30, 310, 20,
            Text.translatable("screen.create_trainsim.search"));
        searchField.setMaxLength(100);
        searchField.setPlaceholder(Text.translatable("screen.create_trainsim.search"));
        searchField.setText(search);
        searchField.setChangedListener(value -> {
            search = value;
            page = 0;
            searchChanged = true;
        });
        addDrawableChild(searchField);
        addDrawableChild(ButtonWidget.builder(Text.translatable(normalView
            ? "screen.create_trainsim.normal" : "screen.create_trainsim.train"), button -> {
                normalView = !normalView;
                selecting = false;
                page = 0;
                rebuild();
            }).dimensions(left, 54, 150, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable(selecting
            ? "screen.create_trainsim.back" : "screen.create_trainsim.add"), button -> {
                selecting = !selecting;
                normalView = false;
                page = 0;
                rebuild();
            }).dimensions(left + 160, 54, 150, 20).build());

        List<KeyBinding> candidates = new ArrayList<>();
        if (normalView && !selecting) {
            candidates.addAll(KeybindingLayerManager.bindings(false));
            candidates.addAll(KeybindingLayerManager.bindings(true));
        } else {
            candidates.addAll(KeybindingLayerManager.bindings(!selecting));
        }
        String query = search.toLowerCase(Locale.ROOT);
        candidates.removeIf(binding -> !(I18n.translate(binding.getTranslationKey()) + " "
            + I18n.translate(binding.getCategory())).toLowerCase(Locale.ROOT).contains(query));
        candidates.sort(java.util.Comparator.comparing((KeyBinding binding) -> I18n.translate(binding.getCategory()))
            .thenComparing(binding -> I18n.translate(binding.getTranslationKey())));
        int pages = Math.max(1, (candidates.size() + rows - 1) / rows);
        page = Math.min(page, pages - 1);
        visible = candidates.subList(page * rows, Math.min(candidates.size(), (page + 1) * rows));
        for (int i = 0; i < visible.size(); i++) {
            KeyBinding binding = visible.get(i);
            int y = 78 + i * 24;
            if (selecting) {
                addDrawableChild(ButtonWidget.builder(Text.translatable("screen.create_trainsim.add_one"), button -> {
                    KeybindingLayerManager.add(binding);
                    rebuild();
                }).dimensions(left + 250, y, 60, 20).build());
            } else {
                Text keyText = editing == binding ? Text.literal("> ... <")
                    : (normalView ? KeybindingLayerManager.normalKey(binding).getLocalizedText().copy()
                        : keyCombination(KeybindingLayerManager.trainKeys(binding)))
                        .formatted(KeybindingLayerManager.hasConflict(binding, normalView) ? Formatting.RED : Formatting.WHITE);
                ButtonWidget keyButton = ButtonWidget.builder(keyText, button -> {
                    editing = binding;
                    editingDown.clear();
                    editingKeys.clear();
                    rebuild();
                }).dimensions(left + 164, y, normalView ? 146 : 85, 20).build();
                if (KeybindingLayerManager.hasConflict(binding, normalView)) {
                    keyButton.setTooltip(Tooltip.of(Text.translatable("screen.create_trainsim.conflict")));
                } else if (!normalView) {
                    keyButton.setTooltip(Tooltip.of(editing == binding
                        ? Text.translatable("screen.create_trainsim.combo_hint")
                        : keyCombination(KeybindingLayerManager.trainKeys(binding))));
                }
                addDrawableChild(keyButton);
                if (!normalView) {
                    addDrawableChild(ButtonWidget.builder(Text.translatable("screen.create_trainsim.remove"), button -> {
                        KeybindingLayerManager.remove(binding);
                        rebuild();
                    }).dimensions(left + 252, y, 58, 20).build());
                }
            }
        }
        int footer = height - 46;
        addDrawableChild(ButtonWidget.builder(Text.literal("<"), button -> {
            page = Math.max(0, page - 1);
            rebuild();
        }).dimensions(left, footer, 30, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(">"), button -> {
            page = Math.min(pages - 1, page + 1);
            rebuild();
        }).dimensions(left + 280, footer, 30, 20).build());
        addDrawableChild(ButtonWidget.builder(ScreenTexts.DONE, button -> close())
            .dimensions(width / 2 - 75, height - 22, 150, 20).build());
    }

    private void rebuild() {
        clearAndInit();
    }

    @Override
    public void tick() {
        if (searchChanged) {
            int cursor = searchField.getCursor();
            searchChanged = false;
            rebuild();
            setFocused(searchField);
            searchField.setFocused(true);
            searchField.setCursor(cursor);
        }
        searchField.tick();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (editing != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                setEditingKey(InputUtil.UNKNOWN_KEY);
            } else if (normalView) {
                setEditingKey(InputUtil.fromKeyCode(keyCode, scanCode));
            } else {
                recordKey(InputUtil.fromKeyCode(keyCode, scanCode));
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (editing != null) {
            if (normalView) setEditingKey(InputUtil.Type.MOUSE.createFromCode(button));
            else recordKey(InputUtil.Type.MOUSE.createFromCode(button));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (editing != null && !normalView) {
            releaseKey(InputUtil.fromKeyCode(keyCode, scanCode));
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (editing != null && !normalView) {
            releaseKey(InputUtil.Type.MOUSE.createFromCode(button));
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void recordKey(InputUtil.Key key) {
        editingDown.add(key);
        editingKeys.add(key);
    }

    private void releaseKey(InputUtil.Key key) {
        if (editingDown.remove(key) && editingDown.isEmpty()) {
            KeybindingLayerManager.setTrainKeys(editing, List.copyOf(editingKeys));
            editing = null;
            editingKeys.clear();
            rebuild();
        }
    }

    private static net.minecraft.text.MutableText keyCombination(List<InputUtil.Key> keys) {
        var text = Text.empty();
        for (InputUtil.Key key : keys) {
            if (!text.getString().isEmpty()) text.append(" + ");
            text.append(key.getLocalizedText());
        }
        return text;
    }

    private void setEditingKey(InputUtil.Key key) {
        if (normalView) {
            client.options.setKeyCode(editing, key);
        } else {
            KeybindingLayerManager.setTrainKey(editing, key);
        }
        editing = null;
        rebuild();
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, 0xFFFFFF);
        int left = width / 2 - 155;
        for (int i = 0; i < visible.size(); i++) {
            KeyBinding binding = visible.get(i);
            String label = I18n.translate(binding.getTranslationKey()) + " (" + I18n.translate(binding.getCategory()) + ")";
            if (normalView && KeybindingLayerManager.isTransferred(binding)) {
                label += " *";
            }
            int maxWidth = selecting ? 245 : 160;
            context.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(label, maxWidth),
                left, 84 + i * 24, 0xFFFFFF);
        }
        context.drawCenteredTextWithShadow(textRenderer, Text.literal(Integer.toString(page + 1)),
            width / 2, height - 40, 0xFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }
}
