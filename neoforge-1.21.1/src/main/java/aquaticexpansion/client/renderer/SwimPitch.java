package aquaticexpansion.client.renderer;

/** Visual smoothing, one instance per fish. Units: blocks/tick and degrees, nose up positive. */
final class SwimPitch {
    public enum Profile {
        MACKEREL(30, 3), SKIPJACK_TUNA(30, 2.6), BLUEFIN_TUNA(25, 2),
        SHORTFIN_MAKO_SHARK(35, 2.2),
        LEOPARD_SHARK(25, 2.5), CHIMAERA(20, 2), FLASHLIGHT_FISH(40, 3);
        final double limit, rate;
        Profile(double limit, double rate) { this.limit = limit; this.rate = rate; }
    }

    private static final double MIN_VERTICAL_STEP = .008;
    private final Profile profile;
    private double vertical, horizontal, previous, current;
    private long last = Long.MIN_VALUE;
    private int direction, movingTicks, quietTicks;
    private double verticalTravel;
    private boolean confirmed;

    public SwimPitch(Profile profile) { this.profile = profile; }

    public void reset() {
        clearDirection();
        vertical = horizontal = previous = current = 0;
        last = Long.MIN_VALUE;
    }

    private void clearDirection() {
        direction = movingTicks = quietTicks = 0;
        verticalTravel = 0;
        confirmed = false;
    }

    // Count actual movement, not the smoothing tail left after a short correction.
    private void updateDirection(double dy, boolean burst) {
        if (Math.abs(dy) <= MIN_VERTICAL_STEP) {
            // Only an established climb or dive can bridge a single quiet tick.
            if (!confirmed || ++quietTicks >= 2) clearDirection();
            return;
        }

        int sign = dy > 0 ? 1 : -1;
        if (sign != direction) clearDirection();
        direction = sign;
        quietTicks = 0;
        if (confirmed) return;

        movingTicks++;
        verticalTravel += Math.abs(dy);
        // Fast horizontal pursuit alone should not lower the vertical thresholds.
        boolean rapid = burst && verticalTravel >= .035 * movingTicks;
        confirmed = movingTicks >= (rapid ? 2 : 3) && verticalTravel >= (rapid ? .08 : .15);
    }

    private static double clamp(double x, double max) {
        return Math.max(-max, Math.min(x, max));
    }

    /** Supply the displacement between two consecutive client ticks, never per render pass.
     *  Pass active=false on special poses, death, stranding, teleport or when out of water. */
    public void tick(long tick, double dx, double dy, double dz, boolean active, boolean burst) {
        double speed = Math.hypot(dx, dz);
        if (!active || !(Math.hypot(speed, dy) < 1.5)) {
            reset();
            return;
        }
        if (last == tick) return;
        if (last != Long.MIN_VALUE && tick != last + 1) {
            reset();
            last = tick;
            return;
        }
        last = tick;
        previous = current;
        updateDirection(dy, burst);
        // Smooth signed vertical speed first, so alternating corrections cancel out.
        double alpha = burst ? .55 : .36;
        vertical += alpha * (dy - vertical);
        horizontal += alpha * (speed - horizontal);
        double rise = Math.abs(vertical);
        double t = Math.min(1, Math.max(0, (rise - MIN_VERTICAL_STEP) / .017));
        double gain = t*t*(3 - 2*t);
        double angle = Math.toDegrees(Math.atan2(vertical, Math.max(horizontal, .052)));
        // Ease back to level while waiting for confirmation or a change of sign.
        double target = confirmed && direction * vertical > 0
                ? clamp(angle * gain, profile.limit + (burst ? 8 : 0)) : 0;
        double rate = profile.rate * (burst ? 1.45 : 1);
        double response = burst ? .42 : Math.abs(target) < Math.abs(current) ? .23 : .30;
        current += clamp((target - current) * response, rate);
        if (target == 0 && Math.abs(current) < .025) current = 0;
    }

    /** Signed rotation for Axis.XP, already converted to model space. No mutation here. */
    public float render(double partialTick) {
        return (float)(previous + (current - previous) * Math.min(1, Math.max(0, partialTick)));
    }
}
