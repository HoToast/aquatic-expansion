package aquaticexpansion.entity.fish;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;

import aquaticexpansion.registry.ModItems;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;

public abstract class AbstractBreedableMarineFish extends AbstractBucketableMarineFish implements FishBreeding.Participant {
    private static final String VARIANT_TAG = "Variant";
    private static final Motion[] MOTIONS = Motion.values();
    private static final EntityDataAccessor<String> VARIANT =
            SynchedEntityData.defineId(AbstractBreedableMarineFish.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> BABY =
            SynchedEntityData.defineId(AbstractBreedableMarineFish.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> MOTION =
            SynchedEntityData.defineId(AbstractBreedableMarineFish.class, EntityDataSerializers.BYTE);

    private FishBreeding breeding;
    private int clientMotionStartedAt;

    protected AbstractBreedableMarineFish(EntityType<? extends AbstractBreedableMarineFish> type, Level level) {
        super(type, level);
    }

    protected abstract List<String> variants();

    // Age and bucket data remain available even when a species no longer breeds.
    protected boolean supportsBreeding() {
        return true;
    }

    protected final boolean isBreedingFood(ItemStack stack) {
        return supportsBreeding() && (stack.is(ModItems.FISH_FOOD.get()) || isSpeciesBreedingFood(stack));
    }

    protected boolean isSpeciesBreedingFood(ItemStack stack) {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, variants().get(0));
        builder.define(BABY, false);
        breeding = new FishBreeding(this, BABY);
        builder.define(MOTION, (byte) Motion.SWIM.ordinal());
    }

    public final String variantId() {
        return entityData.get(VARIANT);
    }

    final void setVariant(String variant) {
        entityData.set(VARIANT, variants().contains(variant) ? variant : variants().get(0));
    }

    public final Motion motion() {
        return MOTIONS[entityData.get(MOTION)];
    }

    public final float motionTicks(float ageInTicks) {
        return Math.max(0, ageInTicks - clientMotionStartedAt);
    }

    protected final void setMotion(Motion motion) {
        entityData.set(MOTION, (byte) motion.ordinal());
    }

    @Override
    public boolean isBaby() {
        return entityData.get(BABY);
    }

    @Override
    public void setBaby(boolean baby) {
        breeding.setBaby(baby);
    }

    @Override
    public final FishBreeding aquaticExpansion$breeding() {
        return breeding;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (BABY.equals(key)) {
            refreshDimensions();
        } else if (MOTION.equals(key) && level().isClientSide) {
            clientMotionStartedAt = tickCount;
        }
    }

    @Nullable
    @Override
    @SuppressWarnings("deprecation") // Called by the Forge spawn pipeline.
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                       @Nullable SpawnGroupData group) {
        if (reason != MobSpawnType.BUCKET && reason != MobSpawnType.BREEDING) {
            selectRandomVariant();
        }
        return super.finalizeSpawn(level, difficulty, reason, group);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        if (supportsBreeding()) goalSelector.addGoal(1, breeding);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        breeding.updateAge();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        return breeding.feed(player, hand, super.mobInteract(player, hand));
    }

    protected final boolean isInLove() {
        return breeding.inLove();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString(VARIANT_TAG, variantId());
        breeding.save(tag, false);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setVariant(tag.getString(VARIANT_TAG));
        breeding.load(tag, false);
    }

    @Override
    public void saveToBucketTag(ItemStack bucket) {
        super.saveToBucketTag(bucket);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, bucket, tag -> {
            tag.putString(VARIANT_TAG, variantId());
            breeding.save(tag, true);
        });
    }

    @Override
    public void loadFromBucketTag(CompoundTag tag) {
        super.loadFromBucketTag(tag);
        String storedVariant = getStoredVariant(tag, variants());
        if (storedVariant == null) {
            selectRandomVariant();
        } else {
            setVariant(storedVariant);
        }
        breeding.load(tag, true);
    }

    protected void selectRandomVariant() {
        setVariant(variants().get(getRandom().nextInt(variants().size())));
    }

    @Nullable
    public static String getStoredVariant(@Nullable CompoundTag tag, List<String> variants) {
        if (tag == null) {
            return null;
        }
        String variant = tag.getString(VARIANT_TAG);
        return variants.contains(variant) ? variant : null;
    }

    protected boolean canGrowHere() {
        return true;
    }

    protected boolean inBreedingHabitat() {
        return isInWater();
    }

    protected boolean canBreedInCurrentState() {
        return motion() != Motion.FLEE;
    }

    public enum Motion {
        SWIM, DISPLACE, FLEE, AMBUSH, STRIKE, IDLE, FORAGE
    }
}

