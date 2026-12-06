package aquaticexpansion.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class ReefFishConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue ANGELFISH_REST_TICKS;
    public static final ForgeConfigSpec.IntValue ANGELFISH_REST_JITTER_TICKS;
    public static final ForgeConfigSpec.IntValue ANGELFISH_DISPLAY_TICKS;
    public static final ForgeConfigSpec.DoubleValue ANGELFISH_RANGE;
    public static final ForgeConfigSpec.DoubleValue ANGLERFISH_LUNGE_SPEED;
    public static final ForgeConfigSpec.IntValue ANGLERFISH_LUNGE_TICKS;
    public static final ForgeConfigSpec.IntValue ANGLERFISH_COOLDOWN_TICKS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("angelfishDisplacement");
        ANGELFISH_REST_TICKS = builder.comment("Minimum delay before an adult starts another display.")
                .defineInRange("restTicks", 300, 40, 24000);
        ANGELFISH_REST_JITTER_TICKS = builder.comment("Additional random delay from zero through this value.")
                .defineInRange("restJitterTicks", 300, 0, 24000);
        ANGELFISH_DISPLAY_TICKS = builder.comment("Maximum duration of an active displacement display.")
                .defineInRange("displayTicks", 80, 20, 400);
        ANGELFISH_RANGE = builder.comment("Maximum distance to another adult angelfish, in blocks.")
                .defineInRange("range", 6.0, 2.0, 16.0);
        builder.pop();
        builder.push("anglerfishAmbush");
        ANGLERFISH_LUNGE_SPEED = builder.comment("Test parameter: lunge speed in blocks per tick.")
                .defineInRange("lungeSpeed", 0.58, 0.1, 0.9);
        ANGLERFISH_LUNGE_TICKS = builder.comment("Test parameter: total swipe animation/state length, including the bite.")
                .defineInRange("lungeTicks", 8, 6, 20);
        ANGLERFISH_COOLDOWN_TICKS = builder.comment("Test parameter: ticks before a new ambush after the lunge.")
                .defineInRange("cooldownTicks", 80, 12, 1200);
        builder.pop();
        SPEC = builder.build();
    }

    private ReefFishConfig() {
    }
}
