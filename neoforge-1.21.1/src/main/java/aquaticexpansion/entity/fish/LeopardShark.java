package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;

public final class LeopardShark extends AbstractSharkEntity implements Bucketable {
    public static final String ID = "leopard_shark";
    public static final float WIDTH = 1.12F;
    public static final float HEIGHT = 0.48F;

    private static final TagKey<EntityType<?>> PREY = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "leopard_shark_prey"));
    private static final double PREY_RANGE = 12.0;
    private static final HuntSettings HUNT = new HuntSettings(PREY, PREY_RANGE, 20, 1.0F, 1.3, 1.45, 160, 20, 20, 18.0);
    private static final double BITE_DAMAGE = 4.0;
    private static final double CRUISE_SPEED_MODIFIER = 1.0;
    private static final int FLEE_TICKS = 100;
    private static final byte BITE_EVENT = 64;

    @Nullable
    private WaterFleeGoal.Threat threat;
    private boolean fromBucket;
    private long nextBiteTick;
    private long biteImpactTick = -1;
    @Nullable private Entity biteTarget;
    private float turnBlend;
    private float chaseBlend;
    private double swimCycles;
    private int clientBiteStartedAt = Integer.MIN_VALUE;

    public LeopardShark(EntityType<? extends LeopardShark> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.5)
                .add(Attributes.FOLLOW_RANGE, 18.0 + SWIM_PATH_PADDING)
                .add(Attributes.ATTACK_DAMAGE, BITE_DAMAGE);
    }

    @Override
    public boolean fromBucket() {
        return fromBucket;
    }

    @Override
    public void setFromBucket(boolean fromBucket) {
        this.fromBucket = fromBucket;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return super.requiresCustomPersistence() || fromBucket();
    }

    @Override
    public boolean removeWhenFarAway(double distanceSquared) {
        return !fromBucket() && super.removeWhenFarAway(distanceSquared);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("FromBucket", fromBucket());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setFromBucket(tag.getBoolean("FromBucket"));
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        return Bucketable.bucketMobPickup(player, hand, this).orElseGet(() -> super.mobInteract(player, hand));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void saveToBucketTag(ItemStack bucket) {
        Bucketable.saveDefaultDataToBucketTag(this, bucket);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void loadFromBucketTag(CompoundTag tag) {
        Bucketable.loadDefaultDataFromBucketTag(this, tag);
    }

    @Override
    public ItemStack getBucketItemStack() {
        return ModItems.LEOPARD_SHARK_BUCKET.get().getDefaultInstance();
    }

    @Override
    public SoundEvent getPickupSound() {
        return SoundEvents.BUCKET_FILL_FISH;
    }

    public static boolean checkSpawnRules(EntityType<LeopardShark> type, LevelAccessor level,
                                          MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION) {
            var biome = level.getBiome(pos);
            if (!biome.is(Biomes.OCEAN) && !biome.is(Biomes.LUKEWARM_OCEAN) && !biome.is(Biomes.WARM_OCEAN)) {
                return false;
            }
        }
        return level.getFluidState(pos).is(FluidTags.WATER)
                && level.getFluidState(pos.above()).is(FluidTags.WATER)
                && level.getFluidState(pos.below()).is(FluidTags.WATER)
                && level.noCollision(type.getDimensions().makeBoundingBox(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new WaterFleeGoal(this, CRUISE_SPEED_MODIFIER, 1.4, this::activeThreat,
                fleeing -> setMotion(fleeing ? Motion.FLEE : Motion.SWIM)));
        addPredationGoal(1, HUNT);
        goalSelector.addGoal(2, new RandomSwimmingGoal(this, CRUISE_SPEED_MODIFIER, 16) {
            @Override
            protected Vec3 getPosition() {
                Vec3 candidate = super.getPosition();
                if (candidate == null || !isInWater() || random.nextInt(4) == 0) return candidate;
                BlockPos pos = BlockPos.containing(candidate);
                // Pick a point above the first solid floor. Let water navigation choose the route.
                for (int depth = 1; depth <= 12; depth++) {
                    BlockPos below = pos.below(depth);
                    if (!level().getBlockState(below).getCollisionShape(level(), below).isEmpty()) {
                        BlockPos destination = below.above(2 + random.nextInt(3));
                        if (destination.getY() < pos.getY()
                                && level().getFluidState(destination).is(FluidTags.WATER)
                                && level().noCollision(getType().getDimensions().makeBoundingBox(destination.getX() + 0.5,
                                        destination.getY(), destination.getZ() + 0.5))) {
                            return Vec3.atBottomCenterOf(destination);
                        }
                        break;
                    }
                    if (!level().getFluidState(below).is(FluidTags.WATER)) break;
                }
                return candidate;
            }
        });
    }

    @Override
    protected boolean isAllowedPrey(LivingEntity prey) {
        return activeThreat() == null && !(prey instanceof Player);
    }

    @Override
    protected boolean isWithinPredationBiteRange(LivingEntity target, double reach) {
        return target.getBoundingBox().distanceToSqr(getBoundingBox().getCenter()) <= reach * reach;
    }

    @Override
    protected int predationKillCooldownTicks() {
        return 40 * 20;
    }

    @Override
    protected int predationBiteLimit() {
        return Integer.MAX_VALUE;
    }

    @Override
    protected boolean tryBite(Entity target) {
        long now = level().getGameTime();
        if (now >= nextBiteTick && biteTarget == null) {
            // Brake before closing the jaws rather than swimming through a spiny prey's body.
            getNavigation().stop();
            setDeltaMovement(getDeltaMovement().scale(0.25));
            biteTarget = target;
            biteImpactTick = now + 5;
            nextBiteTick = now + 20;
            level().broadcastEntityEvent(this, BITE_EVENT);
        }
        if (target != biteTarget || now != biteImpactTick) return false;
        biteTarget = null;
        return doHurtTarget(target);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            float turn = Mth.clamp(Mth.wrapDegrees(getYRot() - yRotO) / 8.0F, -1.0F, 1.0F);
            turnBlend = Mth.lerp(0.25F, turnBlend, turn);
            boolean fast = motion() == Motion.PREDATE || motion() == Motion.FLEE;
            chaseBlend = Mth.approach(chaseBlend, fast ? 1 : 0, 0.25F);
            swimCycles += Mth.lerp(chaseBlend, 1.0F / 28, 1.0F / 16);
        } else if (biteTarget != null && (getTarget() != biteTarget || level().getGameTime() >= biteImpactTick)) {
            biteTarget = null;
        }
    }

    public float turnBlend() { return turnBlend; }
    public float chaseBlend() { return chaseBlend; }
    public float swimPhase(float partialTick) {
        return (float)((swimCycles + partialTick * Mth.lerp(chaseBlend, 1.0F / 28, 1.0F / 16)) % 1.0);
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == BITE_EVENT) {
            clientBiteStartedAt = tickCount;
        } else {
            super.handleEntityEvent(event);
        }
    }

    public float biteAnimationTicks(float ageInTicks) {
        return ageInTicks - clientBiteStartedAt;
    }

    @Override
    public boolean hurt(DamageSource source, float damage) {
        if (!super.hurt(source, damage)) {
            return false;
        }
        if (!level().isClientSide && isAlive()) {
            threat = new WaterFleeGoal.Threat(PredatorAvoidance.damageOrigin(this, source),
                    level().getGameTime() + FLEE_TICKS);
            setTarget(null);
            getNavigation().stop();
        }
        return true;
    }

    @Nullable
    private WaterFleeGoal.Threat activeThreat() {
        if (threat != null && level().getGameTime() >= threat.expiresAt()) {
            threat = null;
        }
        return threat;
    }
}
