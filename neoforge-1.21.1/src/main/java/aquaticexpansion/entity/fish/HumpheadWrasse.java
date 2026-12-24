package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class HumpheadWrasse extends AbstractMarinePredator {
    public static final String ID = "humphead_wrasse";
    public static final float WIDTH = 1.0F;
    public static final float HEIGHT = 0.75F;
    private static final double MAX_HEALTH = 26.0;
    private static final double SWIM_SPEED = 0.4;
    private static final double CRUISE_SPEED = 1.0;
    private static final double FLEE_SPEED = 1.25;
    private static final double BITE_RANGE = 1.8;
    private static final int FLEE_TICKS = 60;
    private static final int KILL_COOLDOWN = 60 * 20;
    private static final int BITE_WINDUP = 5;
    private static final byte BITE_EVENT = 64;
    private static final byte CANCEL_BITE_EVENT = 65;
    private static final TagKey<EntityType<?>> PREY = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, ID + "_prey"));
    private static final HuntSettings HUNT = new HuntSettings(PREY, 12.0, 100, 1.0F,
            CRUISE_SPEED, BITE_RANGE, 200, 100, 160, 18.0);

    @Nullable private WaterFleeGoal.Threat threat;
    @Nullable private LivingEntity biteTarget;
    private long biteAt;
    private int clientBiteStartedAt = Integer.MIN_VALUE;

    public HumpheadWrasse(EntityType<? extends HumpheadWrasse> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, MAX_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, SWIM_SPEED)
                .add(Attributes.FOLLOW_RANGE, HUNT.chaseRange() + SWIM_PATH_PADDING);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new WaterFleeGoal(this, CRUISE_SPEED, FLEE_SPEED,
                () -> threat != null && level().getGameTime() < threat.expiresAt() ? threat : null,
                fleeing -> setMotion(fleeing ? Motion.FLEE : Motion.SWIM)));
        addPredationGoal(1, HUNT);
        goalSelector.addGoal(2, new RandomSwimmingGoal(this, CRUISE_SPEED, 24) {
            @Override
            protected Vec3 getPosition() {
                Vec3 candidate = super.getPosition();
                return candidate != null && level().getFluidState(BlockPos.containing(candidate).above(2))
                        .is(FluidTags.WATER) ? candidate : null;
            }
        });
    }

    @Override
    protected boolean isAllowedPrey(LivingEntity prey) {
        return prey instanceof SeaUrchin || prey instanceof BurrowingCrab;
    }

    boolean isHunting(LivingEntity urchin) {
        return motion() == Motion.PREDATE && getTarget() == urchin && isInWater() && urchin.isInWater();
    }

    @Override
    protected int predationKillCooldownTicks() {
        return KILL_COOLDOWN;
    }

    @Override
    protected boolean tryBite(Entity target) {
        if (!(target instanceof LivingEntity urchin) || !isHunting(urchin)) {
            return false;
        }
        long now = level().getGameTime();
        if (biteTarget != urchin) {
            biteTarget = urchin;
            biteAt = now + BITE_WINDUP;
            getNavigation().stop();
            Vec3 direction = urchin.position().subtract(position());
            if (direction.horizontalDistanceSqr() > 1.0E-6) {
                float yaw = (float) (Mth.atan2(direction.z, direction.x) * Mth.RAD_TO_DEG) - 90.0F;
                setYRot(yaw);
                setYHeadRot(yaw);
                setYBodyRot(yaw);
            }
            level().broadcastEntityEvent(this, BITE_EVENT);
            return false;
        }
        if (now < biteAt) {
            return false;
        }
        biteTarget = null;
        // Use the regular mob attack so the sea urchin's death and loot events still run.
        float damage = urchin instanceof SeaUrchin ? urchin.getMaxHealth() + urchin.getAbsorptionAmount() : 2.0F;
        boolean landed = urchin.hurt(damageSources().mobAttack(this), damage);
        if (landed) {
            setLastHurtMob(urchin);
        }
        return landed;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (biteTarget != null && (!isHunting(biteTarget) || !biteTarget.isAlive()
                || distanceToSqr(biteTarget) > BITE_RANGE * BITE_RANGE || !getSensing().hasLineOfSight(biteTarget))) {
            cancelBite();
        }
    }

    @Override
    public boolean hurt(DamageSource damage, float amount) {
        boolean hit = super.hurt(damage, amount);
        if (hit && !level().isClientSide && isAlive() && damage.getEntity() instanceof LivingEntity attacker) {
            threat = new WaterFleeGoal.Threat(PredatorAvoidance.damageOrigin(this, damage),
                    level().getGameTime() + FLEE_TICKS);
            setTarget(null);
            getNavigation().stop();
            cancelBite();
        }
        return hit;
    }

    private void cancelBite() {
        if (biteTarget != null) {
            biteTarget = null;
            level().broadcastEntityEvent(this, CANCEL_BITE_EVENT);
        }
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == BITE_EVENT) {
            clientBiteStartedAt = tickCount;
        } else if (event == CANCEL_BITE_EVENT) {
            clientBiteStartedAt = Integer.MIN_VALUE;
        } else {
            super.handleEntityEvent(event);
        }
    }

    public float biteAnimationTicks(float ageInTicks) {
        return ageInTicks - clientBiteStartedAt;
    }
}
