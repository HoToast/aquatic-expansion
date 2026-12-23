package aquaticexpansion.mako;

import aquaticexpansion.effect.OceanPressure;
import java.util.WeakHashMap;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.player.Player;

/** Classify damage before the passenger's armor, effects and enchantments modify it. */
public final class HullDamage {
    private enum Target { PILOT, HULL, BLOCKED }
    private record Blast(long tick, DamageSource source) {}
    // The blast may enumerate a former pilot after the vehicle has already broken apart.
    private static final WeakHashMap<Player, Blast> SHIELDED = new WeakHashMap<>();
    private Blast blast;
    private int lastFire = -20;

    void resetHeat() { lastFire = -20; }

    private static Target target(DamageSource source) {
        if (source.is(DamageTypes.DROWN) || source.is(DamageTypes.SONIC_BOOM)
                || source.is(DamageTypes.WITHER) || source.is(DamageTypes.STARVE)
                || source.is(DamageTypes.FELL_OUT_OF_WORLD) || source.is(DamageTypes.GENERIC_KILL)) return Target.PILOT;
        if (source.is(OceanPressure.DAMAGE_TYPE)) return Target.BLOCKED;
        if (source.getEntity() instanceof Guardian) return Target.HULL;
        if (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC)
                || source.is(DamageTypes.DRAGON_BREATH)) return Target.BLOCKED;
        return Target.HULL;
    }

    public static boolean redirect(Player player, DamageSource source, float amount) {
        if (!player.level().isClientSide && source.is(DamageTypeTags.IS_EXPLOSION)) {
            Blast previous = SHIELDED.get(player);
            if (previous != null && previous.tick == player.level().getGameTime() && previous.source == source) return true;
        }
        if (!(player.getVehicle() instanceof MakoEntity chassis)) return false;
        if (source.is(DamageTypes.MAGIC) && source.getEntity() == null && player.hasEffect(MobEffects.POISON)) return false;
        Target target = target(source);
        if (target == Target.HULL && !player.level().isClientSide) chassis.hurt(source, amount);
        return target != Target.PILOT;
    }

    float apply(MakoEntity chassis, DamageSource source, float amount) {
        if (!(amount > 0) || source.is(DamageTypes.PLAYER_ATTACK) && source.getEntity() == chassis.pilot()) return 0;
        if (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)) return MakoEntity.MAX_HP;
        if (target(source) != Target.HULL) return 0;
        if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            long tick = chassis.level().getGameTime();
            if (blast != null && blast.tick == tick && blast.source == source) return 0;
            blast = new Blast(tick, source);
            if (chassis.pilot() != null) SHIELDED.put(chassis.pilot(), blast);
        }
        // Fireballs also have the fire tag. Retain their impact and only suppress ignition.
        if (source.is(DamageTypeTags.IS_FIRE) && !source.is(DamageTypeTags.IS_PROJECTILE)
                && !source.is(DamageTypeTags.IS_EXPLOSION)) {
            if (chassis.fireproof() || chassis.tickCount - lastFire < 10) return 0;
            lastFire = chassis.tickCount;
        }
        if (source.is(DamageTypeTags.BYPASSES_ARMOR)) return amount;
        // 1.21 CombatRules requires a LivingEntity. Use its calculation and weapon hook on the hull.
        float armor = chassis.armor();
        float divisor = 2 + chassis.toughness() / 4;
        float reduction = Mth.clamp(armor - amount / divisor, armor * .2F, 20) / 25;
        var weapon = source.getWeaponItem();
        if (weapon != null && chassis.level() instanceof net.minecraft.server.level.ServerLevel level) {
            reduction = Mth.clamp(EnchantmentHelper.modifyArmorEffectiveness(level, weapon, chassis, source, reduction), 0, 1);
        }
        return amount * (1 - reduction);
    }
}
