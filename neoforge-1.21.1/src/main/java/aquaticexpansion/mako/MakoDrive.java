package aquaticexpansion.mako;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;

/** Only key states cross the network. Position, step height and resource costs are server decisions. */
public final class MakoDrive {
    public static final int FORWARD = 1, BACK = 2, LEFT = 4, RIGHT = 8, LIFT = 16, PANEL = 32;
    public static final int LIGHTS_ON = 33, LIGHTS_OFF = 34;
    public static final double LAND = 4.317 * 1.2 / 20, SEABED = LAND * 0.8, RISE = 0.06, SINK = 0.15;
    public static final int WALKING = 1, WET = 2, RISING = 4, SINKING = 8, STEP = 16, TURN = 32;
    // Reuse the motion word. Client interpolation alone cannot distinguish a planted foot from a glide.
    public static final int GROUNDED_STRIDE = 64;

    // Bit 7 selects boosted movement packets. 32..34 and 64..80 remain panel/light/arm commands.
    public static final int BOOST = 128;
    public static final int SPRINT = 128, SWIM = 256, LAUNCH = 512, AIRBORNE = 1024, LANDING = 2048;
    // WET selects the submerged animation family. LAVA selects the medium, never the breathing rule.
    public static final int LAVA = 4096;
    public static final double LAVA_SCALE = .3;
    public static final int TURBINE = SPRINT | SWIM | LAUNCH;
    public static final double RUN_SPEED = LAND * 1.5, SWIM_SPEED = .4, JUMP_SPEED = .685;
    public static final int SPRINT_FIFTHS = 2, WATER_THRUST_FIFTHS = 3, LAVA_THRUST_FIFTHS = 5, JUMP_FUEL = 5;
    private static final double WATERLINE = MakoEntity.EYES - .3;
    private boolean jumpPressed, held, inAir, swimCollision;
    private int coast;

    boolean allowStep() { return !swimCollision; }
    private int burst, landing;


    private int keys, lease, stepping, lastPanel = -20;
    private Vec3 velocity = Vec3.ZERO;

    void clear() {
        keys = lease = burst = 0;
        held = jumpPressed = false;
        coast = 0;
        velocity = new Vec3(0, velocity.y, 0);
    }

    void leaveLava() {
        coast = stepping = burst = 0;
        jumpPressed = false;
        velocity = Vec3.ZERO;
    }

    void receive(MakoEntity chassis, Player pilot, int input) {
        if (input < 0 || (input > LIGHTS_OFF && (input & ~31) != BOOST) || pilot != chassis.pilot() || !pilot.isAlive()
                || pilot.containerMenu != pilot.inventoryMenu || !chassis.isAlive()) return;
        // Explicit requests are idempotent and never renew or cancel a movement command.
        if (input == LIGHTS_ON || input == LIGHTS_OFF) {
            chassis.setSearchlights(input == LIGHTS_ON);
        } else if (input == PANEL) {
            if (chassis.tickCount - lastPanel < 5) return;
            lastPanel = chassis.tickCount;
            clear();
            pilot.openMenu(chassis);
        } else {
            boolean lift = (input & LIFT) != 0;
            jumpPressed |= lift && !held;
            held = lift;
            keys = input;
            lease = 12;
        }
    }

    static boolean waterAt(MakoEntity chassis, double height) {
        return immersed(chassis, height, FluidTags.WATER);
    }

    private static boolean immersed(MakoEntity chassis, double height, TagKey<Fluid> medium) {
        var level = chassis.level();
        double y = chassis.getY() + height;
        var pos = BlockPos.containing(chassis.getX(), y, chassis.getZ());
        var fluid = level.getFluidState(pos);
        return fluid.is(medium) && pos.getY() + fluid.getHeight(level, pos) > y;
    }

    private static TagKey<Fluid> mediumAtFeet(MakoEntity chassis) {
        if (waterAt(chassis, .05)) return FluidTags.WATER;
        if (chassis.fireproof() && immersed(chassis, .05, FluidTags.LAVA)) return FluidTags.LAVA;
        return null;
    }

