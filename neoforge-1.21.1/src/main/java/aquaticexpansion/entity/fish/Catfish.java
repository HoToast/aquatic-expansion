package aquaticexpansion.entity.fish;

import aquaticexpansion.registry.ModItems;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

public final class Catfish extends AbstractBucketableMarineFish {
    public static final String ID = "catfish";
    public static final float WIDTH = 0.70F;
    public static final float HEIGHT = 0.40F;
    private static final double BASE_SPEED = 0.25;
    private static final double CRUISE_SPEED = 1.0;
    private static final double FLEE_SPEED = 1.6;
    private static final int FLEE_TICKS = 100;

    private static final TagKey<Block> FORAGE_SUBSTRATES = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("aquatic_expansion", "catfish_forage_substrates"));
    private static final int FORAGE_RADIUS = 6;
    private static final int FORAGE_ATTEMPTS = 12;
    private static final int FORAGE_PATH_ATTEMPTS = 3;
    private static final int FORAGE_SEARCH_INTERVAL = 40;
    private static final float FORAGE_SEARCH_CHANCE = 0.25F;
    private static final int MAX_APPROACH_TICKS = 180;
    private static final int MIN_FORAGE_TICKS = 80;
    private static final int MAX_FORAGE_TICKS = 120;
    private static final int FORAGE_COOLDOWN = 300;
    private static final double MAX_DRIFT = 0.55;
    private static final double MOUTH_OFFSET = 0.48;
    private static final int PARTICLE_INTERVAL = 4;

    private static final Motion[] MOTIONS = Motion.values();
    private static final EntityDataAccessor<Byte> MOTION =
            SynchedEntityData.defineId(Catfish.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> MOTION_START =
            SynchedEntityData.defineId(Catfish.class, EntityDataSerializers.LONG);

    @Nullable private WaterFleeGoal.Threat threat;
    private Motion clientMotion = Motion.SWIM;
    private Motion previousClientMotion = Motion.SWIM;
    private int clientMotionStart = -100;
    private int previousClientMotionStart = -100;

    public Catfish(EntityType<? extends Catfish> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 10.0).add(Attributes.MOVEMENT_SPEED, BASE_SPEED);
    }

    public static boolean checkSpawnRules(EntityType<Catfish> type, LevelAccessor level, MobSpawnType reason,
                                          BlockPos pos, RandomSource random) {
        if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) {
            return true;
        }
        var water = level.getFluidState(pos);
        return level.getBiome(pos).is(Biomes.RIVER) && water.is(FluidTags.WATER)
                && water.getHeight(level, pos) >= HEIGHT
                && level.noCollision(type.getSpawnAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
    }

    @Override
    public ItemStack getBucketItemStack() {
        return new ItemStack(ModItems.CATFISH_BUCKET.get());
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new WaterFleeGoal(this, CRUISE_SPEED, FLEE_SPEED, this::activeThreat, running -> { }));
        goalSelector.addGoal(1, new BottomForageGoal());
        goalSelector.addGoal(2, new RiverbedSwimmingGoal(this, CRUISE_SPEED, this::canSwimNormally));
    }

    private boolean validForageBed(BlockPos bed) {
        return level().hasChunkAt(bed) && level().getBlockState(bed).is(FORAGE_SUBSTRATES)
                && RiverbedSwimmingGoal.hasSwimSpace(this, bed.above());
    }

    private boolean canSwimNormally() {
        return isAlive() && isInWater() && activeThreat() == null;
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
        float before = getHealth() + getAbsorptionAmount();
        if (!super.hurt(source, amount)) {
            return false;
        }
        if (!level().isClientSide && isAlive() && !isNoAi() && getHealth() + getAbsorptionAmount() < before) {
            threat = new WaterFleeGoal.Threat(PredatorAvoidance.damageOrigin(this, source),
                    level().getGameTime() + FLEE_TICKS);
            getNavigation().stop();
            if (isInWater()) {
                setMotion(Motion.FLEE);
            }
        }
        return true;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide) {
            if (!isAlive() || !isInWater() || isNoAi()) {
                setMotion(Motion.SWIM);
            } else if (activeThreat() != null) {
                setMotion(Motion.FLEE);
            } else if (motion() == Motion.FLEE) {
                setMotion(Motion.SWIM);
            }
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MOTION, (byte) Motion.SWIM.ordinal());
        builder.define(MOTION_START, 0L);
    }

    private void setMotion(Motion motion) {
        if (motion() != motion) {
            entityData.set(MOTION_START, level().getGameTime());
            entityData.set(MOTION, (byte) motion.ordinal());
        }
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (level().isClientSide && MOTION.equals(key)) {
            previousClientMotion = clientMotion;
            previousClientMotionStart = clientMotionStart;
            clientMotion = motion();
            clientMotionStart = tickCount;
        }
    }

    public Motion motion() {
        return MOTIONS[entityData.get(MOTION)];
    }

    public float motionTicks(float ageInTicks) {
        return Math.max(0.0F, level().getGameTime() - entityData.get(MOTION_START) + ageInTicks - tickCount);
    }

    public Motion previousClientMotion() {
        return previousClientMotion;
    }

    public float previousClientMotionTicks(float ageInTicks) {
        return Math.max(0.0F, ageInTicks - previousClientMotionStart);
    }

    public float clientTransitionTicks(float ageInTicks) {
        return Math.max(0.0F, ageInTicks - clientMotionStart);
    }

    private final class BottomForageGoal extends Goal {
        @Nullable private BlockPos bed;
        @Nullable private Path approach;
        @Nullable private Vec3 anchor;
        private long nextSearchAt = -1;
        private long endsAt;
        private long nextParticleAt;
        private boolean finished;

        BottomForageGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!canSwimNormally() || !(level() instanceof ServerLevel)) {
                return false;
            }
            long now = level().getGameTime();
            if (nextSearchAt < 0) {
                nextSearchAt = now + random.nextInt(FORAGE_SEARCH_INTERVAL);
            }
            if (now < nextSearchAt) {
                return false;
            }
            nextSearchAt = now + FORAGE_SEARCH_INTERVAL;
            return random.nextFloat() < FORAGE_SEARCH_CHANCE && findSite();
        }

        private boolean findSite() {
            BlockPos origin = blockPosition();
            int pathsTried = 0;
            for (int attempt = 0; attempt < FORAGE_ATTEMPTS; attempt++) {
                BlockPos column = attempt == 0 ? origin : RiverbedSwimmingGoal.sampleColumn(random, origin, FORAGE_RADIUS);
                BlockPos candidate = RiverbedSwimmingGoal.riverbedBelow(level(), column, FORAGE_RADIUS);
                if (candidate == null
                        || Vec3.atBottomCenterOf(candidate.above()).distanceToSqr(position()) > FORAGE_RADIUS * FORAGE_RADIUS
                        || !validForageBed(candidate)) {
                    continue;
                }
                if (nearBed(candidate)) {
                    bed = candidate;
                    approach = null;
                    return true;
                }
                Path path = getNavigation().createPath(candidate.above(), 0);
                if (path != null && path.canReach()) {
                    bed = candidate;
                    approach = path;
                    return true;
                }
                if (++pathsTried >= FORAGE_PATH_ATTEMPTS) {
                    break;
                }
            }
            return false;
        }

        @Override
        public void start() {
            finished = false;
            long now = level().getGameTime();
            endsAt = now + MAX_APPROACH_TICKS;
            if (approach == null) {
                beginForaging(now);
            } else {
                finished = !getNavigation().moveTo(approach, CRUISE_SPEED);
            }
        }

        @Override
        public boolean canContinueToUse() {
            return !finished && bed != null && canSwimNormally() && level().getGameTime() < endsAt
                    && validForageBed(bed) && (anchor == null || anchor.distanceToSqr(position()) <= MAX_DRIFT * MAX_DRIFT);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (!canContinueToUse()) {
                finished = true;
                if (motion() == Motion.FORAGE) {
                    setMotion(Motion.SWIM);
                }
                return;
            }
            long now = level().getGameTime();
            if (anchor == null) {
                if (nearBed(bed)) {
                    beginForaging(now);
                } else if (getNavigation().isDone()) {
                    // The swim navigator considers a node reached above its center. Finish the descent to the substrate.
                    Vec3 destination = Vec3.atBottomCenterOf(bed.above()).add(0, 0.09, 0);
                    Vec3 offset = destination.subtract(position());
                    if (offset.lengthSqr() <= 4.0 && level().noCollision(Catfish.this,
                            getBoundingBox().expandTowards(offset))) {
                        setDeltaMovement(offset.scale(0.18));
                    } else {
                        finished = true;
                    }
                }
                return;
            }
            if (now >= nextParticleAt) {
                emitSediment((ServerLevel) level(), bed);
                nextParticleAt = now + PARTICLE_INTERVAL;
            }
        }

        private boolean nearBed(BlockPos floor) {
            Vec3 offset = position().subtract(Vec3.atBottomCenterOf(floor.above()));
            return offset.horizontalDistanceSqr() <= 0.55 * 0.55 && offset.y >= -0.125 && offset.y <= 0.40;
        }

        private void beginForaging(long now) {
            Vec3 toCenter = Vec3.atCenterOf(bed).subtract(position());
            float yaw = toCenter.horizontalDistanceSqr() < 0.02 ? getYRot()
                    : (float) (Mth.atan2(toCenter.z, toCenter.x) * Mth.RAD_TO_DEG) - 90.0F;
            Vec3 mouth = position().add(Vec3.directionFromRotation(0, yaw).scale(MOUTH_OFFSET));
            BlockPos mouthBed = BlockPos.containing(mouth.x, bed.getY(), mouth.z);
            if (!validForageBed(mouthBed)) {
                finished = true;
                return;
            }
            bed = mouthBed;
            anchor = position();
            endsAt = now + random.nextIntBetweenInclusive(MIN_FORAGE_TICKS, MAX_FORAGE_TICKS);
            nextParticleAt = now;
            getNavigation().stop();
            setDeltaMovement(Vec3.ZERO);
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
            setXRot(0);
            setMotion(Motion.FORAGE);
        }

        @Override
        public void stop() {
            nextSearchAt = level().getGameTime() + (anchor == null ? FORAGE_SEARCH_INTERVAL : FORAGE_COOLDOWN);
            bed = null;
            approach = null;
            anchor = null;
            getNavigation().stop();
            if (motion() == Motion.FORAGE) {
                setMotion(Motion.SWIM);
            }
        }
    }

    private void emitSediment(ServerLevel level, BlockPos bed) {
        var state = level.getBlockState(bed);
        var particle = new BlockParticleOption(ParticleTypes.BLOCK, state);
        Vec3 forward = Vec3.directionFromRotation(0, getYRot());
        Vec3 mouth = position().add(forward.scale(MOUTH_OFFSET));
        double surface = bed.getY() + state.getCollisionShape(level, bed).max(Direction.Axis.Y);
        double y = Mth.clamp(mouth.y + 0.06, surface + 0.04, surface + 0.19);
        Vec3 side = new Vec3(forward.z, 0, -forward.x).scale(0.09);
        int count = random.nextIntBetweenInclusive(8, 12);
        level.sendParticles(particle, mouth.x + side.x, y, mouth.z + side.z, count / 2, 0.06, 0.045, 0.06, 0.025);
        level.sendParticles(particle, mouth.x - side.x, y, mouth.z - side.z, count - count / 2, 0.06, 0.045, 0.06, 0.025);
    }

    public enum Motion {
        SWIM,
        FORAGE,
        FLEE
    }
}
