package de.raphi.create_trainsim.mixin.client;

import de.raphi.create_trainsim.client.layers.KeybindingLayersScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.ControlsOptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ControlsOptionsScreen.class)
public abstract class ControlsOptionsScreenMixin extends Screen {
    protected ControlsOptionsScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void createTrainsim$addLayersButton(CallbackInfo callback) {
        int y = height / 6 - 12 + 96;
        addDrawableChild(ButtonWidget.builder(Text.translatable("screen.create_trainsim.layers"),
            button -> client.setScreen(new KeybindingLayersScreen(this)))
            .dimensions(width / 2 - 100, y, 200, 20).build());
    }
}
