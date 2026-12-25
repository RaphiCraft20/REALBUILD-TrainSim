package de.raphi.create_trainsim.spawning;

import fuzs.forgeconfigapiport.api.config.v2.ForgeConfigRegistry;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ModConfig;

public final class TrainSpawnConfig {
    public enum Mode { CREATIVE_ONLY, SURVIVAL_MATERIALS }

    public static final ForgeConfigSpec.EnumValue<Mode> MODE;
    public static final ForgeConfigSpec.BooleanValue ALLOW_UNSUPPORTED_MATERIALS;
    private static final ForgeConfigSpec SPEC;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("trainSpawning");
        MODE = builder.comment("CREATIVE_ONLY: only Creative players and operators may scan or spawn.",
                "SURVIVAL_MATERIALS: Survival players may scan their trains and spawn using inventory materials.",
                "Creative players and operators do not pay materials in either mode.")
            .defineEnum("mode", Mode.CREATIVE_ONLY);
        ALLOW_UNSUPPORTED_MATERIALS = builder.comment(
                "Allow scanning blocks whose schematic material requirements Create cannot determine.",
                "WARNING: Such blocks are free when spawning, including in SURVIVAL_MATERIALS mode.",
                "This affects newly scanned presets; their saved material bills do not change when this setting changes.",
                "Storage that cannot be safely emptied is always rejected.")
            .define("allowUnsupportedMaterials", false);
        builder.pop();
        SPEC = builder.build();
    }

    private TrainSpawnConfig() {
    }

    public static void register() {
        ForgeConfigRegistry.INSTANCE.register("create_trainsim", ModConfig.Type.SERVER, SPEC,
            "create_trainsim-spawning.toml");
    }
}
