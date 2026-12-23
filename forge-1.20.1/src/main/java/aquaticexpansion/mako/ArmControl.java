package aquaticexpansion.mako;

import aquaticexpansion.mako.MakoModule.Arm.Context;
import aquaticexpansion.mako.MakoModule.Mount;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import static aquaticexpansion.mako.MakoArmAction.*;

/** Per-chassis input lease and per-socket state. All scheduling runs on the level thread. */
public final class ArmControl {
    public static final int KEYS = 64, PAUSE = 80;
    private final Hand left = new Hand(Mount.LEFT), right = new Hand(Mount.RIGHT);
    private final ArmWork work = new ArmWork();
    private int down, pressed;
    private long expiry;
    private ServerPlayer source;

    private static boolean valid(MakoEntity m, ServerPlayer p) {
        return p != null && m.isAlive() && m.hp() > 0 && m.pilot() == p && p.getVehicle() == m
                && p.isAlive() && !p.isRemoved() && !p.isSpectator() && m.level() == p.level()
                && p.containerMenu == p.inventoryMenu && m.bay().recoveryTicks() == 0;
    }

    void receive(MakoEntity m, Player sender, int code) {
        if (!(sender instanceof ServerPlayer p) || m.pilot() != p || code < KEYS || code > PAUSE) return;
        if (code == PAUSE || !valid(m, p)) { stop(m); return; }
        source = p;
        down = code & 3;
        pressed |= (code >> 2) & 3;
        expiry = m.level().getGameTime() + 10;
    }

    void stop(MakoEntity m) {
        source = null;
        down = pressed = 0;
        left.cancel();
        right.cancel();
        work.clear(m);
    }

    void tick(MakoEntity m) {
        if (source == null) return;
        long now = m.level().getGameTime();
        if (!valid(m, source)) { stop(m); return; }
        if (now >= expiry) down = 0;
        left.tick(m, now, (down & 1) != 0, (pressed & 1) != 0);
        if (valid(m, source)) right.tick(m, now, (down & 2) != 0, (pressed & 2) != 0);
        pressed = 0;
        work.endTick(m, now);
        if (m.bay().fuel() == 0) {
            down = 0;
            left.cancel();
            right.cancel();
            work.clear(m);
        }
        if (!valid(m, source)) stop(m);
        else if (down == 0 && left.job == null && right.job == null) source = null;
    }

    private final class Hand {
        final Mount side;
        Context job;
        long start;

        Hand(Mount side) { this.side = side; }

        void cancel() {
            var old = job;
            job = null;
            // Single inputs commit at once. Only the drill has a sustained operation to end.
            if (old != null && old.component().getItem() instanceof MakoArmItem item
                    && item.operation == DRILL_START) item.release(old);
        }

        void tick(MakoEntity m, long now, boolean held, boolean click) {
            var bay = m.bay();
            var stack = bay.arm(side);
            if (job != null && (job.component() != stack || job.pilot() != source)) {
                cancel();
                down &= side == Mount.LEFT ? ~1 : ~2;
                return;
            }
            if (!(MakoArmItem.installed(side, stack) instanceof MakoArmItem item)) {
                cancel();
                return;
            }
            var action = item.operation;
            boolean drill = action == DRILL_START;
            if (job != null) {
                if (drill) {
                    if (!held || bay.fuel() == 0) cancel();
                } else if (now >= start + action.ticks) {
                    job = null;
                } else if (action == INTERACT && now - start == 3) {
                    ArmCombat.sound(job, SoundEvents.PISTON_CONTRACT, .38F, 1.15F);
                }
            }
            if (job == null) {
                if ((!click && (!held || action == INTERACT)) || bay.fuel() == 0) return;
                if (now < Math.max(bay.ready(side), MakoArmItem.state(stack).ready())) return;
                var c = new Context(m, source, side, stack);
                if (action == FIRE_RECOIL) {
                    if (!SteelHarpoon.fire(c)) return;
                } else if (action == PUNCH || action == SLASH) {
                    if (!bay.spend(m)) return;
                }
                job = c;
                start = now;
                long ready = now + item.cooldownTicks(c);
                bay.ready(side, ready);
                var visual = action.begin(new MakoArmItem.State("", 0, 0, ready, drill), now);
                item.update(c, visual);
                if (drill || action == INTERACT) ArmCombat.sound(c, SoundEvents.PISTON_EXTEND, .48F, drill ? 1.4F : 1.14F);
                // Use the current ray before the pilot moves or changes aim. The clip is follow-through.
                if (action == PUNCH || action == SLASH || action == INTERACT) item.use(c);
            }
            if (drill) item.heldTick(job, (int)(now - start));
        }
    }

    void drill(Context c) {
        var m = c.chassis();
        var bay = m.bay();
        boolean pulse = bay.advanceDrill(c.side());
        if (pulse && !bay.spend(m)) return;
        work.drill(c, ArmAim.trace(c, DRILL_START.range, false, true), pulse, m.level().getGameTime());
    }
}
