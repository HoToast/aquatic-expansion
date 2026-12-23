package aquaticexpansion.client.model;

import aquaticexpansion.mako.MakoEntity;
import aquaticexpansion.mako.MakoDrive;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.Map;
import java.util.WeakHashMap;

/** Client-only, sampled on the entity clock, independent of frame rate and UI preview draws. */
public final class MakoTurbine {
    private static final Map<MakoEntity, Spin> SPINS = new WeakHashMap<>();
    private static final Map<MakoEntity, Integer> LAST = new WeakHashMap<>(), SOUND = new WeakHashMap<>();
    private static final float RAMP = 8, TAU = (float) (2 * Math.PI), RATE = TAU / 12;

    private MakoTurbine() {}

    // Integrate angular velocity. A reversal mid-ramp inherits both speed and phase.
    private record Spin(int tick, float phase, float speed, boolean running) {
        float speed(float dt) {
            return running ? Math.min(1, speed + dt / RAMP) : Math.max(0, speed - dt / RAMP);
        }
        float angle(float dt) {
            float end = speed(dt);
            float ramp = Math.abs(end - speed) * RAMP;
            return (phase + RATE * ((speed + end) * .5F * ramp + (dt - ramp) * end)) % TAU;
        }
    }

    /** Only the server-synchronized propulsion state can engage the rotor. */
    public static void setRunning(MakoEntity chassis, boolean running) {
        var prev = SPINS.get(chassis);
        if (prev == null) {
            if (running) SPINS.put(chassis, new Spin(chassis.tickCount, 0, 0, true));
        } else if (prev.running != running) {
            int dt = Math.max(0, chassis.tickCount - prev.tick);
            SPINS.put(chassis, new Spin(chassis.tickCount, prev.angle(dt), prev.speed(dt), running));
        }
    }

    private static boolean active(MakoEntity m) {
        return !m.installedThruster().isEmpty() && (m.motion() & MakoDrive.TURBINE) != 0;
    }

    static boolean pulse(MakoEntity m) {
        boolean active = active(m);
        setRunning(m, active);
        if (!active || LAST.getOrDefault(m, -1) == m.tickCount) return false;
        boolean start = LAST.getOrDefault(m, -2) < m.tickCount - 1;
        LAST.put(m, m.tickCount);
        boolean wet = (m.motion() & MakoDrive.SWIM) != 0;
        boolean lava = (m.motion() & MakoDrive.LAVA) != 0;
        if (!m.isSilent() && m.tickCount - SOUND.getOrDefault(m, -40) >= (wet ? 16 : 20)) {
            SOUND.put(m, m.tickCount);
            m.level().playLocalSound(m.getX(), m.getY() + 2.6, m.getZ(),
                    lava ? (start ? SoundEvents.PISTON_EXTEND : SoundEvents.LAVA_POP)
                            : wet ? SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT : SoundEvents.PISTON_EXTEND,
                    SoundSource.NEUTRAL, lava ? .31F : wet ? .48F : .24F, lava ? .83F : wet ? 1.19F : .72F, false);
        }
        if (lava) return start || m.tickCount % 3 == 0;
        return wet || start || m.tickCount % 3 == 0;
    }

    static void emit(MakoEntity m, Matrix4f pose, float partial) {
        var outlet = pose.transformPosition(new Vector3f(0, 0, .08F));
        Vec3 p = m.getPosition(partial).add(outlet.x, outlet.y, outlet.z);
        boolean wet = (m.motion() & MakoDrive.SWIM) != 0;
        Vec3 jet = m.position().subtract(m.xo, m.yo, m.zo).normalize().scale(wet ? -.18 : -.045);
        var axis = pose.transformDirection(new Vector3f(0, 0, .065F));
        jet = jet.add(axis.x, axis.y, axis.z);
        if ((m.motion() & MakoDrive.LAVA) != 0) {
            // Only cosmetic exhaust. Unlike a bubble, smoke can also follow the jet above the surface.
            m.level().addParticle(ParticleTypes.SMOKE, p.x, p.y, p.z, jet.x * .5, jet.y * .5 + .03, jet.z * .5);
            if (m.tickCount % 12 == 0)
                m.level().addParticle(ParticleTypes.LAVA, p.x, p.y, p.z, 0, 0, 0);
            return;
        }
        m.level().addParticle(wet ? ParticleTypes.BUBBLE : ParticleTypes.POOF,
                p.x, p.y, p.z, jet.x, jet.y, jet.z);
        if (wet && m.tickCount % 3 == 0)
            m.level().addParticle(ParticleTypes.BUBBLE_COLUMN_UP, p.x, p.y, p.z, jet.x, jet.y, jet.z);
    }

    static float angle(MakoEntity chassis, float partial) {
        setRunning(chassis, active(chassis));
        var spin = SPINS.get(chassis);
        return spin == null ? 0 : spin.angle(chassis.tickCount - spin.tick + partial);
    }
}
