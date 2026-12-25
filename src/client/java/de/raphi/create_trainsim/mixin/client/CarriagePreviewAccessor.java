package de.raphi.create_trainsim.mixin.client;

import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CarriageContraptionEntity.class)
public interface CarriagePreviewAccessor {
    @Accessor("carriage")
    void createTrainsim$setPreviewCarriage(Carriage carriage);
}
