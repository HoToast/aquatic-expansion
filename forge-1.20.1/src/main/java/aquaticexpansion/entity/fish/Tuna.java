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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;

public final class Tuna extends AbstractMarinePredator {
    public static final String ID = "tuna";
    public static final float WIDTH = 1.2F;
    public static final float HEIGHT = 0.78F;
    private static final double HEALTH = 24.0;
    private static final double SPEED = 0.9;
    private static final double CRUISE = 1.0;
    private static final double FAST = 1.4;
    private static final double DAMAGE = 6.0;
    private static final double SEARCH_RANGE = 20.0;
    private static final double CHASE_RANGE = 32.0;
    private static final double BITE_REACH = 1.4;
    private static final int BITE_INTERVAL = 20;
    private static final int JAW_CLOSE_TICK = 5;
    private static final int FLEE_TICKS = 100;
    private static final int KILL_COOLDOWN = 1200;
    private static final byte BITE_EVENT = 64;
    private static final TagKey<EntityType<?>> PREY = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "tuna_prey"));
    // Use the sailfish's search cadence and recovery, without its contact damage.
    private static final HuntSettings HUNT = new HuntSettings(PREY, SEARCH_RANGE, 240, 0.20F,
            FAST, BITE_REACH, 160, 900, 1200, CHASE_RANGE);

    @Nullable private WaterFleeGoal.Threat injury;
    private long nextBiteAt;
    private long hitAt = -1;
    private int clientBiteStart = Integer.MIN_VALUE;
    private int turnStart = -21;
    private float turn;
    private float lastBlend;
    private float blend;
    private float swimTicks;

    public Tuna(EntityType<? extends Tuna> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, HEALTH).add(Attributes.MOVEMENT_SPEED, SPEED)
                .add(Attributes.ATTACK_DAMAGE, DAMAGE).add(Attributes.FOLLOW_RANGE, CHASE_RANGE + SWIM_PATH_PADDING);
    }

    public static boolean hasOpenWater(LevelAccessor level, BlockPos pos) {
        if (!WaterColumn.isDeep(level, pos) || !level.getFluidState(pos.above()).is(FluidTags.WATER)
                || !level.getFluidState(pos.below()).is(FluidTags.WATER)) {
            return false;
        }
        // The centered 1.2-wide body overlaps all nine cells. Vanilla also checks entity collisions.
        for (BlockPos cell : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) {
            if (!level.getFluidState(cell).is(FluidTags.WATER)
                    || !level.getBlockState(cell).getCollisionShape(level, cell).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new WaterFleeGoal(this, CRUISE, FAST, this::injuryThreat,
                fleeing -> setMotion(fleeing ? Motion.FLEE : Motion.SWIM)));
        addPredationGoal(2, HUNT);
        addCruiseGoal(3, CRUISE);
    }

    @Nullable
    private WaterFleeGoal.Threat injuryThreat() {
        return injury != null && injury.expiresAt() > level().getGameTime() ? injury : null;
    }

    @Override
    public boolean hurt(DamageSource damage, float amount) {
        boolean hurt = super.hurt(damage, amount);
        if (hurt && !level().isClientSide && isAlive() && damage.getEntity() instanceof LivingEntity) {
            injury = new WaterFleeGoal.Threat(PredatorAvoidance.damageOrigin(this, damage),
                    level().getGameTime() + FLEE_TICKS);
            hitAt = -1;
            setTarget(null);
            getNavigation().stop();
        }
        return hurt;
    }

    @Override
    protected boolean isAllowedPrey(LivingEntity prey) {
        return !(prey instanceof Player) && injuryThreat() == null;
    }

    @Override
    protected int predationCandidateLimit() {
        return 3;
    }

    @Override
    protected int predationBiteLimit() {
        return Integer.MAX_VALUE;
    }

    @Override
    protected int predationKillCooldownTicks() {
        return KILL_COOLDOWN;
    }

    @Override
    protected boolean isWithinPredationBiteRange(LivingEntity target, double reach) {
        return target.getBoundingBox().distanceToSqr(getBoundingBox().getCenter()) <= reach * reach;
    }

    @Override
    protected boolean tryBite(Entity target) {
        // The shared goal calls this only while the same prey remains visible, alive and in reach.
        // Missing the closure tick cancels the hit, even if the prey swims back during cooldown.
        long now = level().getGameTime();
        getNavigation().stop();
        Vec3 delta = target.position().subtract(position());
        if (delta.horizontalDistanceSqr() > 1.0E-6) {
            float yaw = (float) (Mth.atan2(-delta.x, delta.z) * Mth.RAD_TO_DEG);
            setYRot(Mth.approachDegrees(getYRot(), yaw, 20.0F));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
            if (Math.abs(Mth.wrapDegrees(yaw - getYRot())) > 35.0F) {
                return false;
            }
        }
        if (now == hitAt) {
            hitAt = -1;
            return doHurtTarget(target);
        }
        if (now >= nextBiteAt) {
            hitAt = now + JAW_CLOSE_TICK;
            nextBiteAt = now + BITE_INTERVAL;
            level().broadcastEntityEvent(this, BITE_EVENT);
        }
        return false;
    }

    @Override
    protected double strandedHopScale() {
        return 0.5;
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == BITE_EVENT) {
            clientBiteStart = tickCount;
        } else {
            super.handleEntityEvent(event);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            return;
        }
        lastBlend = blend;
        boolean fast = motion() == Motion.PREDATE || motion() == Motion.FLEE;
        blend = Mth.approach(blend, fast ? 1.0F : 0.0F, 0.2F);
        swimTicks = (swimTicks + 1.0F + lastBlend) % 22.0F;
        float yawChange = Mth.wrapDegrees(getYRot() - yRotO);
        if (isInWater() && tickCount - turnStart >= 21 && Math.abs(yawChange) > 1.0F) {
            turnStart = tickCount;
            turn = Mth.clamp(yawChange / 8.0F, -1.0F, 1.0F);
        }
    }

    public float swimBlend(float partialTick) {
        return Mth.lerp(partialTick, lastBlend, blend);
    }

    public float swimPhaseTicks(float partialTick) {
        return swimTicks + partialTick * (1.0F + blend);
    }

    public float turnStrength() {
        return turn;
    }

    public float turnTicks(float ageInTicks) {
        return ageInTicks - turnStart;
    }

    public float biteTicks(float ageInTicks) {
        return ageInTicks - clientBiteStart;
    }
}
