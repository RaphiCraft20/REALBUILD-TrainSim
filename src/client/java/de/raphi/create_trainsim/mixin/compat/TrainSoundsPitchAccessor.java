package de.raphi.create_trainsim.mixin.compat;

import net.minecraft.client.sound.AbstractSoundInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractSoundInstance.class)
public interface TrainSoundsPitchAccessor {
    @Accessor("pitch")
    void createTrainsim$setPitch(float pitch);
}
