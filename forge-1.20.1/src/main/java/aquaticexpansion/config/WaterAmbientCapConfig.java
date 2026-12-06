package aquaticexpansion.config;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.event.config.ModConfigEvent;

public final class WaterAmbientCapConfig {
    private static final int VANILLA_CAP = 20;
    private static final ForgeConfigSpec.BooleanValue ENABLED;
    private static final ForgeConfigSpec.IntValue CAP;
    private static final ForgeConfigSpec.BooleanValue EXTRA_ENABLED;
    private static final ForgeConfigSpec.DoubleValue EXTRA_PROBABILITY;
    public static final ForgeConfigSpec SPEC;

    private static volatile int activeCap = VANILLA_CAP;
    private static volatile double extraAttemptProbability;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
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

    public static void onConfigChanged(ModConfigEvent event) {
        if (event.getConfig().getSpec() == SPEC) {
            boolean unloading = event instanceof ModConfigEvent.Unloading;
            activeCap = unloading || !ENABLED.get() ? VANILLA_CAP : CAP.get();
            extraAttemptProbability = unloading || !EXTRA_ENABLED.get() ? 0.0 : EXTRA_PROBABILITY.get();
        }
    }

    public static double extraAttemptProbability() {
        return extraAttemptProbability;
    }

    public static int applyTo(int originalCap) {
        return originalCap == VANILLA_CAP ? activeCap : originalCap;
    }
}
