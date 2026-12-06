package aquaticexpansion.entity.fish;

import aquaticexpansion.worldgen.PelagicBiomes;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;

public abstract class AbstractSchoolingMarineFish extends AbstractBucketableMarineFish {
    protected static final double CRUISE_SPEED_MODIFIER = 1.0;

    @Nullable
    private UUID naturalSchoolId;
    private int pelagicSchoolCapacity;
    @Nullable
    private final SchoolingBehavior schooling;

    protected AbstractSchoolingMarineFish(EntityType<? extends AbstractSchoolingMarineFish> type, Level level) {
        super(type, level);
        var tuning = schoolingTuning();
        schooling = tuning == null || level.isClientSide ? null : new SchoolingBehavior(this, tuning);
        if (schooling != null) {
            // Flee (0) and PelagicReturnGoal (1) own movement before either schooling goal.
            goalSelector.addGoal(2, schooling.followGoal());
            goalSelector.addGoal(3, schooling.leaderGoal(createCruiseGoal()));
        }
    }

    @Nullable
    protected SchoolingBehavior.Tuning schoolingTuning() {
        return null;
    }

    @Nullable
    final SchoolingBehavior schooling() {
        return schooling;
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return schoolingTuning() == null ? super.createNavigation(level)
                : new SchoolingBehavior.SchoolNavigation(this, level);
    }

    UUID schoolId() {
        return naturalSchoolId == null ? getUUID() : naturalSchoolId;
    }

    final boolean hasSchoolIdentity() {
        return naturalSchoolId != null;
    }

    final void assignSchool(UUID id) {
        naturalSchoolId = id;
    }

    boolean allowsSchoolWaypoint(BlockPos pos) {
        return pos.getY() >= 0 || !PelagicDepth.pairedColumn(level(), pos);
    }

    protected final int schoolCapacity(int usualCapacity) {
        return Math.max(usualCapacity, pelagicSchoolCapacity);
    }

    // Forge's natural spawner and the formation AI both consult the entity's cluster limit.
    // Resolve the biome table once for the whole school, even if it later swims across a border.
    private int pelagicSchoolCapacityAtSpawn(ServerLevelAccessor level) {
        if (!(this instanceof Mackerel || this instanceof SkipjackTuna)
                || level.getLevel().dimension() != Level.OVERWORLD) {
            return 0;
        }
        var biome = level.getBiome(blockPosition());
        if (biome.is(PelagicBiomes.PELAGIC_OCEAN)) {
            for (var entry : biome.value().getMobSettings().getMobs(getType().getCategory()).unwrap()) {
                if (entry.type == getType()) {
                    return entry.maxCount;
                }
            }
        }
        return 0;
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        if (schoolingTuning() == null) {
            goalSelector.addGoal(1, new FollowSchoolLeaderGoal());
            goalSelector.addGoal(2, createCruiseGoal());
        }
    }

    protected Goal createCruiseGoal() {
        return PelagicDepth.cruise(this, CRUISE_SPEED_MODIFIER, 40);
    }

    protected boolean canFollowSchoolLeader(AbstractSchoolingMarineFish leader) {
        return true;
    }

