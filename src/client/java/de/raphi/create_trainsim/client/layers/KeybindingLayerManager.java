package de.raphi.create_trainsim.client.layers;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.simibubi.create.content.contraptions.actors.trainControls.ControlsHandler;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import de.raphi.create_trainsim.layers.LayerAssignment;
import de.raphi.create_trainsim.layers.KeyChordResolver;
import de.raphi.create_trainsim.layers.TrainLayerDefaults;
import de.raphi.create_trainsim.mixin.client.KeyBindingAccessor;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class KeybindingLayerManager {
    public static final String MAIN_SWITCH = "key.create_trainsim.main_switch";
    private static final Logger LOGGER = LoggerFactory.getLogger("create_trainsim/keybinding_layers");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("create_trainsim-keybinding-layers.json");
    private static final Map<String, LayerAssignment> ASSIGNMENTS = new LinkedHashMap<>();
    private static final Map<String, KeyBinding> BINDINGS = new LinkedHashMap<>();
    private static final Set<InputUtil.Key> HELD_KEYS = new HashSet<>();
    private static final Set<KeyBinding> ACTIVE_CHORDS = new HashSet<>();
    private static final KeyChordResolver<KeyBinding, InputUtil.Key> CHORDS = new KeyChordResolver<>();
    private static boolean initialized;
    private static boolean applying;
    private static boolean trainLayer;
    private static boolean canSave = true;
    private static boolean stationApproachDefaultAdded;
    private static boolean sneakDefaultAdded;
    private static boolean controllerDefaultsAdded;
    private static boolean parkingBrakeDefaultsAdded;
    private static boolean afbDefaultsAdded;
    private static boolean cameraDefaultsAdded;
    private static boolean shortcutDefaultsAdded;
    private static boolean brakePositionDefaultsAdded;

    private KeybindingLayerManager() {
    }

    public static void register() {
        ClientLifecycleEvents.CLIENT_STARTED.register(KeybindingLayerManager::initialize);
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            if (initialized) {
                boolean active = client.player != null && ControlsHandler.getContraption() instanceof CarriageContraptionEntity
                    && ControlsHandler.getControlsPos() != null;
                if (active != trainLayer) {
                    releaseTrainKeys();
                    trainLayer = active;
                    applyAll();
                }
                if (trainLayer && (client.currentScreen != null || !client.isWindowFocused())) {
                    releaseTrainKeys();
                } else if (trainLayer) {
                    updateTrainChords();
                }
            }
        });
    }

    private static void initialize(MinecraftClient client) {
        for (KeyBinding binding : client.options.allKeys) {
            BINDINGS.put(binding.getTranslationKey(), binding);
        }
        load();
        boolean firstRun = !Files.exists(FILE);
        Set<String> savedOptions = readSavedKeyIds(client);
        boolean restoredNormal = false;
        for (Map.Entry<String, KeyBinding> entry : BINDINGS.entrySet()) {
            String normal = entry.getValue().getBoundKeyTranslationKey();
            LayerAssignment assignment = ASSIGNMENTS.get(entry.getKey());
            if (assignment == null) {
                String train = firstRun && MAIN_SWITCH.equals(entry.getKey()) ? "key.keyboard.h" : null;
                ASSIGNMENTS.put(entry.getKey(), new LayerAssignment(normal, train));
            } else if (savedOptions != null && !savedOptions.contains(entry.getKey())) {
                if (!assignment.normal().equals(normal)) {
                    entry.getValue().setBoundKey(parseKey(assignment.normal()));
                    restoredNormal = true;
                }
            } else if (savedOptions != null) {
                // Vanilla options remain authoritative for normal changes made by other mods.
                assignment.setNormal(normal);
            }
        }
        if (!stationApproachDefaultAdded && BINDINGS.containsKey(TrainLayerDefaults.JUMP)) {
            TrainLayerDefaults.addStationApproach(ASSIGNMENTS);
            stationApproachDefaultAdded = true;
        }
        if (!sneakDefaultAdded && BINDINGS.containsKey(TrainLayerDefaults.SNEAK)) {
            TrainLayerDefaults.addSneak(ASSIGNMENTS);
            sneakDefaultAdded = true;
        }
        if (!controllerDefaultsAdded && BINDINGS.containsKey(TrainLayerDefaults.REVERSER_FORWARD)) {
            TrainLayerDefaults.addControllerDefaults(ASSIGNMENTS);
            controllerDefaultsAdded = true;
        }
        if (!shortcutDefaultsAdded && BINDINGS.containsKey(TrainLayerDefaults.FULL_BRAKE)) {
            TrainLayerDefaults.addShortcutDefaults(ASSIGNMENTS);
            shortcutDefaultsAdded = true;
        }
        if (!brakePositionDefaultsAdded && BINDINGS.containsKey(TrainLayerDefaults.BRAKE_POSITION_R)) {
            TrainLayerDefaults.addBrakePositionDefaults(ASSIGNMENTS);
            brakePositionDefaultsAdded = true;
        }
        if (!parkingBrakeDefaultsAdded && BINDINGS.containsKey(TrainLayerDefaults.PARKING_BRAKE_APPLY)
                && BINDINGS.containsKey(TrainLayerDefaults.PARKING_BRAKE_RELEASE)) {
            TrainLayerDefaults.addParkingBrakeDefaults(ASSIGNMENTS);
            parkingBrakeDefaultsAdded = true;
        }
        if (!afbDefaultsAdded && BINDINGS.containsKey(TrainLayerDefaults.AFB_SPEED_UP)
                && BINDINGS.containsKey(TrainLayerDefaults.AFB_SPEED_DOWN)
                && BINDINGS.containsKey(TrainLayerDefaults.AFB_TOGGLE)) {
            TrainLayerDefaults.addAfbDefaults(ASSIGNMENTS);
            afbDefaultsAdded = true;
        }
        if (!cameraDefaultsAdded && BINDINGS.containsKey(TrainLayerDefaults.CAMERA_DOWN)) {
            TrainLayerDefaults.addCameraDefaults(ASSIGNMENTS);
            cameraDefaultsAdded = true;
        }
        save();
        initialized = true;
        applyAll();
        if (restoredNormal) {
            client.options.write();
        }
    }

    private static Set<String> readSavedKeyIds(MinecraftClient client) {
        Path options = client.runDirectory.toPath().resolve("options.txt");
        Set<String> result = new HashSet<>();
        if (!Files.exists(options)) {
            return result;
        }
        try (java.util.stream.Stream<String> lines = Files.lines(options, StandardCharsets.UTF_8)) {
            lines.filter(line -> line.startsWith("key_") && line.indexOf(':') > 4)
                .forEach(line -> result.add(line.substring(4, line.indexOf(':'))));
            return result;
        } catch (IOException | UncheckedIOException exception) {
            canSave = false;
            LOGGER.error("Cannot read saved keybindings from {}; layer configuration will not be overwritten", options,
                exception);
            return null;
        }
    }

    public static List<KeyBinding> bindings(boolean transferred) {
        List<KeyBinding> result = new ArrayList<>();
        for (KeyBinding binding : BINDINGS.values()) {
            if (isTransferred(binding) == transferred) {
                result.add(binding);
            }
        }
        result.sort(Comparator.comparing((KeyBinding key) -> I18n.translate(key.getCategory()))
            .thenComparing(key -> I18n.translate(key.getTranslationKey())));
        return result;
    }

    public static boolean isTransferred(KeyBinding binding) {
        LayerAssignment assignment = ASSIGNMENTS.get(binding.getTranslationKey());
        return assignment != null && assignment.hasTrain();
    }

    public static InputUtil.Key normalKey(KeyBinding binding) {
        LayerAssignment assignment = ASSIGNMENTS.get(binding.getTranslationKey());
        return assignment == null ? InputUtil.fromTranslationKey(binding.getBoundKeyTranslationKey())
            : parseKey(assignment.normal());
    }

    public static InputUtil.Key trainKey(KeyBinding binding) {
        return parseKey(ASSIGNMENTS.get(binding.getTranslationKey()).train());
    }

    public static List<InputUtil.Key> trainKeys(KeyBinding binding) {
        return ASSIGNMENTS.get(binding.getTranslationKey()).trainKeys().stream()
            .map(KeybindingLayerManager::parseKey).map(KeybindingLayerManager::canonicalKey).toList();
    }

    public static boolean hasConflict(KeyBinding binding, boolean normalLayer) {
        InputUtil.Key key = normalLayer ? normalKey(binding) : trainKey(binding);
        if (key.equals(InputUtil.UNKNOWN_KEY)) {
            return false;
        }
        for (KeyBinding other : BINDINGS.values()) {
            if (other != binding && (normalLayer || isTransferred(other))
                    && (normalLayer ? key.equals(normalKey(other))
                        : new HashSet<>(trainKeys(binding)).equals(new HashSet<>(trainKeys(other))))) {
                return true;
            }
        }
        return false;
    }

    public static void add(KeyBinding binding) {
        if (!isTransferred(binding)) {
            ASSIGNMENTS.get(binding.getTranslationKey()).addTrain();
            releaseTrainKeys();
            applyAll();
            save();
        }
    }

    public static void remove(KeyBinding binding) {
        LayerAssignment assignment = ASSIGNMENTS.get(binding.getTranslationKey());
        if (assignment != null && assignment.hasTrain()) {
            assignment.removeTrain();
            releaseTrainKeys();
            applyAll();
            save();
        }
    }

    public static void setTrainKey(KeyBinding binding, InputUtil.Key key) {
        ASSIGNMENTS.get(binding.getTranslationKey()).setTrain(key.getTranslationKey());
        releaseTrainKeys();
        applyAll();
        save();
    }

    public static void setTrainKeys(KeyBinding binding, List<InputUtil.Key> keys) {
        ASSIGNMENTS.get(binding.getTranslationKey()).setTrainKeys(keys.stream()
            .map(KeybindingLayerManager::canonicalKey)
            .map(InputUtil.Key::getTranslationKey).distinct().toList());
        releaseTrainKeys();
        applyAll();
        save();
    }

    public static boolean handlesTrainInput() {
        return initialized && trainLayer;
    }

    public static boolean isTrainBindingPressed(KeyBinding binding) {
        return handlesTrainInput() && ACTIVE_CHORDS.contains(binding);
    }

    public static boolean handleKeyEvent(InputUtil.Key key, boolean pressed) {
        if (!handlesTrainInput()) return false;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.currentScreen != null || !client.isWindowFocused()) {
            releaseTrainKeys();
            return true;
        }
        if (pressed) HELD_KEYS.add(key);
        else HELD_KEYS.remove(key);
        updateTrainChords();
        return true;
    }

    public static void releaseTrainKeys() {
        HELD_KEYS.clear();
        for (KeyBinding binding : BINDINGS.values()) {
            if (isTransferred(binding)) ((KeyBindingAccessor) binding).createTrainsim$reset();
        }
        ACTIVE_CHORDS.clear();
        CHORDS.clear();
    }

    private static void updateTrainChords() {
        Set<InputUtil.Key> held = new HashSet<>();
        HELD_KEYS.forEach(key -> held.add(canonicalKey(key)));
        Map<KeyBinding, Set<InputUtil.Key>> assignments = new LinkedHashMap<>();
        for (KeyBinding binding : BINDINGS.values()) {
            if (!isTransferred(binding)) continue;
            Set<InputUtil.Key> keys = new HashSet<>(trainKeys(binding));
            if (!keys.contains(InputUtil.UNKNOWN_KEY)) assignments.put(binding, keys);
        }
        Set<KeyBinding> next = CHORDS.update(assignments, held);
        for (KeyBinding binding : ACTIVE_CHORDS) {
            if (CHORDS.isSuppressed(binding)) {
                ((KeyBindingAccessor) binding).createTrainsim$reset();
            } else if (!next.contains(binding)) {
                binding.setPressed(false);
            }
        }
        for (KeyBinding binding : next) {
            if (!ACTIVE_CHORDS.contains(binding)) {
                KeyBindingAccessor accessor = (KeyBindingAccessor) binding;
                accessor.createTrainsim$setTimesPressed(accessor.createTrainsim$timesPressed() + 1);
            }
            binding.setPressed(true);
        }
        ACTIVE_CHORDS.clear();
        ACTIVE_CHORDS.addAll(next);
    }

    private static InputUtil.Key canonicalKey(InputUtil.Key key) {
        if (key.getCategory() != InputUtil.Type.KEYSYM) return key;
        int code = switch (key.getCode()) {
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> GLFW.GLFW_KEY_LEFT_CONTROL;
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> GLFW.GLFW_KEY_LEFT_SHIFT;
            case GLFW.GLFW_KEY_RIGHT_ALT -> GLFW.GLFW_KEY_LEFT_ALT;
            case GLFW.GLFW_KEY_RIGHT_SUPER -> GLFW.GLFW_KEY_LEFT_SUPER;
            default -> key.getCode();
        };
        return InputUtil.Type.KEYSYM.createFromCode(code);
    }

    public static boolean onSetBoundKey(KeyBinding binding, InputUtil.Key key) {
        if (!initialized || applying) {
            return false;
        }
        LayerAssignment assignment = ASSIGNMENTS.get(binding.getTranslationKey());
        if (assignment == null) {
            return false;
        }
        assignment.setNormal(key.getTranslationKey());
        applyAll();
        save();
        return true;
    }

    public static String savedNormalKey(KeyBinding binding) {
        LayerAssignment assignment = ASSIGNMENTS.get(binding.getTranslationKey());
        return initialized && assignment != null ? assignment.normal() : null;
    }

    private static void applyAll() {
        applying = true;
        try {
            for (Map.Entry<String, LayerAssignment> entry : ASSIGNMENTS.entrySet()) {
                KeyBinding binding = BINDINGS.get(entry.getKey());
                if (binding != null) {
                    InputUtil.Key desired = parseKey(entry.getValue().active(trainLayer,
                        InputUtil.UNKNOWN_KEY.getTranslationKey()));
                    if (!((KeyBindingAccessor) binding).createTrainsim$boundKey().equals(desired)) {
                        ((KeyBindingAccessor) binding).createTrainsim$reset();
                        binding.setBoundKey(desired);
                    }
                }
            }
            KeyBinding.updateKeysByCode();
        } finally {
            applying = false;
        }
    }

    private static InputUtil.Key parseKey(String key) {
        return InputUtil.fromTranslationKey(key);
    }

    private static void load() {
        if (!Files.exists(FILE)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
            Configuration configuration = GSON.fromJson(reader, Configuration.class);
            if (configuration == null || configuration.bindings == null) {
                throw new JsonParseException("Missing bindings object");
            }
            for (Map.Entry<String, LayerAssignment> entry : configuration.bindings.entrySet()) {
                LayerAssignment value = entry.getValue();
                if (value == null || value.normal() == null) {
                    throw new JsonParseException("Invalid binding: " + entry.getKey());
                }
                parseKey(value.normal());
                if (value.hasTrain()) {
                    List<String> keys = value.trainKeys();
                    if (keys.isEmpty() || keys.stream().anyMatch(java.util.Objects::isNull)
                            || keys.stream().distinct().count() != keys.size()
                            || !keys.get(keys.size() - 1).equals(value.train())) {
                        throw new JsonParseException("Invalid train key combination: " + entry.getKey());
                    }
                    keys.forEach(KeybindingLayerManager::parseKey);
                }
            }
            ASSIGNMENTS.putAll(configuration.bindings);
            stationApproachDefaultAdded = configuration.stationApproachDefaultAdded;
            sneakDefaultAdded = configuration.sneakDefaultAdded;
            controllerDefaultsAdded = configuration.controllerDefaultsAdded;
            parkingBrakeDefaultsAdded = configuration.parkingBrakeDefaultsAdded;
            afbDefaultsAdded = configuration.afbDefaultsAdded;
            cameraDefaultsAdded = configuration.cameraDefaultsAdded;
            shortcutDefaultsAdded = configuration.shortcutDefaultsAdded;
            brakePositionDefaultsAdded = configuration.brakePositionDefaultsAdded;
        } catch (IOException | JsonParseException | IllegalArgumentException exception) {
            canSave = false;
            LOGGER.error("Cannot load keybinding layer configuration {}; it will not be overwritten", FILE, exception);
        }
    }

    private static void save() {
        if (!canSave) {
            return;
        }
        Path temporary = FILE.resolveSibling(FILE.getFileName() + ".tmp");
        try {
            Files.createDirectories(FILE.getParent());
            Configuration configuration = new Configuration();
            configuration.bindings = ASSIGNMENTS;
            configuration.stationApproachDefaultAdded = stationApproachDefaultAdded;
            configuration.sneakDefaultAdded = sneakDefaultAdded;
            configuration.controllerDefaultsAdded = controllerDefaultsAdded;
            configuration.parkingBrakeDefaultsAdded = parkingBrakeDefaultsAdded;
            configuration.afbDefaultsAdded = afbDefaultsAdded;
            configuration.cameraDefaultsAdded = cameraDefaultsAdded;
            configuration.shortcutDefaultsAdded = shortcutDefaultsAdded;
            configuration.brakePositionDefaultsAdded = brakePositionDefaultsAdded;
            try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                GSON.toJson(configuration, writer);
            }
            Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            LOGGER.error("Could not save keybinding layer configuration {}", FILE, exception);
        }
    }

    private static final class Configuration {
        Map<String, LayerAssignment> bindings;
        boolean stationApproachDefaultAdded;
        boolean sneakDefaultAdded;
        boolean controllerDefaultsAdded;
        boolean parkingBrakeDefaultsAdded;
        boolean afbDefaultsAdded;
        boolean cameraDefaultsAdded;
        boolean shortcutDefaultsAdded;
        boolean brakePositionDefaultsAdded;
    }
}
