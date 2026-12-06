package aquaticexpansion.entity.fish;

import aquaticexpansion.registry.ModItems;
import aquaticexpansion.worldgen.PelagicBiomes;
import java.util.Comparator;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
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
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

public final class FlashlightFish extends AbstractSchoolingMarineFish {
    public static final String ID = "flashlight_fish";
    public static final float WIDTH = 0.375F;
    public static final float HEIGHT = 0.25F;
    private static final double MAX_HEALTH = 4.0;
    static final int SCHOOL_LIMIT = 8;
    static final int DAY_DEPTH = -18;
    static final int NIGHT_DEPTH = 38;
    static final int DEPTH_TOLERANCE = 3;
    private static final int MIGRATION_STEP = 7;
    private static final double MIGRATION_SPEED = 1.10;
    private static final int FLEE_TICKS = 100;
    private static final SchoolingBehavior.Tuning SCHOOL_TUNING = new SchoolingBehavior.Tuning(0.85, 5.0, 0.75);
    private static final EntityDataAccessor<Boolean> FLEEING =
            SynchedEntityData.defineId(FlashlightFish.class, EntityDataSerializers.BOOLEAN);

    private long nextSchoolSearch;

    public FlashlightFish(EntityType<? extends FlashlightFish> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, MAX_HEALTH).add(Attributes.MOVEMENT_SPEED, 0.55);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        // Old entities can carry the original base attribute in their save data.
        var health = getAttribute(Attributes.MAX_HEALTH);
        if (health != null && health.getBaseValue() == 8.0) {
            health.setBaseValue(MAX_HEALTH);
            setHealth(getHealth());
        }
    }

    public static boolean checkSpawnRules(EntityType<FlashlightFish> type, LevelAccessor level, MobSpawnType reason,
                                          BlockPos pos, RandomSource random) {
        if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) {
            return true;
        }
        return pos.getY() <= -4 && level.getBiome(pos).is(PelagicBiomes.MIDNIGHT_ZONE)
                && level.getFluidState(pos).is(FluidTags.WATER)
                && level.getFluidState(pos.below()).is(FluidTags.WATER)
                && level.getFluidState(pos.above()).is(FluidTags.WATER);
    }

    @Override
    protected SchoolingBehavior.Tuning schoolingTuning() {
        return SCHOOL_TUNING;
    }

    @Override
    boolean allowsSchoolWaypoint(BlockPos pos) {
        return true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FLEEING, false);
    }

    public boolean isFleeing() {
        return entityData.get(FLEEING);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new SchoolFleeGoal(this, CRUISE_SPEED_MODIFIER, 1.35,
                fleeing -> entityData.set(FLEEING, fleeing)));
        goalSelector.addGoal(1, new MigrateGoal());
    }

    @Override
    protected Goal createCruiseGoal() {
        return new RandomSwimmingGoal(this, CRUISE_SPEED_MODIFIER, 36) {
            @Nullable
            @Override
            protected Vec3 getPosition() {
                Vec3 point = super.getPosition();
                if (point == null || !PelagicDepth.pairedColumn(level(), blockPosition())) {
                    return point;
                }
                int center = Mth.clamp(targetDepth(), getBlockY() - 2, getBlockY() + 2);
                BlockPos pos = BlockPos.containing(point.x,
                        Mth.clamp(point.y, center - DEPTH_TOLERANCE, center + DEPTH_TOLERANCE), point.z);
                return PelagicDepth.pairedColumn(level(), pos) && level().getFluidState(pos).is(FluidTags.WATER)
                        ? Vec3.atBottomCenterOf(pos) : null;
            }
        };
    }

    int targetDepth() {
        long time = Math.floorMod(level().getDayTime(), 24000);
        return time >= 13000 && time < 23000 ? NIGHT_DEPTH : DAY_DEPTH;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        long now = level().getGameTime();
        if (hasSchoolIdentity() || !isInWater() || isFleeing() || now < nextSchoolSearch) {
            return;
        }
        nextSchoolSearch = now + 40;
        // Unassigned fish from buckets, commands or eggs can form a school without merging wild packs.
        var swimmers = level().getEntitiesOfClass(FlashlightFish.class, getBoundingBox().inflate(7),
                fish -> fish != this && fish.isAlive() && fish.isInWater() && !fish.hasSchoolIdentity()
                        && distanceToSqr(fish) <= 49);
        if (!swimmers.isEmpty()) {
            assignSchool(getUUID());
            swimmers.stream().sorted(Comparator.comparingDouble(this::distanceToSqr)).limit(SCHOOL_LIMIT - 1)
                    .forEach(member -> member.assignSchool(getUUID()));
        }
    }

    @Override
    public boolean hurt(DamageSource damage, float amount) {
        boolean hurt = super.hurt(damage, amount);
        if (hurt && level() instanceof ServerLevel server) {
            SchoolThreats.get(server).alarm(schoolId(), PredatorAvoidance.damageOrigin(this, damage),
                    server.getGameTime(), FLEE_TICKS);
        }
        return hurt;
    }

    @Override
    public int getMaxSpawnClusterSize() {
        return SCHOOL_LIMIT;
    }

    @Override
    public ItemStack getBucketItemStack() {
        return ModItems.FLASHLIGHT_FISH_BUCKET.get().getDefaultInstance();
    }

    private final class MigrateGoal extends Goal {
        private long nextPath;
        private int destinationDepth;
        private boolean blocked;

        private MigrateGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        private boolean shouldMigrate() {
            return isInWater() && schooling() != null && schooling().leader() == FlashlightFish.this
                    && Math.abs(getBlockY() - targetDepth()) > DEPTH_TOLERANCE
                    && PelagicDepth.pairedColumn(level(), blockPosition());
        }

        @Override
        public boolean canUse() {
            return level().getGameTime() >= nextPath && shouldMigrate();
        }

        @Override
        public boolean canContinueToUse() {
            return !blocked && shouldMigrate();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            blocked = false;
            nextPath = 0;
        }

        @Override
        public void tick() {
            long now = level().getGameTime();
            int depth = targetDepth();
            if (depth != destinationDepth) {
                getNavigation().stop();
                nextPath = 0;
                destinationDepth = depth;
            }
            if (!getNavigation().isDone() || now < nextPath) {
                return;
            }
            nextPath = now + 20;
            Path path = routeTowards(depth);
            if (path != null) {
                getNavigation().moveTo(path, MIGRATION_SPEED);
            } else {
                blocked = true;
                nextPath = now + 40;
            }
        }

        @Nullable
        private Path routeTowards(int depth) {
            BlockPos origin = blockPosition();
            int step = Mth.clamp(depth - origin.getY(), -MIGRATION_STEP, MIGRATION_STEP);
            for (int attempt = 0; attempt < 5; attempt++) {
                int range = attempt == 0 ? 0 : 2 + attempt;
                int dx = range == 0 ? 0 : getRandom().nextIntBetweenInclusive(-range, range);
                int dz = range == 0 ? 0 : getRandom().nextIntBetweenInclusive(-range, range);
                int dy = attempt < 3 ? step : Integer.signum(step) * Math.min(3, Math.abs(step));
                BlockPos target = origin.offset(dx, dy, dz);
                if (!PelagicDepth.pairedColumn(level(), target) || !level().getFluidState(target).is(FluidTags.WATER)) {
                    continue;
                }
                Path path = getNavigation().createPath(target, 0);
                if (path != null && path.canReach()) {
                    return path;
                }
            }
            return null;
        }

        @Override
        public void stop() {
            getNavigation().stop();
            if (!blocked) {
                nextPath = 0;
            }
        }
    }
}
