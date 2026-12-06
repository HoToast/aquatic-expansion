package aquaticexpansion.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class DrownedCaptainConfig {
    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.DoubleValue REACQUIRE_DISTANCE;

    static {
        var builder = new ForgeConfigSpec.Builder();
        REACQUIRE_DISTANCE = builder.comment("Provisional alert radius after returning to a shipwreck, in blocks.")
                .defineInRange("reacquireDistance", 40.0, 1.0, 47.0);
        SPEC = builder.build();
    }

    private DrownedCaptainConfig() {
    }

    public static double reacquireDistance() {
        return REACQUIRE_DISTANCE.get();
    }
}
