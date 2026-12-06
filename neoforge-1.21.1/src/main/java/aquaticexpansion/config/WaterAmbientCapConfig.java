package aquaticexpansion.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class WaterAmbientCapConfig {
    private static final int VANILLA_CAP = 20;
    private static final ModConfigSpec.BooleanValue ENABLED;
    private static final ModConfigSpec.IntValue CAP;
    private static final ModConfigSpec.BooleanValue EXTRA_ENABLED;
    private static final ModConfigSpec.DoubleValue EXTRA_PROBABILITY;
    public static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        ENABLED = builder.comment("Adjust the vanilla WATER_AMBIENT natural spawn cap. Disable if another mod manages it.")
                .define("enableWaterAmbientCapPatch", true);
        CAP = builder.comment("Base cap shared by vanilla and modded WATER_AMBIENT mobs.")
                .defineInRange("waterAmbientCap", 50, 0, 1024);
        EXTRA_ENABLED = builder.comment("Allow an independent extra WATER_AMBIENT spawn origin per eligible chunk pass.")
                .define("enableExtraWaterAmbientSpawnAttempt", true);
        EXTRA_PROBABILITY = builder.comment("Chance of one extra attempt (0.67 gives up to 1.67 attempts on average).")
                .defineInRange("extraWaterAmbientSpawnAttemptProbability", 0.67, 0.0, 1.0);
        SPEC = builder.build();
    }

    private WaterAmbientCapConfig() {
    }

    public static double extraAttemptProbability() {
        return SPEC.isLoaded() && EXTRA_ENABLED.get() ? EXTRA_PROBABILITY.get() : 0.0;
    }

    public static int applyTo(int originalCap) {
        return originalCap == VANILLA_CAP && SPEC.isLoaded() && ENABLED.get() ? CAP.get() : originalCap;
    }
}
