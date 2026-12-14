package aquaticexpansion.entity.fish;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

public abstract class AbstractMarinePredator extends AbstractMarineFish {
    private static final Motion[] MOTIONS = Motion.values();
    private static final EntityDataAccessor<Byte> MOTION =
            SynchedEntityData.defineId(AbstractMarinePredator.class, EntityDataSerializers.BYTE);

    private final InkAvoidance inkAvoidance = new InkAvoidance();
    @Nullable
    private PredationGoal predationGoal;
    private int clientMotionStartedAt;

    protected AbstractMarinePredator(EntityType<? extends AbstractMarinePredator> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MOTION, (byte) Motion.SWIM.ordinal());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MOTION.equals(key) && level().isClientSide) {
            clientMotionStartedAt = tickCount;
        }
    }

    public final Motion motion() {
        return MOTIONS[entityData.get(MOTION)];
    }

    public final float motionTicks(float ageInTicks) {
        return Math.max(0.0F, ageInTicks - clientMotionStartedAt);
    }

    protected final void setMotion(Motion motion) {
        entityData.set(MOTION, (byte) motion.ordinal());
    }

    protected final void addCruiseGoal(int priority, double speed) {
        goalSelector.addGoal(priority, new RandomStrollGoal(this, speed, 8, false) {
            @Override
            protected Vec3 getPosition() {
                if (!isInWater()) {
                    return null;
                }
                Vec3 candidate = BehaviorUtils.getRandomSwimmablePos(AbstractMarinePredator.this, 18, 5);
                return candidate != null && level().getFluidState(BlockPos.containing(candidate)).is(FluidTags.WATER)
                        ? PelagicDepth.cruiseTarget(AbstractMarinePredator.this, candidate) : null;
            }
        });
    }

    protected final void addPredationGoal(int priority, HuntSettings settings) {
        predationGoal = new PredationGoal(settings);
        goalSelector.addGoal(priority, predationGoal);
    }

    void onCuttlefishInk(UUID source) {
        if (predationGoal != null && predationGoal.isPursuing(source)) {
            inkAvoidance.avoid(source, level().getGameTime());
            predationGoal.finished = true;
            setTarget(null);
            getNavigation().stop();
            if (motion() == Motion.PREDATE) {
                setMotion(Motion.SWIM);
            }
        }
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return !inkAvoidance.isAvoided(target.getUUID(), level().getGameTime()) && super.canAttack(target);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        inkAvoidance.save(tag, level().getGameTime());
        if (predationGoal != null && predationGoal.killCooldownScheduled
                && predationGoal.nextSearchTick > level().getGameTime()) {
            tag.putLong("PredationCooldownUntil", predationGoal.nextSearchTick);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        inkAvoidance.load(tag, level().getGameTime());
        if (predationGoal != null && predationKillCooldownTicks() > 0) {
            long now = level().getGameTime();
            long until = Math.min(tag.getLong("PredationCooldownUntil"), now + predationKillCooldownTicks());
            predationGoal.killCooldownScheduled = until > now;
            predationGoal.nextSearchTick = until > now ? until : 0;
        }
    }

    protected boolean isAllowedPrey(LivingEntity prey) {
        return true;
    }

    protected int predationCandidateLimit() {
        return 1;
    }

    protected boolean isPredationPathAllowed(LivingEntity prey, Path path) {
        return PelagicDepth.allowsPursuitPath(prey, path);
    }

    protected boolean isWithinPredationBiteRange(LivingEntity target, double reach) {
        return distanceToSqr(target) <= reach * reach;
    }

    protected void onPredationBite() {
    }

    protected boolean tryBite(Entity target) {
        onPredationBite();
        doHurtTarget(target);
        return true;
    }

    protected int predationBiteLimit() {
        return 1;
    }

    protected int predationKillCooldownTicks() {
        return 0;
    }

    protected final void recordPredationHit(LivingEntity target) {
        if (predationGoal != null) {
            predationGoal.recordHit(target);
        }
    }

    public enum Motion {
        SWIM, PREDATE, FLEE, BITE, INVESTIGATE, BREACH
    }

    protected record HuntSettings(TagKey<EntityType<?>> preyTag, double searchRange, int searchIntervalTicks,
                                  float startChance, double chaseSpeed, double biteRange, int maxChaseTicks,
                                  int minCooldownTicks, int maxCooldownTicks, double chaseRange) {
        protected HuntSettings(TagKey<EntityType<?>> preyTag, double searchRange, int searchIntervalTicks,
                               float startChance, double chaseSpeed, double biteRange, int maxChaseTicks,
                               int minCooldownTicks, int maxCooldownTicks) {
            this(preyTag, searchRange, searchIntervalTicks, startChance, chaseSpeed, biteRange, maxChaseTicks,
                    minCooldownTicks, maxCooldownTicks, searchRange);
        }
    }

    private final class PredationGoal extends Goal {
        private static final int PATH_UPDATE_TICKS = 10;
        private final HuntSettings settings;
        @Nullable
        private LivingEntity prey;
        @Nullable
        private Path approach;
        private long nextSearchTick;
        private long chaseEndsAt;
        private long nextPathTick;
        private int bites;
        private boolean finished;
        private boolean killCooldownScheduled;

        private PredationGoal(HuntSettings settings) {
            this.settings = settings;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            if (!isInWater() || getTarget() != null) {
                return false;
            }
            long now = level().getGameTime();
            if (nextSearchTick == 0) {
                nextSearchTick = now + 1 + getRandom().nextInt(settings.searchIntervalTicks());
            }
            if (now < nextSearchTick) {
                return false;
            }
            killCooldownScheduled = false;
            nextSearchTick = now + settings.searchIntervalTicks();
            if (getRandom().nextFloat() >= settings.startChance()) {
                return false;
            }

            var candidates = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(settings.searchRange()),
                    candidate -> validPrey(candidate, settings.searchRange()) && getSensing().hasLineOfSight(candidate));
            var nearestFirst = Comparator.comparingDouble((LivingEntity candidate) -> distanceToSqr(candidate));
            int limit = predationCandidateLimit();
            if (limit == 1) {
                return prepareApproach(candidates.stream().min(nearestFirst).orElse(null));
            }
            for (var candidate : candidates.stream().sorted(nearestFirst).limit(limit).toList()) {
                if (prepareApproach(candidate)) {
                    return true;
                }
            }
            prey = null;
            approach = null;
            return false;
        }

        private boolean prepareApproach(@Nullable LivingEntity candidate) {
            prey = candidate;
            approach = null;
            if (prey == null) {
                return false;
            }
            if (withinBiteRange(prey)) {
                return true;
            }
            approach = getNavigation().createPath(prey, 1);
            return approach != null && approach.canReach() && isPredationPathAllowed(prey, approach);
        }

        @Override
        public boolean canContinueToUse() {
            return !finished && isInWater() && prey != null && getTarget() == prey
                    && validPrey(prey, settings.chaseRange()) && level().getGameTime() < chaseEndsAt;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            setTarget(prey);
            long now = level().getGameTime();
            chaseEndsAt = now + settings.maxChaseTicks();
            nextPathTick = now + PATH_UPDATE_TICKS;
            bites = 0;
            finished = false;
            killCooldownScheduled = false;
            setMotion(Motion.PREDATE);
            if (approach != null) {
                getNavigation().moveTo(approach, settings.chaseSpeed());
            }
        }

        @Override
        public void tick() {
            if (!canContinueToUse()) {
                return;
            }
            getLookControl().setLookAt(prey);
            if (withinBiteRange(prey) && getSensing().hasLineOfSight(prey)) {
                if (tryBite(prey)) {
                    recordHit(prey);
                    if (++bites >= predationBiteLimit()) {
                        finished = true;
                    }
                }
                return;
            }
            long now = level().getGameTime();
            if (now >= nextPathTick) {
                nextPathTick = now + PATH_UPDATE_TICKS;
                Path path = getNavigation().createPath(prey, 1);
                if (path == null || !path.canReach() || !isPredationPathAllowed(prey, path)
                        || !getNavigation().moveTo(path, settings.chaseSpeed())) {
                    finished = true;
                }
            }
        }

        @Override
        public void stop() {
            if (getTarget() == prey) {
                setTarget(null);
            }
            prey = null;
            approach = null;
            getNavigation().stop();
            if (motion() == Motion.PREDATE) {
                setMotion(Motion.SWIM);
            }
            if (!killCooldownScheduled) {
                int span = settings.maxCooldownTicks() - settings.minCooldownTicks() + 1;
                nextSearchTick = level().getGameTime() + settings.minCooldownTicks() + getRandom().nextInt(span);
            }
        }

        private void recordHit(LivingEntity target) {
            int killCooldown = predationKillCooldownTicks();
            if (killCooldown > 0 && !finished && target == prey && getTarget() == target && target.isDeadOrDying()) {
                nextSearchTick = level().getGameTime() + killCooldown;
                killCooldownScheduled = true;
                finished = true;
            }
        }

        private boolean validPrey(LivingEntity candidate, double range) {
            return candidate != AbstractMarinePredator.this && candidate.isAlive() && candidate.isInWater()
                    && candidate.getType().is(settings.preyTag()) && isAllowedPrey(candidate) && canAttack(candidate)
                    && distanceToSqr(candidate) <= range * range
                    && !PelagicDepth.unsafeTarget(AbstractMarinePredator.this, candidate);
        }

        private boolean isPursuing(UUID source) {
            return prey != null && getTarget() == prey && prey.getUUID().equals(source);
        }

        private boolean withinBiteRange(LivingEntity target) {
            return isWithinPredationBiteRange(target, settings.biteRange());
        }
    }
}