    @Override
    @SuppressWarnings("deprecation") // Forge's spawn pipeline calls this override for each pack member.
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                       @Nullable SpawnGroupData group, @Nullable CompoundTag tag) {
        SpawnGroupData spawnData = super.finalizeSpawn(level, difficulty, reason, group, tag);
        if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) {
            return spawnData;
        }

        SchoolSpawnData school = spawnData instanceof SchoolSpawnData existing
                ? existing : new SchoolSpawnData(getUUID(), pelagicSchoolCapacityAtSpawn(level));
        naturalSchoolId = school.id();
        pelagicSchoolCapacity = school.pelagicCapacity();
        return school;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (naturalSchoolId != null) {
            tag.putUUID("School", naturalSchoolId);
            if (pelagicSchoolCapacity > 0) {
                tag.putInt("PelagicSchoolCapacity", pelagicSchoolCapacity);
            }
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        naturalSchoolId = tag.hasUUID("School") ? tag.getUUID("School") : null;
        pelagicSchoolCapacity = naturalSchoolId == null ? 0 : tag.getInt("PelagicSchoolCapacity");
    }

    private record SchoolSpawnData(UUID id, int pelagicCapacity) implements SpawnGroupData {
    }

    private final class FollowSchoolLeaderGoal extends Goal {
        private static final int SEARCH_INTERVAL = 10;
        private static final double FOLLOW_RANGE = 16.0;
        private static final double FOLLOW_DISTANCE_SQUARED = 4.0;

        @Nullable
        private UUID leaderId;
        private long nextSearchTick;
        private int pathUpdateTicks;

        private FollowSchoolLeaderGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (naturalSchoolId == null || naturalSchoolId.equals(getUUID()) || !isInWater()
                    || !(level() instanceof ServerLevel server) || server.getGameTime() < nextSearchTick) {
                return false;
            }

            nextSearchTick = server.getGameTime() + SEARCH_INTERVAL;
            AbstractSchoolingMarineFish leader = findLeader(server);
            leaderId = leader == null ? null : leader.getUUID();
            return leaderId != null;
        }

        @Override
        public boolean canContinueToUse() {
            return isInWater() && getLeader() != null;
        }

        @Override
        public void start() {
            pathUpdateTicks = 0;
        }

        @Override
        public void tick() {
            if (--pathUpdateTicks > 0) {
                return;
            }

            pathUpdateTicks = adjustedTickDelay(SEARCH_INTERVAL);
            AbstractSchoolingMarineFish leader = getLeader();
            if (leader == null || distanceToSqr(leader) <= FOLLOW_DISTANCE_SQUARED) {
                getNavigation().stop();
            } else {
                getNavigation().moveTo(leader, CRUISE_SPEED_MODIFIER);
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
            leaderId = null;
        }

        @Nullable
        private AbstractSchoolingMarineFish getLeader() {
            if (leaderId == null || naturalSchoolId == null || !(level() instanceof ServerLevel server)) {
                return null;
            }
            // Prefer the original leader again when it returns to range.
            if (!naturalSchoolId.equals(leaderId)
                    && server.getEntity(naturalSchoolId) instanceof AbstractSchoolingMarineFish original
                    && canFollow(original)) {
                leaderId = naturalSchoolId;
                return original;
            }
            return server.getEntity(leaderId) instanceof AbstractSchoolingMarineFish leader && canFollow(leader)
                    ? leader : null;
        }

        @Nullable
        private AbstractSchoolingMarineFish findLeader(ServerLevel server) {
            if (server.getEntity(naturalSchoolId) instanceof AbstractSchoolingMarineFish original
                    && canFollow(original)) {
                return original;
            }

            // Choose a lower UUID so replacement leaders cannot form a follow cycle.
            return server.getEntitiesOfClass(AbstractSchoolingMarineFish.class, getBoundingBox().inflate(FOLLOW_RANGE),
                            fish -> canFollow(fish) && fish.getUUID().compareTo(getUUID()) < 0)
                    .stream().min(Comparator.comparing(AbstractSchoolingMarineFish::getUUID)).orElse(null);
        }

        private boolean canFollow(AbstractSchoolingMarineFish candidate) {
            return candidate != AbstractSchoolingMarineFish.this && candidate.getType() == getType()
                    && candidate.isAlive() && candidate.isInWater() && naturalSchoolId.equals(candidate.naturalSchoolId)
                    && distanceToSqr(candidate) <= FOLLOW_RANGE * FOLLOW_RANGE && canFollowSchoolLeader(candidate)
                    && PelagicDepth.canFollowLeader(AbstractSchoolingMarineFish.this, candidate);
        }
    }
}
