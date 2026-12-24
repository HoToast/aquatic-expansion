package aquaticexpansion.entity.fish;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.world.item.enchantment.EnchantmentHelper;

import aquaticexpansion.registry.ModItems;
import aquaticexpansion.worldgen.PelagicBiomes;
import java.util.Comparator;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Coelacanth extends AbstractBucketableMarineFish {
    public static final String ID = "coelacanth";
    public static final float WIDTH = 0.85F;
    public static final float HEIGHT = 0.70F;
    private static final double BASE_SPEED = 0.30;
    private static final double CRUISE_SPEED = 1.0;
    private static final double CHASE_SPEED = 1.6;
    private static final double FLEE_SPEED = 1.6;
    private static final int FLEE_TICKS = 100;
    private static final double SEARCH_RANGE = 8.0;
    private static final double BITE_REACH = 1.0;
    private static final int BITE_COOLDOWN = 30;
    private static final int BITE_HIT_TICK = 7;
    private static final int BITE_TICKS = 14;
    private static final int SEARCH_INTERVAL = 20;
    private static final int KILL_COOLDOWN = 40 * 20;
    private static final int PATH_INTERVAL = 12;
    private static final int MAX_HUNT_TICKS = 120;
    private static final double MAX_HUNT_RISE = 6.0;
    private static final double MAX_HUNT_DISTANCE = 12.0;
    private static final Motion[] MOTIONS = Motion.values();
    private static final EntityDataAccessor<Byte> MOTION =
            SynchedEntityData.defineId(Coelacanth.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> MOTION_START =
            SynchedEntityData.defineId(Coelacanth.class, EntityDataSerializers.INT);

    @Nullable private WaterFleeGoal.Threat threat;
    @Nullable private Motion huntMotion;
    private long nextBiteAt;
    private Motion clientMotion = Motion.IDLE;
    private int clientFleeStartedAt;
    private int clientFleeEndedAt = -100;

    public Coelacanth(EntityType<? extends Coelacanth> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 14.0)
                .add(Attributes.MOVEMENT_SPEED, BASE_SPEED).add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.FOLLOW_RANGE, SEARCH_RANGE + SWIM_PATH_PADDING);
    }

    public static boolean checkSpawnRules(EntityType<Coelacanth> type, LevelAccessor level,
                                          MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) {
            return true;
        }
        if (pos.getY() >= -16) {
            return false;
        }
        var biome = level.getBiome(pos);
        var fluid = level.getFluidState(pos);
        return (biome.is(BiomeTags.IS_OCEAN) || PelagicBiomes.isLayer(biome))
                && fluid.is(FluidTags.WATER) && fluid.getHeight(level, pos) >= HEIGHT
                && level.noCollision(type.getDimensions().makeBoundingBox(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new WaterFleeGoal(this, CRUISE_SPEED, FLEE_SPEED, this::activeThreat, active -> { }));
        goalSelector.addGoal(1, new HuntGoal());
        goalSelector.addGoal(2, new RandomSwimmingGoal(this, CRUISE_SPEED, 40) {
            @Override
            public boolean canUse() {
                return isInWater() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return isInWater() && super.canContinueToUse();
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
        if (!level().isClientSide && isAlive() && isInWater() && !isNoAi()) {
            threat = new WaterFleeGoal.Threat(PredatorAvoidance.damageOrigin(this, source),
                    level().getGameTime() + FLEE_TICKS);
            setTarget(null);
            getNavigation().stop();
            updateMotion(Motion.FLEE);
        }
        return true;
    }

    @Override
    public ItemStack getBucketItemStack() {
        return new ItemStack(ModItems.COELACANTH_BUCKET.get());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MOTION, (byte) Motion.IDLE.ordinal());
        builder.define(MOTION_START, 0);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) {
            return;
        }
        Motion motion = Motion.IDLE;
        if (isAlive() && isInWater() && !isNoAi()) {
            if (activeThreat() != null) {
                motion = Motion.FLEE;
            } else if (huntMotion != null) {
                motion = huntMotion;
            } else if (!getNavigation().isDone()) {
                motion = Motion.SWIM;
            }
        }
        updateMotion(motion);
    }

    private void updateMotion(Motion next) {
        if (next != motion()) {
            entityData.set(MOTION_START, (int) level().getGameTime());
            entityData.set(MOTION, (byte) next.ordinal());
        }
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (level().isClientSide && MOTION.equals(key)) {
            Motion next = motion();
            if (next == Motion.FLEE) {
                clientFleeStartedAt = tickCount;
            } else if (clientMotion == Motion.FLEE) {
                clientFleeEndedAt = tickCount;
            }
            clientMotion = next;
        }
    }

    public Motion motion() {
        return MOTIONS[entityData.get(MOTION)];
    }

    public float motionTicks(float ageInTicks) {
        return Math.max(0, (int) level().getGameTime() - entityData.get(MOTION_START) + ageInTicks - tickCount);
    }

    public float clientFleeExitTicks(float ageInTicks) {
        return Math.max(0, ageInTicks - clientFleeEndedAt);
    }

    public float clientFleeTicks(float ageInTicks) {
        return Math.max(0, ageInTicks - clientFleeStartedAt);
    }

    private boolean canHunt() {
        return isInWater() && activeThreat() == null && level().getDifficulty() != Difficulty.PEACEFUL;
    }

    private boolean eligible(FlashlightFish prey) {
        return prey.isAlive() && prey.isInWater() && canAttack(prey) && distanceToSqr(prey) <= SEARCH_RANGE * SEARCH_RANGE;
    }

    private boolean inBiteRange(FlashlightFish prey) {
        AABB fishBox = getBoundingBox();
        AABB preyBox = prey.getBoundingBox();
        double dx = Math.max(0, Math.max(fishBox.minX - preyBox.maxX, preyBox.minX - fishBox.maxX));
        double dy = Math.max(0, Math.max(fishBox.minY - preyBox.maxY, preyBox.minY - fishBox.maxY));
        double dz = Math.max(0, Math.max(fishBox.minZ - preyBox.maxZ, preyBox.minZ - fishBox.maxZ));
        return dx * dx + dy * dy + dz * dz <= BITE_REACH * BITE_REACH
                && getSensing().hasLineOfSight(prey);
    }

    private boolean bite(FlashlightFish prey) {
        float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE) + switch (level().getDifficulty()) {
            case EASY -> -1;
            case HARD -> 1;
            default -> 0;
        };
        var source = damageSources().mobAttack(this);
        if (prey.hurt(source, damage)) {
            setLastHurtMob(prey);
            if (level() instanceof ServerLevel server) EnchantmentHelper.doPostAttackEffects(server, prey, source);
            return prey.isDeadOrDying();
        }
        return false;
    }

    public enum Motion { IDLE, SWIM, CHASE, BITE, FLEE }

    private final class HuntGoal extends Goal {
        @Nullable private FlashlightFish prey;
        private long nextSearchAt;
        private long nextPathAt;
        private long huntEndsAt;
        private long biteStartedAt;
        private boolean hitPending;
        private boolean finished;
        private int failedPaths;
        private Vec3 origin;

        private HuntGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            long now = level().getGameTime();
            if (now < nextSearchAt || !canHunt()) {
                return false;
            }
            nextSearchAt = now + SEARCH_INTERVAL;
            prey = level().getEntitiesOfClass(FlashlightFish.class, getBoundingBox().inflate(SEARCH_RANGE),
                            candidate -> eligible(candidate) && getSensing().hasLineOfSight(candidate))
                    .stream().min(Comparator.comparingDouble(Coelacanth.this::distanceToSqr)).orElse(null);
            return prey != null;
        }

        @Override
        public void start() {
            origin = position();
            huntEndsAt = level().getGameTime() + MAX_HUNT_TICKS;
            nextPathAt = 0;
            failedPaths = 0;
            finished = false;
            huntMotion = Motion.CHASE;
            setTarget(prey);
        }

        @Override
        public boolean canContinueToUse() {
            return !finished && canHunt() && (huntMotion == Motion.BITE
                    || level().getGameTime() < huntEndsAt && canFollowPrey());
        }

        private boolean canFollowPrey() {
            return prey != null && prey == getTarget() && eligible(prey) && prey.getY() <= origin.y + MAX_HUNT_RISE
                    && prey.distanceToSqr(origin) <= MAX_HUNT_DISTANCE * MAX_HUNT_DISTANCE;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (!canContinueToUse()) {
                return;
            }
            long now = level().getGameTime();
            if (huntMotion == Motion.BITE) {
                boolean canReachPrey = canFollowPrey() && facePrey() && inBiteRange(prey);
                long elapsed = now - biteStartedAt;
                if (hitPending && elapsed >= BITE_HIT_TICK) {
                    hitPending = false;
                    if (canReachPrey) {
                        if (bite(prey)) {
                            nextSearchAt = now + KILL_COOLDOWN;
                            setTarget(null);
                        }
                    }
                }
                if (elapsed >= BITE_TICKS) {
                    finished = !canFollowPrey();
                    huntMotion = finished ? null : Motion.CHASE;
                }
                return;
            }
            if (inBiteRange(prey)) {
                getNavigation().stop();
                if (facePrey() && now >= nextBiteAt) {
                    huntMotion = Motion.BITE;
                    biteStartedAt = now;
                    nextBiteAt = now + BITE_COOLDOWN;
                    hitPending = true;
                }
            } else if (now >= nextPathAt) {
                nextPathAt = now + PATH_INTERVAL;
                var path = getNavigation().createPath(prey, 1);
                if (path != null && path.canReach() && getNavigation().moveTo(path, CHASE_SPEED)) {
                    failedPaths = 0;
                } else {
                    finished = ++failedPaths >= 2;
                }
            }
        }

        private boolean facePrey() {
            var offset = prey.position().subtract(position());
            if (offset.horizontalDistanceSqr() < 1.0E-6) {
                return true;
            }
            float yaw = (float) (Mth.atan2(-offset.x, offset.z) * Mth.RAD_TO_DEG);
            setYRot(Mth.approachDegrees(getYRot(), yaw, 15.0F));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
            return Math.abs(Mth.wrapDegrees(yaw - getYRot())) <= 25.0F;
        }

        @Override
        public void stop() {
            if (getTarget() == prey) {
                setTarget(null);
            }
            getNavigation().stop();
            prey = null;
            huntMotion = null;
            nextSearchAt = Math.max(nextSearchAt, level().getGameTime() + SEARCH_INTERVAL);
        }
    }
}
