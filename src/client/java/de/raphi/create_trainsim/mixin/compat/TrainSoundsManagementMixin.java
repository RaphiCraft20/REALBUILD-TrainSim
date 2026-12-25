package de.raphi.create_trainsim.mixin.compat;

import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import de.raphi.create_trainsim.client.VehiclePhysicsScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "de.ultrabuild.trainsounds.client.gui.CarriageManagementScreen", remap = false)
public abstract class TrainSoundsManagementMixin extends Screen {
    @Shadow @Final private int anchorEntityId;
    @Shadow private CarriageContraptionEntity currentCarriage() { throw new AssertionError(); }

    protected TrainSoundsManagementMixin(Text title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void createTrainsim$addPhysicsButton(CallbackInfo callback) {
        addDrawableChild(ButtonWidget.builder(Text.translatable("screen.create_trainsim.vehicle.open"), button -> {
            CarriageContraptionEntity selected = currentCarriage();
            if (client == null || client.world == null || selected == null
                    || !(client.world.getEntityById(anchorEntityId) instanceof CarriageContraptionEntity anchor)
                    || anchor.trainId == null) {
                if (client != null && client.player != null) {
                    client.player.sendMessage(Text.translatable("screen.create_trainsim.vehicle.unavailable"), true);
                }
                return;
            }
            client.setScreen(new VehiclePhysicsScreen(this, anchorEntityId, anchor.trainId, selected.carriageIndex));
        }).dimensions(width - 110, 8, 102, 20).build());
    }
}
