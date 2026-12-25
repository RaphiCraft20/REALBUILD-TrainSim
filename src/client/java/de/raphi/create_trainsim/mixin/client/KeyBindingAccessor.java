package de.raphi.create_trainsim.mixin.client;

import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(KeyBinding.class)
public interface KeyBindingAccessor {
    @Accessor("boundKey")
    InputUtil.Key createTrainsim$boundKey();

    @Invoker("reset")
    void createTrainsim$reset();

    @Accessor("timesPressed")
    int createTrainsim$timesPressed();

    @Accessor("timesPressed")
    void createTrainsim$setTimesPressed(int value);
}
