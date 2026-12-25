package de.raphi.create_trainsim.controller;

import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.station.GlobalStation;
import de.raphi.create_trainsim.compat.BetterTrainSwitches;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

public final class StationApproach {
    public static final Identifier SETTINGS = new Identifier("create_trainsim", "station_zone");
    public static final Identifier DISPLAY = new Identifier("create_trainsim", "station_track_zone");
    private static final Map<ServerPlayNetworkHandler, StationApproach> DRIVERS = new WeakHashMap<>();

    private StationZone zone = StationZone.DEFAULT;
    private final StationStop stop = new StationStop();
    private boolean backwards;

    private record Marker(GlobalStation station, double remaining, TravellingPoint point) {}

    private StationApproach() {}

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(SETTINGS, (server, player, handler, buffer, sender) -> {
            StationZone settings = new StationZone(buffer.readUnsignedByte(), buffer.readUnsignedByte());
            server.execute(() -> driver(player).zone = settings);
        });
    }

    private static StationApproach driver(ServerPlayerEntity player) {
        return DRIVERS.computeIfAbsent(player.networkHandler, ignored -> new StationApproach());
    }

    public static void control(ServerPlayerEntity player, Train train) {
        if (train == null || !BetterTrainSwitches.driving(train)) return;
        driver(player).update(player, train);
    }

    private void update(ServerPlayerEntity player, Train train) {
        int tick = player.getServer().getTicks();
        if (!train.manualTick || train.invalid || train.derailed || train.graph == null || train.carriages.isEmpty()
                || train.carriageWaitingForChunks != -1 || train.speedBeforeStall != null
                || train.navigation.destination != null || train.getCurrentStation() != null) {
            stop.reset();
            return;
        }
        boolean display = tick % 10 == 0 && ServerPlayNetworking.canSend(player, DISPLAY);
        if (train.speed != 0) backwards = train.speed < 0;
        boolean checkStop = stop.observe(train.id, tick, train.speed);
        if (!display && !checkStop) return;

        TravellingPoint axle = backwards
            ? train.carriages.get(train.carriages.size() - 1).getTrailingPoint()
            : train.carriages.get(0).getLeadingPoint();
        if (axle.edge == null || axle.edge.isInterDimensional()) {
            stop.reset();
            return;
        }
        Marker marker = find(train, axle, true);
        if (marker == null) marker = find(train, axle, false);
        if (marker == null) {
            if (checkStop) stop.reset();
            return;
        }
        if (display && axle.node1.getLocation().getDimension() == player.getWorld().getRegistryKey()) {
            sendZone(player, train, axle, marker);
        }
        if (checkStop && stop.confirm(marker.station.id, marker.remaining, zone)) {
            marker.station.reserveFor(train);
            train.arriveAt(marker.station);
        }
    }

    private Marker find(Train train, TravellingPoint axle, boolean past) {
        TravellingPoint scout = new TravellingPoint(axle.node1, axle.node2, axle.edge, axle.position, axle.upsideDown);
        boolean reverse = backwards != past;
        var steering = scout.steer(train.manualSteer, new Vec3d(0, 1, 0));
        var selector = BetterTrainSwitches.scout(train, reverse, steering);
        // Create excludes the end of a traversal. Scan slightly beyond, then check the exact limit.
        double range = past ? zone.front() : zone.behind() + 100;
        Marker[] found = new Marker[1];
        scout.travel(train.graph, (reverse ? -1 : 1) * (range + 0.001), selector, (distance, point) -> {
            if (distance > range || !(point.getFirst() instanceof GlobalStation station)
                    || !station.canApproachFrom(past ? point.getSecond().getFirst() : point.getSecond().getSecond())
                    || !BetterTrainSwitches.mayApproach(train, station)) return false;
            Train reserved = station.getNearestTrain();
            if (reserved == null || reserved == train) {
                found[0] = new Marker(station, past ? -distance : distance, scout);
            }
            return true;
        }, scout.ignoreTurns(), portal -> true);
        return found[0];
    }

    private void sendZone(ServerPlayerEntity player, Train train, TravellingPoint axle, Marker marker) {
        List<Vec3d> path = new ArrayList<>();
        sample(train, marker.point, axle, true, zone.behind(), path);
        Collections.reverse(path);
        int markerIndex = path.size();
        path.add(trackPosition(train, marker.point));
        sample(train, marker.point, axle, false, zone.front(), path);
        var buffer = PacketByteBufs.create();
        buffer.writeUuid(train.id);
        buffer.writeIdentifier(player.getWorld().getRegistryKey().getValue());
        buffer.writeVarInt(markerIndex);
        buffer.writeVarInt(path.size());
        for (Vec3d point : path) {
            buffer.writeDouble(point.x);
            buffer.writeDouble(point.y);
            buffer.writeDouble(point.z);
        }
        ServerPlayNetworking.send(player, DISPLAY, buffer);
    }

    private void sample(Train train, TravellingPoint marker, TravellingPoint axle, boolean behind,
            int length, List<Vec3d> path) {
        TravellingPoint point = new TravellingPoint(marker.node1, marker.node2, marker.edge,
            marker.position, marker.upsideDown);
        boolean reverse = backwards != behind;
        var selector = behind ? point.follow(axle)
            : BetterTrainSwitches.scout(train, reverse, point.steer(train.manualSteer, new Vec3d(0, 1, 0)));
        for (int i = 0; i < length * 2; i++) {
            double moved = point.travel(train.graph, reverse ? -0.5 : 0.5, selector,
                point.ignoreEdgePoints(), point.ignoreTurns(), portal -> true);
            if (moved == 0 || point.edge.isInterDimensional()) break;
            path.add(trackPosition(train, point));
            if (point.blocked) break;
        }
    }

    private static Vec3d trackPosition(Train train, TravellingPoint point) {
        double t = point.position / point.edge.getLength();
        return point.edge.getPosition(train.graph, t)
            .add(point.edge.getNormal(train.graph, t).multiply(point.upsideDown ? -0.2 : 0.2));
    }
}