    private static double limitRise(MakoEntity chassis, TagKey<Fluid> medium, double rise) {
        if (immersed(chassis, WATERLINE + rise, medium)) return rise;
        double y = chassis.getY() + WATERLINE;
        BlockPos pos = BlockPos.containing(chassis.getX(), y, chassis.getZ());
        var fluid = chassis.level().getFluidState(pos);
        return fluid.is(medium) ? Mth.clamp(pos.getY() + fluid.getHeight(chassis.level(), pos)
                - y - .001, 0, rise) : 0;
    }

    private int axis(int positive, int negative) {
        return ((keys & positive) == 0 ? 0 : 1) - ((keys & negative) == 0 ? 0 : 1);
    }

    private Vec3 swimTarget(Player pilot, int forward, int left, boolean up, double speed) {
        float yaw = -pilot.getYRot() * Mth.DEG_TO_RAD;
        Vec3 wish = pilot.getLookAngle().scale(forward)
                .add(new Vec3(left, up ? 1 : 0, 0).yRot(yaw));
        return wish.lengthSqr() < 1.0e-6 ? Vec3.ZERO : wish.normalize().scale(speed);
    }

    int move(ServerLevel level, MakoEntity chassis, Player pilot) {
        MakoBay bay = chassis.bay();
        boolean occupied = pilot != null && pilot.isAlive() && !pilot.isSpectator()
                && pilot.containerMenu == pilot.inventoryMenu;
        if (!occupied || lease <= 0) keys = 0;
        else lease--;
        var medium = mediumAtFeet(chassis);
        boolean wet = medium != null;
        boolean lava = medium == FluidTags.LAVA;
        double scale = lava ? LAVA_SCALE : 1;
        double swimSpeed = SWIM_SPEED * scale;
        boolean ground = chassis.onGround();
        boolean enabled = occupied && bay.canWalk();
        int state = 0;
        float yaw = chassis.getYRot();
        if (occupied) {
            float next = Mth.approachDegrees(yaw, pilot.getYRot(), 8);
            if (Math.abs(next - yaw) > .1) state |= TURN;
            chassis.setYRot(next);
        }
        int forward = axis(FORWARD, BACK), left = axis(LEFT, RIGHT);
        boolean up = (keys & LIFT) != 0;
        boolean powered = enabled && (forward != 0 || left != 0) && (wet || ground);
        var jet = enabled && bay.recoveryTicks() == 0 ? bay.turbine(chassis) : null;
        boolean boost = jet != null && (keys & BOOST) != 0;
        boolean jump = jumpPressed && up && jet != null && ground && !wet
                && !level.noCollision(chassis, chassis.getBoundingBox().move(0, -.04, 0))
                && bay.fuel() >= JUMP_FUEL;
        jumpPressed = false; // discard airborne presses rather than buffering them through landing
        boolean sprint = boost && powered && !wet && !jump && bay.canDrive(SPRINT_FIFTHS);
        int swimFifths = boost ? jet.fuelFifthsPerTick(bay.getItem(MakoBay.THRUSTER), lava) : 0;
        boolean swim = boost && wet && immersed(chassis, 1.6, medium) && (powered || up)
                && swimFifths > 0 && bay.canDrive(swimFifths);
        Vec3 thrust = swim ? swimTarget(pilot, forward, left, up, swimSpeed) : Vec3.ZERO;
        swim &= thrust.lengthSqr() > 0;
        if (swim) coast = 5;
        else if (!wet || jet == null) coast = 0;
        else if (coast > 0) coast--;
        boolean lifting = !swim && enabled && wet && up && immersed(chassis, WATERLINE, medium) && bay.canLift(powered);
        boolean gliding = !wet && !ground && inAir;
        Vec3 target = powered ? new Vec3(left, 0, forward).normalize().yRot(-chassis.getYRot() * Mth.DEG_TO_RAD)
                .scale(wet ? SEABED * scale : sprint ? RUN_SPEED : LAND) : Vec3.ZERO;
        Vec3 planar = new Vec3(velocity.x, 0, velocity.z);
        if (gliding) planar = planar.scale(.96);
        else if (!enabled) planar = Vec3.ZERO;
        else planar = planar.lerp(target, powered ? .32 : coast > 0 ? .3 : .52);
        // Do not carry land or water speed through a lava boundary, even for one acceleration tick.
        if (lava && !swim && planar.lengthSqr() > SEABED * scale * SEABED * scale)
            planar = planar.normalize().scale(SEABED * scale);
        if (planar.lengthSqr() < 1.0e-6) planar = Vec3.ZERO;
        // Dry ballistic motion is only initiated by a grounded jump. Never carry a jet out of water.
        double y = jump ? JUMP_SPEED : lifting ? RISE * scale
                : wet ? Math.max(-SINK * scale, Math.min(0, velocity.y) - .03 * scale)
                : Math.max(-3.92, ((inAir && !ground ? velocity.y : 0) - .08) * .98);
        Vec3 desired = new Vec3(planar.x, y, planar.z);
        if (!swim && coast > 0 && !lifting && velocity.y > 0 && immersed(chassis, WATERLINE + .2, medium)) {
            desired = new Vec3(planar.x, Math.min(.17 * scale, velocity.y * .5 - .03 * scale), planar.z);
        }
        if (swim) {
            desired = velocity.lerp(thrust, .38);
            if (desired.lengthSqr() > swimSpeed * swimSpeed) desired = desired.normalize().scale(swimSpeed);
        }
        if ((swim || lava) && desired.y > 0)
            desired = new Vec3(desired.x, limitRise(chassis, medium, desired.y), desired.z);
        if (wet) chassis.fallDistance = 0;
        Vec3 before = chassis.position();
        chassis.setDeltaMovement(desired);
        // A 1.5-block automatic step is a walking aid. A swimming vehicle must collide at its speed limit.
        swimCollision = swim;
        try {
            chassis.move(MoverType.SELF, desired);
        } finally {
            swimCollision = false;
        }
        if (chassis.isRemoved()) return 0;
        Vec3 delta = chassis.position().subtract(before);
        var after = delta.lengthSqr() > 1.0e-9 ? mediumAtFeet(chassis) : medium;
        if (after != null) state |= WET;
        if (after == FluidTags.LAVA) state |= LAVA;
        boolean moved = delta.horizontalDistanceSqr() > 1.0e-9;
        boolean rising = lifting && delta.y > .0001;
        boolean jumped = jump && delta.y > .0001;
        if (jumped) {
            bay.pay(level, JUMP_FUEL);
            burst = MakoMotion.TAKEOFF;
        } else if (swim) {
            if (delta.lengthSqr() > 1.0e-9) {
                bay.drive(level, swimFifths, false);
                if (after == medium && immersed(chassis, 1.6, medium)) state |= SWIM;
            }
        } else {
            boolean walk = powered && moved;
            bay.drive(level, walk ? (sprint ? SPRINT_FIFTHS : 1) : 0, rising);
            if (walk && sprint && chassis.onGround() && after == null) state |= SPRINT;
        }
        wet = after != null;
        if (moved) state |= WALKING;
        if (rising || swim && delta.y > .001) state |= RISING;
        if (wet && delta.y < -.001) state |= SINKING;
        if (!wet && !chassis.onGround()) {
            state |= AIRBORNE;
            landing = 0;
            if (burst > 0 && jet != null) { state |= LAUNCH; burst--; }
        } else {
            if (inAir && !wet) landing = MakoMotion.TOUCHDOWN;
            burst = 0;
        }
        if (jet == null) burst = 0;
        inAir = (state & AIRBORNE) != 0;
        if (landing > 0 && !wet) { state |= LANDING; landing--; }
        else landing = 0;
        if (!swim && powered && chassis.onGround() && (state & (WALKING | RISING | SINKING)) == WALKING)
            state |= GROUNDED_STRIDE;
        if (!swim && !jumped && ground && delta.y > .15) stepping = 9;
        if (inAir || swim) stepping = 0;
        if (stepping > 0) { state |= STEP; stepping--; }
        velocity = new Vec3(delta.x, chassis.verticalCollision ? 0 : desired.y, delta.z);
        if (after != medium && (lava || after == FluidTags.LAVA)) leaveLava();
        chassis.setDeltaMovement(velocity);
        return bay.canWalk() ? state : state & ~TURBINE;
    }
}
