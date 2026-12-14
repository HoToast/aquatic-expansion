package aquaticexpansion.entity.fish;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.worldgen.HairtailSpawns;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.ai.util.RandomPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

public final class Hairtail extends AbstractSchoolingMarineFish {
    public static final float WIDTH = 7.0F / 16.0F;
    public static final float HEIGHT = 14.0F / 16.0F;
    public static final int SWIM_CYCLE_TICKS = 24;
    public static final int FLEE_CYCLE_TICKS = 12;

    private static final int MAX_OXYGEN = 300;
    private static final int DAMAGE_INTERVAL = 20;
    private static final int FLEE_TICKS = 40;
    private static final float FLEE_BLEND_STEP = 1.0F / 3.0F;
    private static final int CRUISE_VERTICAL_RANGE = 1;
    private static final String OXYGEN_TAG = "HairtailOxygen";
    private static final ResourceKey<DamageType> SHALLOW_DROWNING = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "hairtail_shallow_drowning"));
    private static final EntityDataAccessor<Boolean> FLEEING =
            SynchedEntityData.defineId(Hairtail.class, EntityDataSerializers.BOOLEAN);

    // Below zero, count toward the next damage pulse using vanilla's air-counter convention.
    private int oxygen = MAX_OXYGEN;
    @Nullable
    private WaterFleeGoal.Threat personalThreat;
    private float previousSwimPhase;
    private float swimPhase;
    private float previousFleeBlend;
    private float fleeBlend;

    public Hairtail(EntityType<? extends Hairtail> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 8.0).add(Attributes.MOVEMENT_SPEED, 0.45);
    }

    public static boolean checkSpawnRules(EntityType<Hairtail> type, LevelAccessor level, MobSpawnType reason,
                                          BlockPos pos, RandomSource random) {
        if ((reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION)
                && !HairtailSpawns.allowsPosition(level, pos)) {
            return false;
        }
        return WaterColumn.isDeep(level, pos);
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
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            previousFleeBlend = fleeBlend;
            float target = isFleeing() && isInWater() && isAlive() && !isNoAi() ? 1.0F : 0.0F;
            fleeBlend = Mth.approach(fleeBlend, target, FLEE_BLEND_STEP);

            previousSwimPhase = swimPhase;
            swimPhase += Mth.lerp(fleeBlend, 1.0F / SWIM_CYCLE_TICKS, 1.0F / FLEE_CYCLE_TICKS);
            if (swimPhase >= 1.0F) {
                swimPhase -= 1.0F;
                previousSwimPhase -= 1.0F;
            }
        }
    }

    public float swimAnimationPhase(float partialTick) {
        return Mth.positiveModulo(Mth.lerp(partialTick, previousSwimPhase, swimPhase), 1.0F);
    }

    public float fleeAnimationBlend(float partialTick) {
        return Mth.lerp(partialTick, previousFleeBlend, fleeBlend);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new WaterFleeGoal(this, CRUISE_SPEED_MODIFIER, 1.25, this::activeThreat,
                fleeing -> entityData.set(FLEEING, fleeing)));
    }

    @Override
    protected Goal createCruiseGoal() {
        return new RandomSwimmingGoal(this, CRUISE_SPEED_MODIFIER, 40) {
            @Nullable
            @Override
            protected Vec3 getPosition() {
                if (!isInWater()) {
                    return null;
                }
                BlockPos origin = blockPosition();
                boolean stayDeep = WaterColumn.isDeep(level(), origin);
                return RandomPos.generateRandomPos(() -> {
                    BlockPos target = origin.offset(getRandom().nextIntBetweenInclusive(-8, 8), 0,
                            getRandom().nextIntBetweenInclusive(-8, 8));
                    return !target.equals(origin) && level().getFluidState(target).is(FluidTags.WATER)
                            && (!stayDeep || WaterColumn.isDeep(level(), target)) ? target : null;
                }, pos -> 0.0);
            }
        };
    }

    @Override
    protected boolean canFollowSchoolLeader(AbstractSchoolingMarineFish leader) {
        return leader instanceof Hairtail hairtail && hairtail.activeThreat() == null
                && Math.abs(leader.blockPosition().getY() - blockPosition().getY()) <= CRUISE_VERTICAL_RANGE;
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WaterBoundPathNavigation(this, level) {
            @Override
            public boolean moveTo(@Nullable Path path, double speed) {
                if (path != null && !isFleeing() && !isCruisePath(path)) {
                    stop();
                    return false;
                }
                return super.moveTo(path, speed);
            }
        };
    }

    private boolean isCruisePath(Path path) {
        BlockPos origin = blockPosition();
        boolean stayDeep = WaterColumn.isDeep(level(), origin);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
            Node node = path.getNode(i);
            if (Math.abs(node.y - origin.getY()) > CRUISE_VERTICAL_RANGE
                    || (stayDeep && !WaterColumn.isDeep(level(), cursor.set(node.x, node.y, node.z)))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean hurt(DamageSource damage, float amount) {
        boolean wasHurt = super.hurt(damage, amount);
        if (wasHurt && !level().isClientSide && isAlive()) {
            Entity attacker = damage.getEntity();
            Vec3 source = attacker == null ? damage.getSourcePosition() : attacker.position();
            if (source != null) {
                personalThreat = new WaterFleeGoal.Threat(source, level().getGameTime() + FLEE_TICKS);
            }
        }
        return wasHurt;
    }

    @Nullable
    private WaterFleeGoal.Threat activeThreat() {
        return personalThreat != null && personalThreat.expiresAt() > level().getGameTime() ? personalThreat : null;
    }

    @Override
    public void baseTick() {
        super.baseTick();
        if (level().isClientSide || !isAlive() || !isInWater()) {
            return;
        }

        if (WaterColumn.isDeep(level(), blockPosition())) {
            oxygen = Math.min(MAX_OXYGEN, increaseAirSupply(Math.max(0, oxygen)));
        } else if (--oxygen <= -DAMAGE_INTERVAL) {
            oxygen = 0;
            hurt(new DamageSource(level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(SHALLOW_DROWNING)), 2.0F);
        }
    }

    @Override
    public int getMaxSpawnClusterSize() {
        return HairtailSpawns.MAX_PACK;
    }

    @Override
    public ItemStack getBucketItemStack() {
        return ModItems.HAIRTAIL_BUCKET.get().getDefaultInstance();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt(OXYGEN_TAG, oxygen);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        readOxygen(tag);
    }

    @Override
    public void saveToBucketTag(ItemStack bucket) {
        super.saveToBucketTag(bucket);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, bucket, tag -> tag.putInt(OXYGEN_TAG, oxygen));
    }

    @Override
    public void loadFromBucketTag(CompoundTag tag) {
        super.loadFromBucketTag(tag);
        readOxygen(tag);
    }

    private void readOxygen(CompoundTag tag) {
        oxygen = tag.contains(OXYGEN_TAG, Tag.TAG_ANY_NUMERIC)
                ? Mth.clamp(tag.getInt(OXYGEN_TAG), 1 - DAMAGE_INTERVAL, MAX_OXYGEN) : MAX_OXYGEN;
    }
}

