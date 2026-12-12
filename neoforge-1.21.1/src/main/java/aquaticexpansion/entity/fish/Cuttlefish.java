package aquaticexpansion.entity.fish;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;

import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModSoundEvents;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

public final class Cuttlefish extends AbstractBreedableMarineFish {
    public static final String ID = "cuttlefish";
    public static final float SIZE_SCALE = 1.25F;
    public static final float WIDTH = 0.625F * SIZE_SCALE;
    public static final float HEIGHT = 0.25F * SIZE_SCALE;
    private static final double MAX_HEALTH = 8.0;
    private static final List<String> VARIANTS = List.of("default");
    private static final String NEXT_INK_TICK = "NextInkTick";
    private static final byte SQUIRT_EVENT = 64;
    private static final EntityDataAccessor<Boolean> FLEEING =
            SynchedEntityData.defineId(Cuttlefish.class, EntityDataSerializers.BOOLEAN);
    private static final double CRUISE_SPEED = 1.0;
    private static final double FLEE_RATIO = 3.0;
    // Provisional movement, flee duration and ink cooldown for the first gameplay pass.
    private static final double TEST_BASE_SPEED = 0.45;
    private static final int TEST_FLEE_TICKS = 100;
    private static final int TEST_INK_COOLDOWN_TICKS = 400;

    @Nullable
    private WaterFleeGoal.Threat threat;
    private long nextInkTick;
    private int clientMovementStartedAt;
    private int clientSquirtStartedAt = Integer.MIN_VALUE;

    public Cuttlefish(EntityType<? extends Cuttlefish> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, MAX_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, TEST_BASE_SPEED);
    }

    public static boolean checkSpawnRules(EntityType<Cuttlefish> type, LevelAccessor level,
                                          MobSpawnType reason, BlockPos pos, RandomSource random) {
        return level.getFluidState(pos).is(FluidTags.WATER)
                && level.getFluidState(pos.above()).is(FluidTags.WATER)
                && level.getFluidState(pos.below()).is(FluidTags.WATER);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new WaterFleeGoal(this, CRUISE_SPEED, FLEE_RATIO, this::activeThreat,
                fleeing -> entityData.set(FLEEING, fleeing)));
        goalSelector.addGoal(2, PelagicDepth.cruise(this, CRUISE_SPEED, 10));
    }

    @Override
    protected List<String> variants() {
        return VARIANTS;
    }

    @Override
    protected boolean isSpeciesBreedingFood(ItemStack stack) {
        return stack.is(ModItems.RAW_MACKEREL.get()) || stack.is(Items.TROPICAL_FISH);
    }

    @Override
    protected boolean canBreedInCurrentState() {
        return activeThreat() == null;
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
        if (!super.hurt(source, amount)) {
            return false;
        }
        if (level() instanceof ServerLevel server && isAlive()
                && source.getEntity() instanceof LivingEntity attacker && attacker != this) {
            long now = server.getGameTime();
            var danger = source.getSourcePosition();
            if (danger == null || danger.distanceToSqr(position()) < 1.0E-6) {
                danger = attacker.position();
                if (danger.distanceToSqr(position()) < 1.0E-6) {
                    danger = position().subtract(getLookAngle());
                }
            }
            threat = new WaterFleeGoal.Threat(danger, now + TEST_FLEE_TICKS);
            if (now >= nextInkTick) {
                nextInkTick = now + TEST_INK_COOLDOWN_TICKS;
                CuttlefishInk.release(server, this);
                server.broadcastEntityEvent(this, SQUIRT_EVENT);
                playSound(ModSoundEvents.CUTTLEFISH_SQUIRT.get(), getSoundVolume(), getVoicePitch());
            }
        }
        return true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FLEEING, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (FLEEING.equals(key) && level().isClientSide) {
            clientMovementStartedAt = tickCount;
        }
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == SQUIRT_EVENT) {
            clientSquirtStartedAt = tickCount;
        } else {
            super.handleEntityEvent(event);
        }
    }

    public boolean isFleeing() {
        return entityData.get(FLEEING);
    }

    public float movementAnimationTicks(float ageInTicks) {
        return Math.max(0, ageInTicks - clientMovementStartedAt);
    }

    public float squirtAnimationTicks(float ageInTicks) {
        return ageInTicks - clientSquirtStartedAt;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ModSoundEvents.CUTTLEFISH_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSoundEvents.CUTTLEFISH_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSoundEvents.CUTTLEFISH_DEATH.get();
    }

    @Override
    public ItemStack getBucketItemStack() {
        return new ItemStack(ModItems.CUTTLEFISH_BUCKET.get());
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong(NEXT_INK_TICK, nextInkTick);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        var health = getAttribute(Attributes.MAX_HEALTH);
        if (health != null && health.getBaseValue() == 10.0) {
            health.setBaseValue(MAX_HEALTH);
            setHealth(getHealth());
        }
        nextInkTick = tag.getLong(NEXT_INK_TICK);
    }

    @Override
    public void saveToBucketTag(ItemStack bucket) {
        super.saveToBucketTag(bucket);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, bucket, tag -> tag.putLong(NEXT_INK_TICK, nextInkTick));
    }

    @Override
    public void loadFromBucketTag(CompoundTag tag) {
        super.loadFromBucketTag(tag);
        nextInkTick = tag.getLong(NEXT_INK_TICK);
    }
}

