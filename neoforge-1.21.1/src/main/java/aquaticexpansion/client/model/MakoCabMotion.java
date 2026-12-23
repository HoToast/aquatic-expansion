package aquaticexpansion.client.model;

import aquaticexpansion.mako.MakoDrive;
import aquaticexpansion.mako.MakoEntity;
import net.minecraft.util.Mth;

/** Tick envelopes belong only to the local view, and are discarded on camera or seat changes. */
public record MakoCabMotion(float x, float y, float roll, float eyeOffset) {
    private static int driverView = -1, lastTick, stepStart;
    private static float lift, previousLift;
    private static boolean stepping;

    private static float approach(float old, float target) { return Mth.lerp(.32F, old, target); }

    public static void reset() {
        driverView = -1;
        lift = previousLift = 0;
        stepping = false;
        stepStart = -40;
    }

    // Shared distance clock for the legs, footfalls and camera.
    // Compress, rebound and settle within the first part of the stance. Never add random jitter.
    static float footfall(float sinceContact, boolean wet) {
        float u = sinceContact / (wet ? 7F : 5F);
        if (u >= 1) return 0;
        return Mth.sin((wet ? 3 : 4) * (float)Math.PI * u) * (1 - u) * (1 - u);
    }

    public static MakoCabMotion sample(MakoEntity m, float partial, float strength) {
        if (driverView != m.getId() || m.tickCount - lastTick > 2) {
            reset();
            driverView = m.getId();
            lastTick = -1;
        }
        int flags = m.motion();
        boolean wet = (flags & MakoDrive.WET) != 0;
        if (lastTick != m.tickCount) {
            lastTick = m.tickCount;
            previousLift = lift;
            lift = approach(lift, (flags & MakoDrive.RISING) != 0 ? -1 : (flags & MakoDrive.SINKING) != 0 ? 1 : 0);
            boolean step = (flags & MakoDrive.STEP) != 0;
            if (step && !stepping) stepStart = m.tickCount;
            stepping = step;
        }
        float t = m.tickCount + partial;
        var gait = m.gait();
        float phase = gait.phase(partial) * 2 * (float)Math.PI;
        float stride = gait.weight(partial) * (wet ? .48F : 1 + gait.run(partial) * .34F);
        float half = Mth.lerp(gait.run(partial), wet ? 28 : 19, 14);
        // Foot plants follow distance. Keep the shock impulse short even at lava walking speed.
        if ((flags & MakoDrive.LAVA) != 0) half /= (float)MakoDrive.LAVA_SCALE;
        float cycle = gait.phase(partial) * 2 * half;
        float jump = (flags & MakoDrive.LAUNCH) != 0 ? -.019F * Mth.sin(Math.min(1, gait.age(partial) / 4) * Mth.PI)
                : (flags & MakoDrive.LANDING) != 0 ? .026F * Mth.sin(Math.min(1, gait.age(partial) / 6) * Mth.PI) : 0;
        float bump = Mth.sin(Mth.clamp((t - stepStart) / 12, 0, 1) * (float)Math.PI);
        float side = Mth.sin(phase) * stride;
        boolean groundedStride = (flags & MakoDrive.GROUNDED_STRIDE) != 0;
        float pulse = groundedStride ? stride * footfall(cycle % half, wet) : 0;
        float lateral = cycle < half ? -pulse : pulse;
        return new MakoCabMotion(strength * (.004F * side + .0021F * lateral),
                strength * (.0065F * Mth.cos(phase * 2) * stride + .003F * Mth.lerp(partial, previousLift, lift)
                        + jump - .012F * bump * bump - .0115F * pulse),
                strength * (.0035F * side + .0024F * lateral),
                strength * (jump - .052F * pulse));
    }
}
