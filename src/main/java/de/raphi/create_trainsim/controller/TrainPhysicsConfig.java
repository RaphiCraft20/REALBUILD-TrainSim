package de.raphi.create_trainsim.controller;

import fuzs.forgeconfigapiport.api.config.v2.ForgeConfigRegistry;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ModConfig;

public final class TrainPhysicsConfig {
    public static final ForgeConfigSpec.DoubleValue UPHILL_EFFECT;
    public static final ForgeConfigSpec.DoubleValue DOWNHILL_EFFECT;
    public static final ForgeConfigSpec.DoubleValue DRY_ADHESION;
    public static final ForgeConfigSpec.IntValue RAIN_GRIP_LOSS_PERCENT;
    public static final ForgeConfigSpec.IntValue SNOW_GRIP_LOSS_PERCENT;
    private static final ForgeConfigSpec SPEC;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.translation("create_trainsim.configuration.physics").push("physics");
        UPHILL_EFFECT = builder.translation("create_trainsim.configuration.physics.uphill")
            .comment("Gradient effect when travelling uphill; 1.0 is the original coasting strength.")
            .defineInRange("uphillEffect", 1.3, 0.0, 20.0);
        DOWNHILL_EFFECT = builder.translation("create_trainsim.configuration.physics.downhill")
            .comment("Gradient effect when travelling downhill; 1.0 is the original coasting strength.")
            .defineInRange("downhillEffect", 0.8, 0.0, 20.0);
        DRY_ADHESION = builder.translation("create_trainsim.configuration.physics.dry_adhesion")
            .comment("Dry rail adhesion coefficient in REALBUILD physics mode. Lower values make wheel slip more likely",
                "and reduce available traction and braking grip. Rain and snow grip are percentages of this value.")
            .defineInRange("dryAdhesion", 0.25, 0.01, 1.0);
        RAIN_GRIP_LOSS_PERCENT = builder.translation("create_trainsim.configuration.physics.rain_grip_loss")
            .comment("Percentage of dry rail grip lost in rain. Affects traction, wheel slip and braking in REALBUILD physics mode.",
                "0 disables the rain effect; 68 is the default. Snow is unaffected.")
            .defineInRange("rainGripLossPercent", 68, 0, 95);
        SNOW_GRIP_LOSS_PERCENT = builder.translation("create_trainsim.configuration.physics.snow_grip_loss")
            .comment("Percentage of dry rail grip lost in snow. Affects traction, wheel slip and braking in REALBUILD physics mode.",
                "0 disables the snow effect; 80 is the default. Rain is unaffected.")
            .defineInRange("snowGripLossPercent", 80, 0, 95);
        builder.pop();
        SPEC = builder.build();
    }

    private TrainPhysicsConfig() {
    }

    public static void register() {
        ForgeConfigRegistry.INSTANCE.register("create_trainsim", ModConfig.Type.COMMON, SPEC);
    }
}
