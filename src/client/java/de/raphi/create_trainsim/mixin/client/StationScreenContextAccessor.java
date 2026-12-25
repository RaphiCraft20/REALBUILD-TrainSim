package de.raphi.create_trainsim.mixin.client;

import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import java.lang.ref.WeakReference;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.simibubi.create.content.trains.station.AbstractStationScreen", remap = false)
public interface StationScreenContextAccessor {
    @Accessor("blockEntity")
    StationBlockEntity createTrainsim$getStationBlockEntity();

    @Accessor("displayedTrain")
    WeakReference<Train> createTrainsim$getDisplayedTrain();
}
