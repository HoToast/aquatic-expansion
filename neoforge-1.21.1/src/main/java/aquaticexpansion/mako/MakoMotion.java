package aquaticexpansion.mako;

import net.minecraft.util.Mth;

/** Local animation clock. Movement authority stays with MakoDrive, including on a dedicated server. */
public final class MakoMotion {
    public static final int WALK = 38, SEABED = 56, RUN = 28, TAKEOFF = 4, TOUCHDOWN = 6, TRANSITION = 8;
    private float cycle, last, weight, previousWeight, run, previousRun, water, previousWater;
    private float fore = 1, side, climb, bank, previousClimb, previousBank;
    private int flags, age, swim = TRANSITION;
    private float swimmingTime, swimRate = 1;
    private boolean exiting;

    void advance(MakoEntity m) {
        int next = m.motion();
        int mask = MakoDrive.LAUNCH | MakoDrive.AIRBORNE | MakoDrive.LANDING;
        age = (flags & mask) == (next & mask) ? Math.min(80, age + 1) : 0;
        boolean active = (next & MakoDrive.SWIM) != 0;
        if (active != ((flags & MakoDrive.SWIM) != 0)) {
            exiting = !active;
            swim = Math.max(0, TRANSITION - swim);
        } else swim = Math.min(TRANSITION, swim + 1);
        // The startup clip keeps its timing. Slow the loop only, preserving phase at the boundary.
        swimRate = (next & MakoDrive.LAVA) != 0 && swim >= TRANSITION ? (float)MakoDrive.LAVA_SCALE : 1;
        swimmingTime = active ? (swimmingTime + swimRate) % 240 : 0;
        flags = next;
        boolean wet = (flags & MakoDrive.WET) != 0;
        boolean running = (flags & MakoDrive.SPRINT) != 0;
        boolean walking = (flags & MakoDrive.GROUNDED_STRIDE) != 0;
        double x = m.getX() - m.xo, z = m.getZ() - m.zo;
        double distance = Math.sqrt(x * x + z * z);
        float yaw = m.getYRot() * Mth.DEG_TO_RAD;
        previousWeight = weight;
        previousRun = run;
        previousWater = water;
        previousClimb = climb;
        previousBank = bank;
        weight = Mth.approach(weight, walking ? 1 : 0, .22F);
        run = Mth.approach(run, running ? 1 : 0, .2F);
        water = Mth.approach(water, wet ? 1 : 0, .2F);
        float lateral = (float)(x * Mth.cos(yaw) + z * Mth.sin(yaw));
        float speed = (float)(MakoDrive.SWIM_SPEED * ((flags & MakoDrive.LAVA) != 0 ? MakoDrive.LAVA_SCALE : 1));
        climb = Mth.lerp(.32F, climb, (float)Mth.clamp((m.getY() - m.yo) / speed, -1, 1));
        bank = Mth.lerp(.32F, bank, Mth.clamp(lateral / speed, -1, 1));
        if (distance > .001 && distance < .7) {
            fore = Mth.lerp(.42F, fore, (float)((z * Mth.cos(yaw) - x * Mth.sin(yaw)) / distance));
            side = Mth.lerp(.42F, side, (float)(lateral / distance));
        }
        if (cycle >= 1) cycle -= 1;
        last = cycle;
        if (walking && distance < .7) {
            double stride = Mth.lerp(water, WALK * MakoDrive.LAND, SEABED * MakoDrive.SEABED);
            cycle += (float)(distance / Mth.lerp(run, stride, RUN * MakoDrive.RUN_SPEED));
        }
    }

    public float phase(float t) { return Mth.lerp(t, last, cycle); }
    public float weight(float t) { return Mth.lerp(t, previousWeight, weight); }
    public float run(float t) { return Mth.lerp(t, previousRun, run); }
    public float water(float t) { return Mth.lerp(t, previousWater, water); }
    public float climb(float t) { return Mth.lerp(t, previousClimb, climb); }
    public float bank(float t) { return Mth.lerp(t, previousBank, bank); }
    public float fore() { return fore; }
    public float side() { return side; }
    public float age(float t) { return age + t; }
    public boolean exiting() { return exiting && swim < TRANSITION; }
    public float swimTime(float t) { return swim + t; }
    public float loop(float t) { return swimmingTime + t * swimRate; }
    boolean contact() { return (int)(last * 2) != (int)(cycle * 2); }
    boolean left() { return cycle >= 1; }
}
