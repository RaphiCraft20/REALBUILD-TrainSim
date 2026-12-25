package de.raphi.create_trainsim.mainswitch;

import com.simibubi.create.api.behaviour.interaction.MovingInteractionBehaviour;
import com.simibubi.create.api.registry.SimpleRegistry;
import com.simibubi.create.content.contraptions.actors.trainControls.ControlsInteractionBehaviour;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;

public final class GrenzzeichenCabSupport {
    public static final TagKey<Block> CABS = TagKey.of(RegistryKeys.BLOCK, new Identifier("grenzzeichen", "cabs"));

    private GrenzzeichenCabSupport() {
    }

    public static void registerInteractionBehaviour() {
        MovingInteractionBehaviour.REGISTRY.registerProvider(
                SimpleRegistry.Provider.forBlockTag(CABS, new ControlsInteractionBehaviour()));
        FabricLoader loader = FabricLoader.getInstance();
        loader.getModContainer("grenzzeichen").ifPresent(mod -> {
            if (!mod.getMetadata().getVersion().getFriendlyString().equals("1.5.2")) {
                return;
            }
            if (!ResourceManagerHelper.registerBuiltinResourcePack(
                    new Identifier("create_trainsim", "grenzzeichen_152_fix"),
                    loader.getModContainer("create_trainsim").orElseThrow(),
                    ResourcePackActivationType.ALWAYS_ENABLED)) {
                throw new IllegalStateException("Could not register Grenzzeichen 1.5.2 tag fix");
            }
        });
    }
}
