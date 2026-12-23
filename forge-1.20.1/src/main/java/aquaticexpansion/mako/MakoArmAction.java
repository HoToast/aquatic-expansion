package aquaticexpansion.mako;

import aquaticexpansion.mako.MakoArmItem.State;
import java.util.Locale;

/** Common timing and reach. The server owns transitions and effects. */
public enum MakoArmAction {
    PUNCH(10, 0, 20, 3.5), INTERACT(7, 0, 10, 5),
    DRILL_START(6, 6, 0, 4.5), DRILL_LOOP(5, 0, 0, 4.5), DRILL_STOP(8, 8, 0, 0),
    SLASH(11, 0, 20, 5), FIRE_RECOIL(7, 0, 8, 128);

    public final String key = name().toLowerCase(Locale.ROOT);
    public final int ticks, marker, cooldown;
    public final double range;

    MakoArmAction(int ticks, int marker, int cooldown, double range) {
        this.cooldown = cooldown;
        this.range = range;
        this.ticks = ticks;
        this.marker = marker;
    }

    /** All drilling phases share the original spin-up epoch, including when saved mid-brake. */
    public State begin(State old, long now) {
        long start = now, end = now + ticks;
        if (this == DRILL_START || this == DRILL_LOOP) {
            if (now < old.until() && (DRILL_START.key.equals(old.action()) || DRILL_LOOP.key.equals(old.action())))
                return old;
            if (this == DRILL_LOOP) start -= DRILL_START.ticks;
            end = Long.MAX_VALUE;
        } else if (this == DRILL_STOP) {
            if (now >= old.until() || !(DRILL_START.key.equals(old.action()) || DRILL_LOOP.key.equals(old.action())))
                return old;
            start = old.started();
            // A short tap finishes the run-up instead of jumping to full speed mid-frame.
            end = Math.max(now, start + DRILL_START.ticks) + ticks;
        }
        return new State(key, start, end, old.ready(), old.held());
    }

    public MakoArmAction phase(State state, long now) {
        if (now < state.started() || now >= state.until()) return null;
        if (this == DRILL_START || this == DRILL_LOOP || this == DRILL_STOP) {
            if (now - state.started() < DRILL_START.ticks) return DRILL_START;
            if (this == DRILL_STOP && now >= state.until() - ticks) return DRILL_STOP;
            return DRILL_LOOP;
        }
        return now - state.started() < ticks ? this : null;
    }

    public long localTick(State state, long now) {
        if (this == DRILL_STOP) return now - (state.until() - ticks);
        long age = now - state.started();
        return this == DRILL_LOOP ? Math.floorMod(age - DRILL_START.ticks, ticks) : age;
    }

    /** Whole ticks of rotation at the instant of release, modulo one turn. */
    public int brakePhase(State state) {
        return Math.floorMod(state.until() - DRILL_STOP.ticks - state.started() - DRILL_START.ticks / 2, DRILL_LOOP.ticks);
    }
}
