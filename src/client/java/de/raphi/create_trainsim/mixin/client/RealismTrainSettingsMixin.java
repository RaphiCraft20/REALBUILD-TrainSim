package de.raphi.create_trainsim.mixin.client;

import com.simibubi.create.content.trains.entity.Train;
import de.mrjulsen.mcdragonlib.client.gui.widgets.base.DLWindow;
import de.mrjulsen.mcdragonlib.client.gui.widgets.base.DLWindowManager;
import de.mrjulsen.mcdragonlib.client.gui.widgets.base.DLGuiComponent;
import de.mrjulsen.mcdragonlib.client.gui.widgets.components.DLCycleButton;
import de.raphi.create_trainsim.client.RealismTrainControlPanel;
import java.util.ArrayList;
import java.util.List;
import net.Realism.Interfaces.ITrainInterface;
import net.Realism.gui.TrainSettingsGui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TrainSettingsGui.class, remap = false)
public abstract class RealismTrainSettingsMixin extends DLWindow {
    @Unique private final List<DLGuiComponent> createTrainsim$accelerationControls = new ArrayList<>();
    @Unique private int createTrainsim$componentIndex;
    public RealismTrainSettingsMixin(DLWindowManager manager) {
        super(manager);
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE",
        target = "Lnet/Realism/gui/TrainSettingsGui;addComponent(Lde/mrjulsen/mcdragonlib/client/gui/widgets/base/DLGuiComponent;)Lde/mrjulsen/mcdragonlib/client/gui/widgets/base/DLGuiComponent;"))
    private DLGuiComponent createTrainsim$captureAccelerationControls(TrainSettingsGui window, DLGuiComponent component) {
        int index = createTrainsim$componentIndex++;
        if (index >= 11 && index <= 15) createTrainsim$accelerationControls.add(component);
        return addComponent(component);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void createTrainsim$addTrainControl(DLWindowManager manager, ITrainInterface train, CallbackInfo ci) {
        if (train instanceof Train createTrain) {
            RealismTrainControlPanel.open(this, createTrain, this::createTrainsim$setRealismAccelerationVisible);
        }
    }

    @Unique
    private void createTrainsim$setRealismAccelerationVisible(boolean visible) {
        if (createTrainsim$accelerationControls.size() != 5) return;
        DLCycleButton<?> mode = (DLCycleButton<?>) createTrainsim$accelerationControls.get(0);
        boolean custom = mode.selectedIndex.get() == 2;
        for (int i = 0; i < createTrainsim$accelerationControls.size(); i++) {
            boolean show = i < 2 || custom;
            createTrainsim$accelerationControls.get(i).visible.set(visible && show);
        }
    }
}
