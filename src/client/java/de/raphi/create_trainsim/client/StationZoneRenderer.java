package de.raphi.create_trainsim.client;

import com.simibubi.create.content.contraptions.actors.trainControls.ControlsHandler;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import de.raphi.create_trainsim.client.notification.TrainNotificationConfig;
import de.raphi.create_trainsim.controller.StationApproach;
import de.raphi.create_trainsim.controller.StationZone;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

final class StationZoneRenderer {
    private static StationZone zone;
    private static UUID trainId;
    private static Identifier dimension;
    private static Vec3d[] path;
    private static int markerIndex;
    private static int lifetime;

    private StationZoneRenderer() {}

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(StationApproach.DISPLAY, (client, handler, buffer, sender) -> {
            UUID id = buffer.readUuid();
            Identifier world = buffer.readIdentifier();
            int marker = buffer.readVarInt();
            int count = buffer.readVarInt();
            if (count > 2 * (StationZone.MAX_BEHIND + StationZone.MAX_FRONT) + 1 || marker < 0 || marker >= count) {
                throw new IllegalArgumentException("Invalid station track zone");
            }
            Vec3d[] points = new Vec3d[count];
            for (int i = 0; i < count; i++) {
                points[i] = new Vec3d(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
            }
            client.execute(() -> {
                trainId = id;
                dimension = world;
                markerIndex = marker;
                path = points;
                lifetime = 25;
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            zone = null;
            lifetime = 0;
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (lifetime > 0) lifetime--;
            if (client.player == null || !ClientPlayNetworking.canSend(StationApproach.SETTINGS)) return;
            StationZone settings = new StationZone(TrainNotificationConfig.STATION_BEHIND.get(),
                TrainNotificationConfig.STATION_FRONT.get());
            if (settings.equals(zone)) return;
            zone = settings;
            var buffer = PacketByteBufs.create();
            buffer.writeByte(zone.behind());
            buffer.writeByte(zone.front());
            ClientPlayNetworking.send(StationApproach.SETTINGS, buffer);
        });
        WorldRenderEvents.AFTER_ENTITIES.register(StationZoneRenderer::render);
    }

    private static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (lifetime == 0 || path.length < 2 || !TrainNotificationConfig.SHOW_STATION_ZONE.get()
                || client.world == null || !dimension.equals(client.world.getRegistryKey().getValue())
                || !(ControlsHandler.getContraption() instanceof CarriageContraptionEntity entity)
                || entity.getCarriage() == null || entity.getCarriage().train == null
                || !trainId.equals(entity.getCarriage().train.id)) return;

        VertexConsumer lines = context.consumers().getBuffer(RenderLayer.getLines());
        MatrixStack.Entry matrix = context.matrixStack().peek();
        Vec3d camera = context.camera().getPos();
        Vec3d left = null;
        Vec3d right = null;
        for (int i = 0; i < path.length; i++) {
            Vec3d tangent = path[Math.min(i + 1, path.length - 1)].subtract(path[Math.max(i - 1, 0)]);
            Vec3d side = new Vec3d(-tangent.z, 0, tangent.x).normalize().multiply(1.25);
            Vec3d center = path[i].subtract(camera);
            Vec3d nextLeft = center.add(side);
            Vec3d nextRight = center.subtract(side);
            if (i > 0) {
                line(matrix, lines, left, nextLeft, 0xFF43FFA1);
                line(matrix, lines, right, nextRight, 0xFF43FFA1);
            }
            if (i == markerIndex || i == 0 || i == path.length - 1 || i % 4 == 0) {
                line(matrix, lines, nextLeft, nextRight, i == markerIndex ? 0xFFFFFFFF : 0xFF43FFA1);
            }
            left = nextLeft;
            right = nextRight;
        }
    }

    private static void line(MatrixStack.Entry matrix, VertexConsumer lines, Vec3d from, Vec3d to, int color) {
        Vec3d direction = to.subtract(from).normalize();
        lines.vertex(matrix.getPositionMatrix(), (float) from.x, (float) from.y, (float) from.z)
            .color(color).normal(matrix.getNormalMatrix(), (float) direction.x, (float) direction.y, (float) direction.z).next();
        lines.vertex(matrix.getPositionMatrix(), (float) to.x, (float) to.y, (float) to.z)
            .color(color).normal(matrix.getNormalMatrix(), (float) direction.x, (float) direction.y, (float) direction.z).next();
    }
}
