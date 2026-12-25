package de.raphi.create_trainsim.physics;

import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageBogey;
import com.simibubi.create.content.trains.entity.Train;
import de.raphi.create_trainsim.controller.TrainPhysicsConfig;
import java.util.Collections;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class TrainWeather {
    private static final Logger LOGGER = LoggerFactory.getLogger("create_trainsim");
    private static final Set<Carriage> WARNED = Collections.newSetFromMap(new WeakHashMap<>());

    private TrainWeather() {
    }

    public static void update(Train train, MinecraftServer server) {
        if (train.graph == null) return;
        for (Carriage carriage : train.carriages) {
            CarriageAdhesion holder = (CarriageAdhesion) carriage;
            RailAdhesion.Profile previous = holder.createTrainsim$getAdhesion();
            OptionalDouble first = sample(carriage.leadingBogey(), server);
            OptionalDouble second = carriage.isOnTwoBogeys()
                ? sample(carriage.trailingBogey(), server) : first;
            if ((first.isEmpty() || second.isEmpty()) && WARNED.add(carriage)) {
                LOGGER.warn("Cannot sample rail weather for carriage {} of train {}; retaining last known adhesion",
                    carriage.id, train.id);
            }
            holder.createTrainsim$setAdhesion(new RailAdhesion.Profile(
                first.orElse(previous.first()), second.orElse(previous.second())));
        }
    }

    private static OptionalDouble sample(CarriageBogey bogey, MinecraftServer server) {
        var dimension = bogey.getDimension();
        if (dimension == null) return OptionalDouble.empty();
        ServerWorld world = server.getWorld(dimension);
        if (world == null) return OptionalDouble.empty();
        double dryAdhesion = TrainPhysicsConfig.DRY_ADHESION.get();
        if (!world.isRaining()) return OptionalDouble.of(dryAdhesion);
        var anchor = bogey.getAnchorPosition();
        if (anchor == null) return OptionalDouble.empty();
        BlockPos pos = BlockPos.ofFloored(anchor);
        if (!world.isChunkLoaded(pos)) return OptionalDouble.empty();
        boolean exposed = world.isSkyVisible(pos)
            && world.getTopY(Heightmap.Type.MOTION_BLOCKING, pos.getX(), pos.getZ()) <= pos.getY();
        return OptionalDouble.of(RailAdhesion.forWeather(true, exposed,
            world.getBiome(pos).value().getPrecipitation(pos), dryAdhesion,
            TrainPhysicsConfig.RAIN_GRIP_LOSS_PERCENT.get(), TrainPhysicsConfig.SNOW_GRIP_LOSS_PERCENT.get()));
    }
}
