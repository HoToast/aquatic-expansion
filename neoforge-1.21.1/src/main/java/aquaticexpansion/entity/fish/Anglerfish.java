package aquaticexpansion.entity.fish;

import aquaticexpansion.config.ReefFishConfig;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.worldgen.PelagicBiomes;
import java.util.Comparator;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;

public final class Anglerfish extends AbstractBucketableMarineFish {
    public static final String ID = "anglerfish";
    public static final float WIDTH = 0.875F;
    public static final float HEIGHT = 0.75F;

    private static final double TEST_MAX_HEALTH = 8.0;
    private static final double BASE_SPEED = 0.25;
    private static final double CRUISE_SPEED = 1.0;
    private static final double FLEE_SPEED_RATIO = 1.25;
    private static final int TEST_FLEE_TICKS = 100;
    private static final int TEST_SWIM_INTERVAL = 35;
    private static final float BITE_DAMAGE = 8.0F;
    private static final double AMBUSH_RANGE = 10.0;
    private static final double LAUNCH_RANGE = 3.0;
    private static final double BITE_REACH = 0.85;
    private static final int SEARCH_INTERVAL = 10;
    private static final int KILL_COOLDOWN = 30 * 20;
    private static final int MAX_WAIT_TICKS = 180;
    private static final int BITE_TICK = 5;
    private static final int RECOVERY_TICKS = 7;
    private static final Motion[] MOTIONS = Motion.values();
    private static final EntityDataAccessor<Byte> MOTION =
            SynchedEntityData.defineId(Anglerfish.class, EntityDataSerializers.BYTE);

    @Nullable
    private WaterFleeGoal.Threat threat;
    @Nullable
    private Motion huntMotion;
    private long huntPausedUntil;
    private boolean fleeing;
    private int clientMotionStartedAt;

