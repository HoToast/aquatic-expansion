package aquaticexpansion.entity.fish;

import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModSoundEvents;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

public final class KingCrab extends AbstractBucketableMarineFish {
    public static final String ID = "king_crab";
    public static final float WIDTH = 0.90F;
    public static final float HEIGHT = 0.45F;

    private static final double TEST_CRAWL_SPEED = 0.12;
    private static final double FLEE_SPEED_RATIO = 1.5;
    private static final int TEST_FLEE_TICKS = 100;
    private static final int DESTINATION_RANGE = 6;
    private static final int DESTINATION_SAMPLES = 16;
    private static final int[] DESTINATION_HEIGHTS = {0, -1, 1, -2, 2};
    private static final double MOTION_THRESHOLD_SQUARED = 0.004 * 0.004;
    private static final Motion[] MOTIONS = Motion.values();
    private static final EntityDataAccessor<Byte> MOTION =
            SynchedEntityData.defineId(KingCrab.class, EntityDataSerializers.BYTE);

    @Nullable
    private Vec3 threatPosition;
    private long fleeUntil;
    private int clientMotionStartedAt;

    public KingCrab(EntityType<? extends KingCrab> type, Level level) {
        super(type, level);
        moveControl = new CrawlMoveControl();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.STEP_HEIGHT, 1.0).add(Attributes.MAX_HEALTH, 16.0)
                .add(Attributes.MOVEMENT_SPEED, TEST_CRAWL_SPEED);
    }

    public static boolean checkSpawnRules(EntityType<KingCrab> type, LevelAccessor level,
                                          MobSpawnType reason, BlockPos pos, RandomSource random) {
        return SeabedNavigation.hasSeabed(level, pos) && level.getFluidState(pos.above()).is(FluidTags.WATER);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new SeabedNavigation(this, level, true);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new SeabedMovementGoal());
    }

    @Override
    protected void handleAirSupply(int airSupply) {
        setAirSupply(getMaxAirSupply());
    }

    @Override
    protected boolean flopsWhenStranded() {
        return false;
    }

    private boolean isFleeing() {
        return level().getGameTime() < fleeUntil;
    }

    @Override
    public boolean hurt(DamageSource source, float damage) {
        if (!super.hurt(source, damage)) {
            return false;
        }
        Entity attacker = source.getEntity() != null ? source.getEntity() : source.getDirectEntity();
        if (!level().isClientSide && isAlive() && attacker != null && attacker != this) {
            threatPosition = attacker.position();
            fleeUntil = level().getGameTime() + TEST_FLEE_TICKS;
            getNavigation().stop();
        }
        return true;
    }

    @Override
    public void travel(Vec3 input) {
        if (!isEffectiveAi() || !isInWater()) {
            super.travel(input);
            return;
        }
        Vec3 movement = getDeltaMovement();
        // Floor collisions handle the one-block step; vertical velocity only settles the crab.
        double sink = Math.max(-0.30, Math.min(0.0, movement.y) - 0.04);
        setDeltaMovement(movement.x, sink, movement.z);
        move(MoverType.SELF, getDeltaMovement());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MOTION, (byte) Motion.IDLE.ordinal());
    }

    @Override
    public void aiStep() {
        double previousX = getX();
        double previousZ = getZ();
        super.aiStep();
        if (!level().isClientSide) {
            Motion motion = Motion.IDLE;
            double movedX = getX() - previousX;
            double movedZ = getZ() - previousZ;
            if (isAlive() && !isNoAi()
                    && movedX * movedX + movedZ * movedZ > MOTION_THRESHOLD_SQUARED) {
                motion = isFleeing() ? Motion.FLEE : Motion.WALK;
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
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSoundEvents.KING_CRAB_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSoundEvents.KING_CRAB_DEATH.get();
    }

    @Override
    protected MovementEmission getMovementEmission() {
        return MovementEmission.EVENTS;
    }

    @Override
    protected void doWaterSplashEffect() {
        // The crab only has hurt and death sounds.
    }

    @Override
    public ItemStack getBucketItemStack() {
        return new ItemStack(ModItems.KING_CRAB_BUCKET.get());
    }

    private final class CrawlMoveControl extends MoveControl {
        CrawlMoveControl() {
            super(KingCrab.this);
        }

        @Override
        public void tick() {
            Vec3 velocity = getDeltaMovement();
            double dx = wantedX - getX();
            double dz = wantedZ - getZ();
            double distance = Math.hypot(dx, dz);
            if (operation != Operation.MOVE_TO || getNavigation().isDone() || distance < 1.0E-5) {
                setDeltaMovement(0.0, velocity.y, 0.0);
                return;
            }
            operation = Operation.WAIT;
            double speed = getAttributeValue(Attributes.MOVEMENT_SPEED) * speedModifier;
            double fraction = Math.min(speed / distance, 1.0);
            float heading = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
            setYRot(rotlerp(getYRot(), heading, 60.0F));
            setDeltaMovement(dx * fraction, velocity.y, dz * fraction);
        }
    }

    private final class SeabedMovementGoal extends Goal {
        private long nextSearch;
        private long plannedFleeUntil;

        SeabedMovementGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return isInWater() || onGround() || !getNavigation().isDone();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }

        @Override
        public void tick() {
            long now = level().getGameTime();
            boolean fleeing = isFleeing();
            long currentFleeUntil = fleeing ? fleeUntil : 0;
            if (plannedFleeUntil != currentFleeUntil) {
                plannedFleeUntil = currentFleeUntil;
                getNavigation().stop();
                nextSearch = now;
            }
            if (!getNavigation().isDone() || !onGround() || now < nextSearch) {
                return;
            }
            nextSearch = now + (fleeing ? 8 : 20 + random.nextInt(21));
            Set<BlockPos> destinations = destinations(fleeing ? threatPosition : null);
            if (destinations.isEmpty()) {
                return;
            }
            Path path = getNavigation().createPath(destinations, 0);
            if (path != null && path.canReach()) {
                getNavigation().moveTo(path, fleeing ? FLEE_SPEED_RATIO : 1.0);
            }
        }

        private Set<BlockPos> destinations(@Nullable Vec3 threat) {
            Set<BlockPos> destinations = new HashSet<>();
            BlockPos origin = blockPosition();
            for (int sample = 0; sample < DESTINATION_SAMPLES; sample++) {
                int dx = random.nextInt(2 * DESTINATION_RANGE + 1) - DESTINATION_RANGE;
                int dz = random.nextInt(2 * DESTINATION_RANGE + 1) - DESTINATION_RANGE;
                if (dx * dx + dz * dz < 4 || threat != null
                        && dx * (getX() - threat.x) + dz * (getZ() - threat.z) < 0.0) {
                    continue;
                }
                BlockPos candidate = origin.offset(dx, 0, dz);
                for (int dy : DESTINATION_HEIGHTS) {
                    BlockPos feet = candidate.above(dy);
                    if (SeabedNavigation.hasCrawlSurface(level(), feet, true)) {
                        destinations.add(feet);
                        break;
                    }
                }
            }
            return destinations;
        }
    }

    public enum Motion {
        IDLE, WALK, FLEE
    }
}
