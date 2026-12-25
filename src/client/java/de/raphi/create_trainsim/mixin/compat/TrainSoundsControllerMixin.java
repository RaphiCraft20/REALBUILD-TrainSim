package de.raphi.create_trainsim.mixin.compat;

import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import de.raphi.create_trainsim.compat.TrainSoundsModeCarrier;
import de.raphi.create_trainsim.compat.TrainSoundsMotion;
import de.ultrabuild.trainsounds.client.sound.GeneratedTrainSoundInstance;
import de.ultrabuild.trainsounds.logic.TrainMotionCarrier;
import de.ultrabuild.trainsounds.sound.SoundProfile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "de.ultrabuild.trainsounds.client.sound.GeneratedSoundController", remap = false)
public abstract class TrainSoundsControllerMixin {
    @Shadow
    private GeneratedTrainSoundInstance instance;

    @Unique
    private float createTrainsim$fade = -1;

    @ModifyVariable(method = "tick", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private boolean createTrainsim$soundEnabled(boolean enabled, CarriageContraptionEntity entity,
            SoundProfile profile, boolean originalEnabled, float volume) {
        boolean allowed = ((TrainSoundsModeCarrier) entity).createTrainsim$getSoundMode()
            != TrainSoundsMotion.Mode.MUTED;
        createTrainsim$fade = TrainSoundsMotion.fade(createTrainsim$fade, allowed);
        return enabled && createTrainsim$fade > 0;
    }

    @ModifyVariable(method = "updateControl", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float createTrainsim$soundVolume(float volume) {
        return volume * createTrainsim$fade;
    }

    @Inject(method = "tick", at = {
        @At(value = "INVOKE",
            target = "Lnet/minecraft/client/sound/SoundManager;play(Lnet/minecraft/client/sound/SoundInstance;)V",
            shift = At.Shift.BEFORE, remap = true),
        @At("TAIL")
    })
    private void createTrainsim$soundPitch(CarriageContraptionEntity entity, SoundProfile profile,
            boolean enabled, float volume, CallbackInfo callback) {
        if (instance != null) {
            ((TrainSoundsPitchAccessor) instance).createTrainsim$setPitch(TrainSoundsMotion.pitch(createTrainsim$fade));
        }
    }

    @Redirect(method = "updateControl", at = @At(value = "INVOKE",
        target = "Lde/ultrabuild/trainsounds/logic/TrainMotionCarrier;trainsounds$getServerLoad()F"))
    private float createTrainsim$soundLoad(TrainMotionCarrier carrier) {
        return TrainSoundsMotion.load(((TrainSoundsModeCarrier) carrier).createTrainsim$getSoundMode(),
            carrier.trainsounds$getServerLoad());
    }
}
