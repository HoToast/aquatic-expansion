package aquaticexpansion.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class DrownedCaptainConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.DoubleValue REACQUIRE_DISTANCE;

    static {
        var builder = new ModConfigSpec.Builder();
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
