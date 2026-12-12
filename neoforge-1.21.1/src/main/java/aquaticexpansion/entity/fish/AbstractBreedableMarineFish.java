package aquaticexpansion.entity.fish;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;

import aquaticexpansion.registry.ModItems;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;

public abstract class AbstractBreedableMarineFish extends AbstractBucketableMarineFish {
    private static final int BREEDING_COOLDOWN = 6000;
    private static final int LOVE_DURATION = 600;
    private static final String VARIANT_TAG = "Variant";
    private static final String AGE_TAG = "Age";
    private static final Motion[] MOTIONS = Motion.values();
    private static final EntityDataAccessor<String> VARIANT =
            SynchedEntityData.defineId(AbstractBreedableMarineFish.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> BABY =
            SynchedEntityData.defineId(AbstractBreedableMarineFish.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> MOTION =
            SynchedEntityData.defineId(AbstractBreedableMarineFish.class, EntityDataSerializers.BYTE);

    // WaterAnimal is not an AgeableMob. Keep the same growth and cooldown lengths.
    private int age;
    private int loveTicks;
    private int clientMotionStartedAt;

    protected AbstractBreedableMarineFish(EntityType<? extends AbstractBreedableMarineFish> type, Level level) {
        super(type, level);
    }

    protected abstract List<String> variants();

    // Only species with the existing breeding and age lifecycle can accept the common feed.
    protected final boolean isBreedingFood(ItemStack stack) {
        return stack.is(ModItems.FISH_FOOD.get()) || isSpeciesBreedingFood(stack);
    }

    protected boolean isSpeciesBreedingFood(ItemStack stack) {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, variants().get(0));
        builder.define(BABY, false);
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
        setAge(baby ? AgeableMob.BABY_START_AGE : 0);
    }

    private void setAge(int age) {
        this.age = Math.max(AgeableMob.BABY_START_AGE, Math.min(BREEDING_COOLDOWN, age));
        entityData.set(BABY, this.age < 0);
        if (this.age != 0) {
            loveTicks = 0;
        }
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
        goalSelector.addGoal(1, new BreedFishGoal());
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide && isAlive()) {
            if (age > 0 || age < 0 && canGrowHere()) {
                setAge(age + (age < 0 ? 1 : -1));
            }
            if (loveTicks > 0) {
                loveTicks--;
            }
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        InteractionResult bucket = super.mobInteract(player, hand);
        ItemStack stack = player.getItemInHand(hand);
        if (bucket.consumesAction() || !isAlive() || !isBreedingFood(stack)) {
            return bucket;
        }
        if (stack.is(ModItems.FISH_FOOD.get()) && (isBaby() || !inBreedingHabitat())) {
            return bucket;
        }
        if (!(level() instanceof ServerLevel server)) {
            return InteractionResult.SUCCESS;
        }
        if (age > 0 || loveTicks > 0 || isBaby() && !canGrowHere()) {
            return InteractionResult.PASS;
        }
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        if (isBaby()) {
            setAge(age + Math.max(1, -age / 10));
        } else {
            loveTicks = LOVE_DURATION;
        }
        setPersistenceRequired();
        showHearts(server);
        return InteractionResult.CONSUME;
    }

    protected final boolean isInLove() {
        return age == 0 && loveTicks > 0;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        saveIdentity(tag);
        tag.putInt("InLove", loveTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        loadIdentity(tag);
        loveTicks = age == 0 ? Math.max(0, Math.min(LOVE_DURATION, tag.getInt("InLove"))) : 0;
    }

    @Override
    public void saveToBucketTag(ItemStack bucket) {
        super.saveToBucketTag(bucket);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, bucket, this::saveIdentity);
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
        setAge(tag.getInt(AGE_TAG));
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

    private void saveIdentity(CompoundTag tag) {
        tag.putString(VARIANT_TAG, variantId());
        tag.putInt(AGE_TAG, age);
    }

    private void loadIdentity(CompoundTag tag) {
        setVariant(tag.getString(VARIANT_TAG));
        setAge(tag.getInt(AGE_TAG));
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

    private boolean canBreedWith(AbstractBreedableMarineFish mate) {
        return mate != this && mate.getType() == getType() && mate.isAlive() && mate.inBreedingHabitat()
                && mate.isInLove() && mate.canBreedInCurrentState() && distanceToSqr(mate) <= 36.0
                && !PelagicDepth.unsafeTarget(this, mate);
    }

    private void breedWith(AbstractBreedableMarineFish mate) {
        if (!(level() instanceof ServerLevel server) || !isAlive() || !inBreedingHabitat()
                || !isInLove() || !canBreedInCurrentState() || !canBreedWith(mate)) {
            return;
        }
        if (getType().create(server) instanceof AbstractBreedableMarineFish baby) {
            baby.setVariant(getRandom().nextBoolean() ? variantId() : mate.variantId());
            baby.setBaby(true);
            baby.setPersistenceRequired();
            baby.moveTo(getX(), getY(), getZ(), getYRot(), 0);
            if (server.addFreshEntity(baby)) {
                setAge(BREEDING_COOLDOWN);
                mate.setAge(BREEDING_COOLDOWN);
                showHearts(server);
            }
        }
    }

    private void showHearts(ServerLevel server) {
        server.sendParticles(ParticleTypes.HEART, getX(), getY(0.75), getZ(), 7, 0.3, 0.2, 0.3, 0.02);
    }

    public enum Motion {
        SWIM, DISPLACE, FLEE, AMBUSH, STRIKE, IDLE, FORAGE
    }

    private final class BreedFishGoal extends Goal {
        @Nullable
        private AbstractBreedableMarineFish mate;
        private int ticks;

        private BreedFishGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!isInLove() || !inBreedingHabitat() || !canBreedInCurrentState()) {
                return false;
            }
            mate = level().getEntitiesOfClass(AbstractBreedableMarineFish.class, getBoundingBox().inflate(6),
                            AbstractBreedableMarineFish.this::canBreedWith)
                    .stream().min(Comparator.comparingDouble(AbstractBreedableMarineFish.this::distanceToSqr))
                    .orElse(null);
            return mate != null;
        }

        @Override
        public boolean canContinueToUse() {
            return mate != null && isInLove() && inBreedingHabitat() && canBreedInCurrentState()
                    && canBreedWith(mate) && ticks < 80;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            ticks = 0;
        }

        @Override
        public void tick() {
            getLookControl().setLookAt(mate);
            if (ticks++ % 10 == 0) {
                getNavigation().moveTo(mate, 1.0);
            }
            if (ticks >= 60 && distanceToSqr(mate) <= 4.0) {
                breedWith(mate);
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
            mate = null;
        }
    }
}

