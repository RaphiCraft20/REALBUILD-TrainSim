package de.raphi.create_trainsim.client;

import com.simibubi.create.content.trains.entity.Train;
import java.util.UUID;
import net.minecraft.util.math.BlockPos;

public final class StationSettingsContext {
    private static BlockPos position;
    private static UUID trainId;

    private StationSettingsContext() {
    }

    public static void capture(BlockPos pos, Train train) {
        position = pos.toImmutable();
        trainId = train == null ? null : train.id;
    }

    public static BlockPos consume(UUID expectedTrain) {
        BlockPos result = expectedTrain.equals(trainId) ? position : null;
        position = null;
        trainId = null;
        return result;
    }
}
