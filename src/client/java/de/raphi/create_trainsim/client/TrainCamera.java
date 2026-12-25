package de.raphi.create_trainsim.client;

import com.simibubi.create.content.contraptions.actors.trainControls.ControlsHandler;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import de.raphi.create_trainsim.camera.OrbitCameraMath;
import de.raphi.create_trainsim.layers.TrainLayerDefaults;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class TrainCamera {
    private enum Mode { INTERIOR, FIRST, LAST, FREE }

    private static KeyBinding interior, exterior, free, forward, back, left, right, up, down;
    private static Mode mode = Mode.INTERIOR;
    private static Perspective previousPerspective;
    private static UUID activeTrain;
    private static float yaw, pitch;
    private static float orbitReferenceYaw;
    private static double orbitDistance;
    private static Vec3d freeOffset = Vec3d.ZERO;

    private TrainCamera() {
    }

    public static void register() {
        interior = binding(TrainLayerDefaults.CAMERA_INTERIOR);
        exterior = binding(TrainLayerDefaults.CAMERA_EXTERIOR);
        free = binding(TrainLayerDefaults.CAMERA_FREE);
        forward = binding(TrainLayerDefaults.CAMERA_FORWARD);
        back = binding(TrainLayerDefaults.CAMERA_BACK);
        left = binding(TrainLayerDefaults.CAMERA_LEFT);
        right = binding(TrainLayerDefaults.CAMERA_RIGHT);
        up = binding(TrainLayerDefaults.CAMERA_UP);
        down = binding(TrainLayerDefaults.CAMERA_DOWN);
        ClientTickEvents.END_CLIENT_TICK.register(TrainCamera::tick);
    }

    private static KeyBinding binding(String id) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(id, InputUtil.Type.KEYSYM,
            InputUtil.UNKNOWN_KEY.getCode(), "category.create_trainsim.controls"));
    }

    private static CarriageContraptionEntity controlled() {
        if (!(ControlsHandler.getContraption() instanceof CarriageContraptionEntity entity)
                || ControlsHandler.getControlsPos() == null || entity.isRemoved()
                || entity.getCarriage() == null || entity.getCarriage().train == null) {
            return null;
        }
        return entity;
    }

    private static void tick(MinecraftClient client) {
        CarriageContraptionEntity entity = client.player == null || client.world == null ? null : controlled();
        UUID id = entity == null ? null : entity.getCarriage().train.id;
        if (id == null || !id.equals(activeTrain)) {
            if (previousPerspective != null) {
                client.options.setPerspective(previousPerspective);
                previousPerspective = null;
            }
            mode = Mode.INTERIOR;
            orbitDistance = 0;
            activeTrain = id;
            if (id == null) {
                drainKeys();
                return;
            }
            previousPerspective = client.options.getPerspective();
        }

        if (client.currentScreen == null) {
            while (interior.wasPressed()) mode = Mode.INTERIOR;
            while (exterior.wasPressed()) {
                Mode next = mode == Mode.FIRST ? Mode.LAST : Mode.FIRST;
                if (carriage(entity, next) == null) {
                    client.player.sendMessage(Text.translatable("message.create_trainsim.camera_unavailable"), true);
                } else {
                    enterExternal(client, next);
                }
            }
            while (free.wasPressed()) {
                if (mode != Mode.FREE) {
                    enterExternal(client, Mode.FREE);
                    freeOffset = lookVector().multiply(-distance(entity)).add(0, 2, 0);
                }
            }
            if (mode == Mode.FREE) {
                double f = (forward.isPressed() ? 1 : 0) - (back.isPressed() ? 1 : 0);
                double s = (right.isPressed() ? 1 : 0) - (left.isPressed() ? 1 : 0);
                double v = (up.isPressed() ? 1 : 0) - (down.isPressed() ? 1 : 0);
                Vec3d move = lookVector().multiply(f)
                    .add(Vec3d.fromPolar(0, yaw + 90).multiply(s)).add(0, v, 0);
                if (move.lengthSquared() > 0) freeOffset = freeOffset.add(move.normalize().multiply(0.5));
            }
        } else {
            drainKeys();
        }
        if ((mode == Mode.FIRST || mode == Mode.LAST) && carriage(entity, mode) == null) {
            mode = Mode.INTERIOR;
            client.player.sendMessage(Text.translatable("message.create_trainsim.camera_unavailable"), true);
        }
        client.options.setPerspective(mode == Mode.INTERIOR ? Perspective.FIRST_PERSON : Perspective.THIRD_PERSON_BACK);
    }

    private static void enterExternal(MinecraftClient client, Mode next) {
        float tickDelta = client.getTickDelta();
        if (mode == Mode.INTERIOR) {
            yaw = client.player.getYaw();
            pitch = client.player.getPitch();
        } else if (mode == Mode.FIRST || mode == Mode.LAST) {
            yaw = yaw(tickDelta);
        }
        if (next == Mode.FIRST || next == Mode.LAST) {
            CarriageContraptionEntity target = carriage(controlled(), next);
            if (mode != Mode.FIRST && mode != Mode.LAST) {
                orbitDistance = MathHelper.clamp(distance(target),
                    OrbitCameraMath.MIN_DISTANCE, OrbitCameraMath.MAX_DISTANCE);
            }
            orbitReferenceYaw = target.getYaw(tickDelta);
        }
        mode = next;
    }

    private static void drainKeys() {
        while (interior.wasPressed()) { }
        while (exterior.wasPressed()) { }
        while (free.wasPressed()) { }
    }

    private static CarriageContraptionEntity carriage(CarriageContraptionEntity controlled, Mode target) {
        int index = target == Mode.FIRST ? 0 : controlled.getCarriage().train.carriages.size() - 1;
        for (Entity entity : MinecraftClient.getInstance().world.getEntities()) {
            if (entity instanceof CarriageContraptionEntity candidate && !candidate.isRemoved()
                    && controlled.trainId.equals(candidate.trainId) && candidate.carriageIndex == index) {
                return candidate;
            }
        }
        return null;
    }

    public static boolean turn(double x, double y) {
        if (mode == Mode.INTERIOR || controlled() == null) return false;
        yaw += (float) x * 0.15f;
        pitch = MathHelper.clamp(pitch + (float) y * 0.15f, -90, 90);
        return true;
    }

    public static boolean scroll(double amount) {
        MinecraftClient client = MinecraftClient.getInstance();
        if ((mode != Mode.FIRST && mode != Mode.LAST) || client.currentScreen != null
                || !client.mouse.isCursorLocked() || controlled() == null
                || !Double.isFinite(amount) || amount == 0) return false;
        orbitDistance = OrbitCameraMath.zoom(orbitDistance, amount);
        return true;
    }

    private static Vec3d lookVector() {
        return Vec3d.fromPolar(pitch, yaw);
    }

    public static Vec3d position(float tickDelta) {
        CarriageContraptionEntity controlled = controlled();
        if (mode == Mode.INTERIOR || controlled == null) return null;
        CarriageContraptionEntity target = mode == Mode.FREE ? controlled : carriage(controlled, mode);
        if (target == null) return null;
        Box bounds = target.getContraption() == null ? null : target.getContraption().bounds;
        Vec3d center = bounds == null ? target.getLerpedPos(tickDelta)
            : target.toGlobalVector(bounds.getCenter(), tickDelta)
                .add(target.getLerpedPos(tickDelta).subtract(target.getPos()));
        return center.add(mode == Mode.FREE ? freeOffset
            : Vec3d.fromPolar(pitch, yaw(tickDelta)).multiply(-orbitDistance));
    }

    private static double distance(CarriageContraptionEntity entity) {
        Box bounds = entity.getContraption() == null ? null : entity.getContraption().bounds;
        if (bounds == null) return 8;
        return Math.max(8, Math.sqrt(bounds.getXLength() * bounds.getXLength()
            + bounds.getYLength() * bounds.getYLength() + bounds.getZLength() * bounds.getZLength()) / 2 + 3);
    }

    public static float yaw(float tickDelta) {
        if (mode == Mode.FIRST || mode == Mode.LAST) {
            CarriageContraptionEntity controlled = controlled();
            CarriageContraptionEntity target = controlled == null ? null : carriage(controlled, mode);
            if (target != null) return OrbitCameraMath.yaw(yaw, orbitReferenceYaw, target.getYaw(tickDelta));
        }
        return yaw;
    }

    public static float pitch() {
        return pitch;
    }
}
