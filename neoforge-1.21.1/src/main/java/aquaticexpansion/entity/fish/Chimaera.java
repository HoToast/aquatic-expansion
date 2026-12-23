package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.Vec3;

public final class Chimaera extends AbstractMarineFish {
    public static final String ID = "chimaera";
    public static final float WIDTH = 1.0F;
    public static final float HEIGHT = 0.8F;
    public static final TagKey<Biome> MIDNIGHT_HABITAT = biomeTag("chimaera_midnight_habitat");
    public static final TagKey<Biome> DEEP_HABITAT = biomeTag("chimaera_deep_habitat");
    private static final int MAX_NATURAL_SPAWN_Y = 52;
    private static final int MIN_DEPTH = 11;
    private static final int OPEN_WATER_DEPTH = 24;
    private static final int FLOOR_SEARCH = 8;
    private static final int FLEE_TICKS = 100;
    private static final double FLEE_SPEED = 1.4;
    private static final EntityDataAccessor<Boolean> FLEEING =
            SynchedEntityData.defineId(Chimaera.class, EntityDataSerializers.BOOLEAN);

    @Nullable private WaterFleeGoal.Threat threat;
    private float fleeBlend;
    private float previousFleeBlend;
    private double swimCycles;
    private double previousSwimCycles;

    public Chimaera(EntityType<? extends Chimaera> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 16.0)
                .add(Attributes.MOVEMENT_SPEED, 0.35).add(Attributes.FOLLOW_RANGE, 16.0);
    }

    private static TagKey<Biome> biomeTag(String path) {
        return TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path));
    }

    public static boolean checkSpawnRules(EntityType<Chimaera> type, LevelAccessor level,
                                          MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) {
            return true;
        }
        var biome = level.getBiome(pos);
        if (pos.getY() > MAX_NATURAL_SPAWN_Y
                || (biome.is(MIDNIGHT_HABITAT) ? pos.getY() >= 0 : !biome.is(DEEP_HABITAT))) {
            return false;
        }
        int depth = level.getSeaLevel() - pos.getY();
        return depth >= MIN_DEPTH
                && water(level, pos) && water(level, pos.above()) && water(level, pos.below())
                && level.noCollision(type.getDimensions().makeBoundingBox(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5))
                && (depth >= OPEN_WATER_DEPTH || floorUnder(level, pos) != null);
    }

    private static boolean water(LevelAccessor level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    @Nullable
    private static BlockPos floorUnder(LevelAccessor level, BlockPos pos) {
        for (int i = 1; i <= FLOOR_SEARCH; i++) {
            BlockPos below = pos.below(i);
            if (below.getY() < level.getMinBuildHeight()) {
                return null;
            }
            if (level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
                return below;
            }
            if (!water(level, below)) {
                return null;
            }
        }
        return null;
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new WaterFleeGoal(this, 1.0, FLEE_SPEED,
                () -> threat != null && level().getGameTime() < threat.expiresAt() ? threat : null,
                fleeing -> entityData.set(FLEEING, fleeing)));
        goalSelector.addGoal(1, new RandomSwimmingGoal(this, 1.0, 24) {
            @Override
            protected Vec3 getPosition() {
                if (!isInWater()) {
                    return null;
                }
                Vec3 candidate = super.getPosition();
                if (candidate == null) {
                    return null;
                }
                BlockPos pos = BlockPos.containing(candidate);
                // Bias toward the ground when there is a usable water path above it.
                BlockPos floor = floorUnder(level(), pos);
                if (floor != null && random.nextFloat() < 0.65F) {
                    BlockPos lower = floor.above(2 + random.nextInt(4));
                    if (lower.getY() < pos.getY() && water(level(), lower)
                            && level().getBlockState(lower).isPathfindable(PathComputationType.WATER)
                            && level().noCollision(getDimensions(getPose())
                                    .makeBoundingBox(lower.getX() + 0.5, lower.getY(), lower.getZ() + 0.5))) {
                        candidate = Vec3.atBottomCenterOf(lower);
                    }
                }
                // If pushed into shallower water, still let the fish find a route downward.
                return candidate.y <= Math.max(getY() - 1.0, level().getSeaLevel() - MIN_DEPTH)
                        ? candidate : null;
            }

            @Override
            public boolean canContinueToUse() {
                return isInWater() && super.canContinueToUse();
            }
        });
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FLEEING, false);
    }

    @Override
    public boolean hurt(DamageSource damage, float amount) {
        boolean hit = super.hurt(damage, amount);
        if (hit && !level().isClientSide && isAlive()
                && (damage.getDirectEntity() != null || damage.getSourcePosition() != null)) {
            threat = new WaterFleeGoal.Threat(PredatorAvoidance.damageOrigin(this, damage),
                    level().getGameTime() + FLEE_TICKS);
        }
        return hit;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return false;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        return false;
    }

    @Override
    protected int getBaseExperienceReward() {
        return 0;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource damage) {
        return SoundEvents.COD_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.COD_DEATH;
    }

    @Override
    public void aiStep() {
        boolean grounded = onGround() && verticalCollision;
        super.aiStep();
        if (!level().isClientSide && grounded && isStranded() && !onGround()) {
            playSound(SoundEvents.COD_FLOP, getSoundVolume(), getVoicePitch());
        }
    }

    public boolean isFleeing() {
        return entityData.get(FLEEING);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            previousFleeBlend = fleeBlend;
            previousSwimCycles = swimCycles;
            fleeBlend = Mth.lerp(0.25F, fleeBlend, isFleeing() ? 1.0F : 0.0F);
            swimCycles += Mth.lerp(fleeBlend, 1.0F / 42.0F, 1.0F / 22.0F);
        }
    }

    public float fleeBlend(float partialTick) {
        return Mth.lerp(partialTick, previousFleeBlend, fleeBlend);
    }

    public float swimPhase(float partialTick) {
        double cycles = Mth.lerp(partialTick, previousSwimCycles, swimCycles);
        return (float) (cycles - Math.floor(cycles));
    }
}
