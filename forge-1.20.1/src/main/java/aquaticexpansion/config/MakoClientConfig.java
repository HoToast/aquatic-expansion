package aquaticexpansion.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** Values are read on the render thread only. No client classes in the registration path. */
public final class MakoClientConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.DoubleValue MOTION, FLASH;
    public static final ForgeConfigSpec.BooleanValue BEAMS;

    static {
        var builder = new ForgeConfigSpec.Builder();
        MOTION = builder.comment("Cockpit motion from 0 (stationary) to 1 (normal). Does not affect aiming.")
                .defineInRange("cockpitMotion", 1.0, 0.0, 1.0);
        BEAMS = builder.comment("Draw translucent MAKO-01 searchlight beams. Lamp lenses stay visible either way.")
                .define("visibleBeams", true);
        FLASH = builder.comment("Emergency lamps below 20 HP. 0 keeps a steady red indicator, 1 pulses at 1 Hz.")
                .defineInRange("emergencyFlash", 1.0, 0.0, 1.0);
        SPEC = builder.build();
    }

    private MakoClientConfig() {}
}
