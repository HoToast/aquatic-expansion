package aquaticexpansion.mako;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.mako.MakoModule.Arm.Context;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.*;

final class ArmCombat {
    static final ResourceKey<DamageType> DRILL = key("mako_drill"), STEEL = key("steel_harpoon");
    private static final ThreadLocal<LivingEntity> IMPULSE = new ThreadLocal<>();

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, name));
    }

    static boolean handlesImpulse(LivingEntity entity) { return IMPULSE.get() == entity; }

    static boolean eligible(ServerPlayer pilot, LivingEntity victim) {
        if (!victim.isAlive() || victim == pilot || victim.isSpectator() || !victim.isAttackable()) return false;
        if (victim instanceof Player other) return pilot.serverLevel().getServer().isPvpAllowed() && pilot.canHarmPlayer(other);
        var team = pilot.getTeam();
        return team == null || team.isAllowFriendlyFire() || !pilot.isAlliedTo(victim);
    }

    static boolean hit(ServerPlayer pilot, Entity direct, LivingEntity target, ResourceKey<DamageType> type,
                       float hp, double push) {
        if (!eligible(pilot, target)) return false;
        var level = pilot.serverLevel();
        var source = type == null ? pilot.damageSources().playerAttack(pilot) :
                new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type), direct, pilot);
        // A bypass damage type must also leave the ordinary weapon damage threshold intact.
        var history = (aquaticexpansion.mixin.MakoHurtAccess)target;
        int ordinaryTime = target.invulnerableTime;
        float ordinaryHit = history.aquaticExpansion$previousDamage();
        var previous = IMPULSE.get();
        if (type != STEEL) IMPULSE.set(target);
        try {
            if (!ArmHands.with(pilot, ItemStack.EMPTY, () -> target.hurt(source, hp))) return false;
        } finally {
            if (type == DRILL || type == STEEL) {
                target.invulnerableTime = ordinaryTime;
                history.aquaticExpansion$previousDamage(ordinaryHit);
            }
            if (previous == null) IMPULSE.remove();
            else IMPULSE.set(previous);
        }
        if (push > 0) {
            target.knockback(push, pilot.getX() - target.getX(), pilot.getZ() - target.getZ());
            target.hurtMarked = true;
        }
        return true;
    }

    static void sound(Context ctx, SoundEvent sound, float volume, float pitch) {
        var hull = ctx.chassis();
        hull.level().playSound(null, hull.getX(), hull.getY() + 2.6, hull.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    static void swing(Context c, ArmAim aim, boolean slash) {
        var p = c.pilot();
        sound(c, slash ? SoundEvents.PLAYER_ATTACK_SWEEP : SoundEvents.PLAYER_ATTACK_NODAMAGE, .65F, slash ? 1.15F : 1.04F);
        Vec3 contact = strike(c, aim, slash);
        if (contact == null) return;
        sound(c, SoundEvents.PLAYER_ATTACK_STRONG, .75F, .76F);
        if (slash) {
            // One vanilla arc per successful swing, just in front of the struck surface.
            Vec3 towardEye = aim.eye().subtract(contact);
            Vec3 arc = contact.add(towardEye.normalize().scale(Math.min(.35, towardEye.length() * .18)));
            p.serverLevel().sendParticles(ParticleTypes.SWEEP_ATTACK, arc.x, arc.y, arc.z, 1, 0, 0, 0, 0);
        }
    }

    /** Prefer the direct hit, otherwise use the closest successful hit in the sector. */
    static Vec3 strike(Context c, ArmAim aim, boolean slash) {
        var p = c.pilot();
        LivingEntity primary = aim.hit() instanceof EntityHitResult e && e.getEntity() instanceof LivingEntity l
                && aim.direct() ? l : null;
        boolean direct = primary != null && hit(p, p, primary, null, slash ? 12 : 5, slash ? 2 : 1.5);
        Vec3 contact = direct ? aim.hit().getLocation() : null;
        if (slash) {
            var area = new AABB(aim.origin(), aim.origin()).inflate(aim.range());
            for (var victim : p.serverLevel().getEntitiesOfClass(LivingEntity.class, area)) {
                if (victim == primary || !ArmAim.valid(c.chassis(), victim)
                        || !aim.withinSweep(victim.getBoundingBox().getCenter())) continue;
                var box = victim.getBoundingBox();
                if (hit(p, p, victim, null, 6, 2) && !direct) {
                    Vec3 center = box.getCenter();
                    Vec3 edge = box.clip(aim.eye(), center).orElse(center);
                    if (contact == null || aim.eye().distanceToSqr(edge) < aim.eye().distanceToSqr(contact)) contact = edge;
                }
            }
        }
        return contact;
    }
}
