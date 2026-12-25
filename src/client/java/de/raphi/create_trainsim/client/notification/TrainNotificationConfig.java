package de.raphi.create_trainsim.client.notification;

import de.raphi.create_trainsim.controller.StationZone;
import fuzs.forgeconfigapiport.api.config.v2.ForgeConfigRegistry;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ModConfig;

public final class TrainNotificationConfig {
    public static final ForgeConfigSpec.BooleanValue ENABLED;
    public static final ForgeConfigSpec.IntValue DURATION_MS;
    public static final ForgeConfigSpec.IntValue MAX_VISIBLE;
    public static final ForgeConfigSpec.IntValue VERTICAL_OFFSET;
    public static final ForgeConfigSpec.IntValue ANIMATION_MS;
    public static final ForgeConfigSpec.BooleanValue MERGE_REPEATED;
    public static final ForgeConfigSpec.BooleanValue SHOW_DEBUG_HUD;
    public static final ForgeConfigSpec.BooleanValue SHOW_CREATE_SPEED_BAR;
    public static final ForgeConfigSpec.BooleanValue SHOW_STATION_ZONE;
    public static final ForgeConfigSpec.IntValue STATION_BEHIND;
    public static final ForgeConfigSpec.IntValue STATION_FRONT;
    private static final ForgeConfigSpec SPEC;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.translation("create_trainsim.configuration.notifications").push("notifications");
        ENABLED = builder.translation("create_trainsim.configuration.notifications.enabled")
            .comment("Show train control notifications.").define("enabled", true);
        DURATION_MS = builder.translation("create_trainsim.configuration.notifications.duration")
            .comment("Time in milliseconds that a notification remains fully visible.")
            .defineInRange("durationMs", 2500, 500, 10000);
        MAX_VISIBLE = builder.translation("create_trainsim.configuration.notifications.max_visible")
            .comment("Maximum number of notifications on screen.").defineInRange("maxVisible", 4, 1, 8);
        VERTICAL_OFFSET = builder.translation("create_trainsim.configuration.notifications.vertical_offset")
            .comment("Vertical offset in GUI pixels from the default position.")
            .defineInRange("verticalOffset", 0, -200, 300);
        ANIMATION_MS = builder.translation("create_trainsim.configuration.notifications.animation")
            .comment("Slide and stacking animation duration in milliseconds.")
            .defineInRange("animationMs", 220, 100, 800);
        MERGE_REPEATED = builder.translation("create_trainsim.configuration.notifications.merge")
            .comment("Refresh an existing notification when the same system changes.")
            .define("mergeRepeated", true);
        SHOW_DEBUG_HUD = builder.translation("create_trainsim.configuration.notifications.debug_hud")
            .comment("Show the permanent bottom-left train status for debugging.")
            .define("showDebugHud", false);
        SHOW_CREATE_SPEED_BAR = builder.translation("create_trainsim.configuration.notifications.create_speed_bar")
            .comment("Show Create's adjustable train speed bar above the hotbar.")
            .define("showCreateSpeedBar", false);
        builder.pop();
        builder.translation("create_trainsim.configuration.station_zone").push("stationZone");
        SHOW_STATION_ZONE = builder.translation("create_trainsim.configuration.station_zone.visible")
            .comment("Outline the stopping zone on the tracks while driving.")
            .define("visible", true);
        STATION_BEHIND = builder.translation("create_trainsim.configuration.station_zone.behind")
            .comment("Blocks before the marker. Always at least one block longer than the overshoot allowance.")
            .defineInRange("behind", StationZone.DEFAULT.behind(), 1, StationZone.MAX_BEHIND);
        STATION_FRONT = builder.translation("create_trainsim.configuration.station_zone.front")
            .comment("Allowed overshoot in blocks beyond the marker.")
            .defineInRange("front", StationZone.DEFAULT.front(), 0, StationZone.MAX_FRONT);
        builder.pop();
        SPEC = builder.build();
    }

    private TrainNotificationConfig() {
    }

    public static void register() {
        ForgeConfigRegistry.INSTANCE.register("create_trainsim", ModConfig.Type.CLIENT, SPEC);
    }
}
