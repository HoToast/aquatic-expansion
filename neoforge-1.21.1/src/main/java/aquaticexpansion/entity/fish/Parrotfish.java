package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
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
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class Parrotfish extends AbstractBreedableMarineFish {
    public static final String ID = "parrotfish";
    public static final List<String> VARIANTS = List.of("quoys", "bluebarred", "dusky");
    public static final float WIDTH = 0.65F;
    public static final float HEIGHT = 0.30F;
    public static final String DIGESTION_TICKS_TAG = "DigestionTicks";
    private static final String FORAGE_COOLDOWN_TAG = "ForageCooldown";
    private static final TagKey<Block> FORAGE_BLOCKS = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "parrotfish_foraging_blocks"));
    private static final TagKey<Item> BREEDING_FOOD = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "parrotfish_breeding_food"));

    private static final double MAX_HEALTH = 10.0;
    private static final double BASE_SPEED = 0.30;
    private static final double CRUISE_SPEED = 1.0;
    private static final double FLEE_SPEED = 1.60;
    private static final int FLEE_TICKS = 100;
    private static final int MIN_FORAGE_COOLDOWN = 60 * 20;
    private static final int MAX_FORAGE_COOLDOWN = 120 * 20;
    private static final int MIN_RETRY_TICKS = 100;
    private static final int MAX_RETRY_TICKS = 200;
    private static final int MIN_FORAGE_TICKS = 3 * 20;
    private static final int MAX_FORAGE_TICKS = 5 * 20;
    private static final int MIN_DIGESTION_TICKS = 15 * 20;
    private static final int MAX_DIGESTION_TICKS = 45 * 20;
    private static final int FORAGE_RADIUS = 8;
    private static final int MAX_PATH_TRIES = 8;
    private static final int MAX_APPROACH_TICKS = 240;
    private static final int PARTICLE_INTERVAL = 5;
    private static final double MAX_FORAGE_DRIFT = 0.40;

    @Nullable private WaterFleeGoal.Threat threat;
    @Nullable private ForageSite lastReefSite;
    private CoralForageGoal forageGoal;
    private int forageCooldown = random.nextIntBetweenInclusive(MIN_FORAGE_COOLDOWN, MAX_FORAGE_COOLDOWN);
    private int digestionTicks;

    public Parrotfish(EntityType<? extends Parrotfish> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, MAX_HEALTH).add(Attributes.MOVEMENT_SPEED, BASE_SPEED);
    }

    public static boolean checkSpawnRules(EntityType<Parrotfish> type, LevelAccessor level, MobSpawnType reason,
                                          BlockPos pos, RandomSource random) {
        if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) {
            return true;
        }
        var biome = level.getBiome(pos);
        return (biome.is(Biomes.WARM_OCEAN) || biome.is(Biomes.LUKEWARM_OCEAN) || biome.is(Biomes.DEEP_LUKEWARM_OCEAN))
                && level.getFluidState(pos).is(FluidTags.WATER)
                && WaterAnimal.checkSurfaceWaterAnimalSpawnRules(type, level, reason, pos, random);
    }

    @Override
    protected List<String> variants() {
        return VARIANTS;
    }

    @Override
    protected boolean isSpeciesBreedingFood(ItemStack stack) {
        return stack.is(BREEDING_FOOD);
    }

    @Override
    public ItemStack getBucketItemStack() {
        return new ItemStack(ModItems.PARROTFISH_BUCKET.get());
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new WaterFleeGoal(this, CRUISE_SPEED, FLEE_SPEED, this::activeThreat,
                running -> setMotion(running ? Motion.FLEE : Motion.SWIM)));
        forageGoal = new CoralForageGoal();
        goalSelector.addGoal(2, forageGoal);
        goalSelector.addGoal(3, new RandomSwimmingGoal(this, CRUISE_SPEED, 40) {
            @Override
            @Nullable
            protected Vec3 getPosition() {
                if (lastReefSite != null && random.nextInt(3) == 0 && lastReefSite.isAvailable(level())) {
                    BlockPos water = lastReefSite.water().offset(random.nextIntBetweenInclusive(-2, 2),
                            random.nextIntBetweenInclusive(0, 2), random.nextIntBetweenInclusive(-2, 2));
                    Vec3 destination = Vec3.atBottomCenterOf(water);
                    double distance = distanceToSqr(destination);
                    if (distance > 1.0 && distance <= FORAGE_RADIUS * FORAGE_RADIUS && swimmable(water)) {
                        return destination;
                    }
                }
                return super.getPosition();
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
    protected boolean canBreedInCurrentState() {
        return activeThreat() == null && super.canBreedInCurrentState();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        float before = getHealth() + getAbsorptionAmount();
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && !isNoAi() && getHealth() + getAbsorptionAmount() < before) {
            forageGoal.stop();
            if (isAlive() && isInWater()) {
                threat = new WaterFleeGoal.Threat(PredatorAvoidance.damageOrigin(this, source),
                        level().getGameTime() + FLEE_TICKS);
                getNavigation().stop();
                setMotion(Motion.FLEE);
            }
        }
        return hurt;
    }

    @Override
    public void tick() {
        // The clocks advance for a ticking fish regardless of which goals run that tick.
        if (level() instanceof ServerLevel server && isAlive()) {
            if (forageCooldown > 0) {
                --forageCooldown;
            }
            if (digestionTicks > 0 && --digestionTicks == 0) {
                dropDroppings(server);
            }
        }
        super.tick();
    }

    private void dropDroppings(ServerLevel server) {
        Vec3 position = new Vec3(getX(), getY(0.25), getZ())
                .subtract(Vec3.directionFromRotation(0, getYRot()).scale(0.30 * getScale()));
        ItemEntity item = new ItemEntity(server, position.x, position.y, position.z,
                new ItemStack(ModItems.PARROTFISH_DROPPINGS.get()));
        item.setDefaultPickUpDelay();
        server.addFreshEntity(item);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        saveTimers(tag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        loadTimers(tag);
    }

    @Override
    public void saveToBucketTag(ItemStack bucket) {
        super.saveToBucketTag(bucket);
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA, bucket, this::saveTimers);
    }

    @Override
    public void loadFromBucketTag(CompoundTag tag) {
        super.loadFromBucketTag(tag);
        loadTimers(tag);
    }

    private void saveTimers(CompoundTag tag) {
        boolean foraging = forageGoal != null && forageGoal.site != null;
        tag.putInt(FORAGE_COOLDOWN_TAG, foraging ? Math.max(forageCooldown, MIN_RETRY_TICKS) : forageCooldown);
        tag.putInt(DIGESTION_TICKS_TAG, digestionTicks);
    }

    private void loadTimers(CompoundTag tag) {
        if (tag.contains(FORAGE_COOLDOWN_TAG, Tag.TAG_ANY_NUMERIC)) {
            forageCooldown = Mth.clamp(tag.getInt(FORAGE_COOLDOWN_TAG), 0, MAX_FORAGE_COOLDOWN);
        }
        digestionTicks = Mth.clamp(tag.getInt(DIGESTION_TICKS_TAG), 0, MAX_DIGESTION_TICKS);
    }

    private boolean swimmable(BlockPos pos) {
        return level().hasChunkAt(pos) && level().getFluidState(pos).is(FluidTags.WATER)
                && level().getBlockState(pos).isPathfindable(PathComputationType.WATER);
    }

    private boolean canReachSurface(ForageSite target) {
        Vec3 center = getBoundingBox().getCenter();
        double reach = 0.10 + 0.45 * getScale();
        if (center.distanceToSqr(target.contact()) > reach * reach) {
            return false;
        }
        var hit = level().clip(new ClipContext(center, target.contact().relative(target.face(), -0.02),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(target.block())
                && hit.getDirection() == target.face();
    }

    private boolean alignWithSurface(ForageSite target) {
        double clearance = target.face().getAxis().isVertical() ? getBbHeight() : getBbWidth();
        Vec3 center = getBoundingBox().getCenter();
        Vec3 destination = target.contact().relative(target.face(), clearance * 0.5 + 0.08);
        Vec3 offset = destination.subtract(center);
        if (offset.lengthSqr() > 1.0 || level().clip(new ClipContext(center, destination,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) {
            return false;
        }
        // Water navigation can reach its last node before the beak reaches the coral face.
        faceSurface(target);
        setDeltaMovement(getDeltaMovement().scale(0.5).add(offset.scale(0.08)));
        return true;
    }

    private void faceSurface(ForageSite target) {
        Vec3 contact = target.contact();
        Vec3 offset = contact.subtract(position());
        if (offset.horizontalDistanceSqr() > 1.0E-5) {
            float yaw = (float) (Mth.atan2(offset.z, offset.x) * Mth.RAD_TO_DEG) - 90.0F;
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
        }
        getLookControl().setLookAt(contact.x, contact.y + getEyeY() - getY(0.5), contact.z, 30, 85);
    }

    private record ForageSite(BlockPos block, Direction face, Vec3 contact) {
        BlockPos water() {
            return block.relative(face);
        }

        boolean isAvailable(Level level) {
            BlockPos adjacent = water();
            return level.hasChunkAt(block) && level.hasChunkAt(adjacent)
                    && level.getBlockState(block).is(FORAGE_BLOCKS)
                    && level.getFluidState(adjacent).is(FluidTags.WATER)
                    && level.getBlockState(adjacent).isPathfindable(PathComputationType.WATER);
        }
    }

    private final class CoralForageGoal extends Goal {
        @Nullable private ForageSite site;
        @Nullable private Path approach;
        @Nullable private Vec3 anchor;
        private long endsAt;
        private long startedBitingAt;

        CoralForageGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!canForage() || forageCooldown != 0 || digestionTicks != 0) {
                return false;
            }
            scheduleRetry();
            return findSite();
        }

        private boolean canForage() {
            return isAlive() && !isNoAi() && isInWater() && !isInLove() && activeThreat() == null;
        }

        private boolean findSite() {
            int pathsTried = 0;
            for (BlockPos block : BlockPos.withinManhattan(blockPosition(), FORAGE_RADIUS, FORAGE_RADIUS, FORAGE_RADIUS)) {
                if (block.distToCenterSqr(getX(), getY(0.5), getZ()) > FORAGE_RADIUS * FORAGE_RADIUS
                        || !level().hasChunkAt(block) || !level().getBlockState(block).is(FORAGE_BLOCKS)) {
                    continue;
                }
                BlockPos coral = block.immutable();
                var faces = Arrays.stream(Direction.values())
                        .map(face -> new ForageSite(coral, face, Vec3.atCenterOf(coral).relative(face, 0.5)))
                        .filter(site -> site.isAvailable(level()))
                        .sorted(Comparator.comparingDouble(site -> distanceToSqr(site.contact())))
                        .toList();
                for (ForageSite candidate : faces) {
                    if (canReachSurface(candidate)) {
                        site = candidate;
                        approach = null;
                        return true;
                    }
                    Path path = getNavigation().createPath(candidate.water(), 0);
                    if (path != null && path.canReach()) {
                        site = candidate;
                        approach = path;
                        return true;
                    }
                    if (++pathsTried == MAX_PATH_TRIES) {
                        return false;
                    }
                }
            }
            return false;
        }

        @Override
        public void start() {
            endsAt = level().getGameTime() + MAX_APPROACH_TICKS;
            if (approach != null && !getNavigation().moveTo(approach, CRUISE_SPEED)) {
                stop();
            }
        }

        @Override
        public boolean canContinueToUse() {
            return site != null && canForage() && site.isAvailable(level());
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (!canContinueToUse()) {
                stop();
                return;
            }
            long now = level().getGameTime();
            if (anchor == null) {
                if (canReachSurface(site)) {
                    anchor = position();
                    startedBitingAt = now;
                    endsAt = now + random.nextIntBetweenInclusive(MIN_FORAGE_TICKS, MAX_FORAGE_TICKS);
                    getNavigation().stop();
                    setMotion(Motion.FORAGE);
                } else {
                    if (now >= endsAt || getNavigation().isDone() && !alignWithSurface(site)) {
                        stop();
                    }
                    return;
                }
            }
            if (anchor.distanceToSqr(position()) > MAX_FORAGE_DRIFT * MAX_FORAGE_DRIFT || !canReachSurface(site)) {
                stop();
                return;
            }
            if (now >= endsAt) {
                lastReefSite = site;
                digestionTicks = random.nextIntBetweenInclusive(MIN_DIGESTION_TICKS, MAX_DIGESTION_TICKS);
                forageCooldown = random.nextIntBetweenInclusive(MIN_FORAGE_COOLDOWN, MAX_FORAGE_COOLDOWN);
                stop();
                return;
            }
            faceSurface(site);
            setDeltaMovement(getDeltaMovement().scale(0.35));
            if ((now - startedBitingAt) % PARTICLE_INTERVAL == 0) {
                Vec3 point = site.contact().relative(site.face(), 0.06);
                var particle = new BlockParticleOption(ParticleTypes.BLOCK, level().getBlockState(site.block()));
                ((ServerLevel) level()).sendParticles(particle, point.x, point.y, point.z,
                        random.nextIntBetweenInclusive(4, 6), 0.06, 0.06, 0.06, 0.015);
            }
        }

        @Override
        public void stop() {
            if (site == null) {
                return;
            }
            site = null;
            approach = null;
            anchor = null;
            getNavigation().stop();
            if (motion() == Motion.FORAGE) {
                setMotion(Motion.SWIM);
            }
            if (digestionTicks == 0) {
                scheduleRetry();
            }
        }

        private void scheduleRetry() {
            forageCooldown = random.nextIntBetweenInclusive(MIN_RETRY_TICKS, MAX_RETRY_TICKS);
        }
    }
}