    public Anglerfish(EntityType<? extends Anglerfish> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, TEST_MAX_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, BASE_SPEED)
                .add(Attributes.ATTACK_DAMAGE, BITE_DAMAGE);
    }

    public static boolean checkSpawnRules(EntityType<Anglerfish> type, LevelAccessor level,
                                          MobSpawnType reason, BlockPos pos, RandomSource random) {
        return ((reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION)
                || isMidnight(level, pos))
                && level.getFluidState(pos).is(FluidTags.WATER)
                && level.getFluidState(pos.above()).is(FluidTags.WATER)
                && level.getFluidState(pos.below()).is(FluidTags.WATER);
    }

    private static boolean isMidnight(LevelAccessor level, BlockPos pos) {
        return pos.getY() < 0 && level.getBiome(pos).is(PelagicBiomes.MIDNIGHT_ZONE);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new WaterFleeGoal(this, CRUISE_SPEED, FLEE_SPEED_RATIO,
                this::activeThreat, active -> fleeing = active));
        goalSelector.addGoal(1, new AmbushGoal());
        goalSelector.addGoal(2, new RandomSwimmingGoal(this, CRUISE_SPEED, TEST_SWIM_INTERVAL) {
            @Override
            protected Vec3 getPosition() {
                Vec3 point = super.getPosition();
                return point != null && isMidnight(level(), blockPosition())
                        && !isMidnight(level(), BlockPos.containing(point)) ? null : point;
            }
        });
    }

    @Nullable
    private WaterFleeGoal.Threat activeThreat() {
        if (threat != null && level().getGameTime() >= threat.expiresAt()) {
            threat = null;
        }
        return threat;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!super.hurt(source, amount)) {
            return false;
        }
        if (!level().isClientSide) {
            huntPausedUntil = level().getGameTime() + 20;
        }
        Entity attacker = source.getEntity() != null ? source.getEntity() : source.getDirectEntity();
        if (!level().isClientSide && isAlive() && attacker != null && attacker != this) {
            Vec3 danger = source.getSourcePosition();
            if (danger == null || danger.distanceToSqr(position()) < 1.0E-6) {
                danger = attacker.position();
            }
            if (danger.distanceToSqr(position()) < 1.0E-6) {
                danger = position().subtract(getLookAngle());
            }
            threat = new WaterFleeGoal.Threat(danger, level().getGameTime() + TEST_FLEE_TICKS);
        }
        return true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MOTION, (byte) Motion.IDLE.ordinal());
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide) {
            Motion motion = Motion.IDLE;
            if (isAlive() && isInWater() && !isNoAi()) {
                if (fleeing && activeThreat() != null) {
                    motion = Motion.FLEE;
                } else if (huntMotion != null) {
                    motion = huntMotion;
                } else if (!getNavigation().isDone()) {
                    motion = Motion.SWIM;
                }
            }
            entityData.set(MOTION, (byte) motion.ordinal());
        }
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MOTION.equals(key) && level().isClientSide) {
            clientMotionStartedAt = tickCount;
        }
    }

    public Motion motion() {
        return MOTIONS[entityData.get(MOTION)];
    }

    public float motionTicks(float ageInTicks) {
        return Math.max(0.0F, ageInTicks - clientMotionStartedAt);
    }

    @Override
    public ItemStack getBucketItemStack() {
        return new ItemStack(ModItems.ANGLERFISH_BUCKET.get());
    }

    public enum Motion {
        IDLE, SWIM, FLEE, AMBUSH, SWALLOW, RECOVER
    }

    private final class AmbushGoal extends Goal {
        @Nullable
        private FlashlightFish prey;
        private Vec3 anchor = Vec3.ZERO;
        private Vec3 heading = Vec3.ZERO;
        private double remainingLunge;
        private double lungeSpeed;
        private int lungeTicks;
        private long nextSearchAt;
        private long attackReadyAt;
        private long stateStartedAt;
        private boolean attemptedBite;

        private AmbushGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            long now = level().getGameTime();
            if (now < nextSearchAt || now < attackReadyAt || !canHunt(now)) {
                return false;
            }
            nextSearchAt = now + SEARCH_INTERVAL;
            prey = level().getEntitiesOfClass(FlashlightFish.class, getBoundingBox().inflate(AMBUSH_RANGE),
                            fish -> eligible(fish, AMBUSH_RANGE) && getSensing().hasLineOfSight(fish))
                    .stream().min(Comparator.comparingDouble(Anglerfish.this::distanceToSqr)).orElse(null);
            return prey != null;
        }

        @Override
        public boolean canContinueToUse() {
            long now = level().getGameTime();
            if (!canHunt(now)) {
                return false;
            }
            return switch (huntMotion) {
                case AMBUSH -> now - stateStartedAt < MAX_WAIT_TICKS && eligible(prey, AMBUSH_RANGE)
                        && getSensing().hasLineOfSight(prey);
                case SWALLOW -> true;
                case RECOVER -> now - stateStartedAt < RECOVERY_TICKS;
                default -> false;
            };
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            getNavigation().stop();
            anchor = position();
            huntMotion = Motion.AMBUSH;
            stateStartedAt = level().getGameTime();
        }

        @Override
        public void tick() {
            long now = level().getGameTime();
            if (!canHunt(now)) {
                return;
            }
            if (huntMotion == Motion.AMBUSH) {
                Vec3 aim = prey.getBoundingBox().getCenter().subtract(getBoundingBox().getCenter());
                turnTowards(aim, 8.0F);
                if (eligible(prey, LAUNCH_RANGE) && getSensing().hasLineOfSight(prey)) {
                    launch(now, aim);
                } else {
                    hover();
                }
            }
            if (huntMotion == Motion.SWALLOW) {
                lunge(now);
            } else if (huntMotion == Motion.RECOVER) {
                hover();
            }
        }

        @Override
        public void stop() {
            if (huntMotion == Motion.SWALLOW && activeThreat() == null) {
                setDeltaMovement(getDeltaMovement().scale(0.25));
            }
            getNavigation().stop();
            nextSearchAt = level().getGameTime() + SEARCH_INTERVAL;
            prey = null;
            huntMotion = null;
        }

        private boolean canHunt(long now) {
            return now >= huntPausedUntil && isInWater() && isMidnight(level(), blockPosition())
                    && activeThreat() == null;
        }

        private boolean eligible(@Nullable FlashlightFish fish, double range) {
            return fish != null && fish.level() == level() && fish.isAlive() && fish.isInWater() && canAttack(fish)
                    && isMidnight(level(), fish.blockPosition())
                    && fish.getBoundingBox().distanceToSqr(getBoundingBox().getCenter()) <= range * range;
        }

        private void turnTowards(Vec3 direction, float turnRate) {
            if (direction.horizontalDistanceSqr() > 1.0E-5) {
                float yaw = (float) (Mth.atan2(-direction.x, direction.z) * Mth.RAD_TO_DEG);
                float facing = Mth.approachDegrees(getYRot(), yaw, turnRate);
                setYRot(facing);
                setYHeadRot(facing);
                yBodyRot = facing;
            }
        }

        private void hover() {
            if (position().distanceToSqr(anchor) > 1.44) {
                anchor = position();
            }
            setDeltaMovement(getDeltaMovement().scale(0.55).add(anchor.subtract(position()).scale(0.10)));
        }

        private void launch(long now, Vec3 aim) {
            heading = aim.normalize();
            remainingLunge = Math.min(LAUNCH_RANGE, Math.max(0, aim.length() - BITE_REACH * 0.7));
            lungeSpeed = ReefFishConfig.ANGLERFISH_LUNGE_SPEED.get();
            lungeTicks = ReefFishConfig.ANGLERFISH_LUNGE_TICKS.get();
            attackReadyAt = now + lungeTicks + ReefFishConfig.ANGLERFISH_COOLDOWN_TICKS.get();
            attemptedBite = false;
            stateStartedAt = now;
            huntMotion = Motion.SWALLOW;
            turnTowards(heading, 180.0F);
        }

        private void lunge(long now) {
            long elapsed = now - stateStartedAt;
            if (elapsed >= lungeTicks) {
                huntMotion = Motion.RECOVER;
                stateStartedAt = now;
                anchor = position();
                return;
            }
            if (elapsed < BITE_TICK && remainingLunge > 0 && eligible(prey, AMBUSH_RANGE)
                    && getSensing().hasLineOfSight(prey)) {
                double step = Math.min(lungeSpeed, remainingLunge);
                Vec3 push = heading.scale(step);
                BlockPos next = BlockPos.containing(position().add(push));
                if (isMidnight(level(), next) && level().getFluidState(next).is(FluidTags.WATER)
                        && level().noCollision(Anglerfish.this, getBoundingBox().move(push))) {
                    setDeltaMovement(push);
                    remainingLunge -= step;
                    return;
                }
            }
            remainingLunge = 0;
            setDeltaMovement(getDeltaMovement().scale(0.25));
            if (elapsed >= BITE_TICK && !attemptedBite) {
                attemptedBite = true;
                if (eligible(prey, BITE_REACH) && getSensing().hasLineOfSight(prey)) {
                    if (doHurtTarget(prey) && prey.isDeadOrDying()) {
                        attackReadyAt = now + KILL_COOLDOWN;
                    }
                }
            }
        }
    }
}
