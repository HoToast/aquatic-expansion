package aquaticexpansion.entity.fish;

import net.minecraft.core.Holder;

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
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;

public final class BlacktipReefShark extends AbstractSharkEntity implements Bucketable {
    public static final String ID = "blacktip_reef_shark";
    public static final float WIDTH = 1.35F;
    public static final float HEIGHT = 0.90F;

    private static final TagKey<EntityType<?>> PREY = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "blacktip_reef_shark_prey"));
    private static final double PREY_RANGE = 24.0;
    private static final HuntSettings HUNT = new HuntSettings(PREY, PREY_RANGE, 200, 0.25F, 1.70, 1.6, 80, 900, 1200);
    private static final double NORMAL_BITE_DAMAGE = 4.0;
    private static final double CRUISE_SPEED_MODIFIER = 1.0;
    private static final int TEST_FLEE_TICKS = 100;
    private static final byte BITE_EVENT = 64;

    @Nullable
    private WaterFleeGoal.Threat threat;
    private boolean fromBucket;
    private int clientBiteStartedAt = Integer.MIN_VALUE;

    public BlacktipReefShark(EntityType<? extends BlacktipReefShark> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 18.0)
                .add(Attributes.MOVEMENT_SPEED, 0.56)
                .add(Attributes.FOLLOW_RANGE, PREY_RANGE + SWIM_PATH_PADDING)
                .add(Attributes.ATTACK_DAMAGE, NORMAL_BITE_DAMAGE);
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
        migrateFollowRange(24.0, PREY_RANGE + SWIM_PATH_PADDING);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        return Bucketable.bucketMobPickup(player, hand, this).orElseGet(() -> super.mobInteract(player, hand));
    }

    @Override
    @SuppressWarnings("deprecation") // Reuse the 1.20.1 vanilla fish bucket format.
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
        return ModItems.BLACKTIP_REEF_SHARK_BUCKET.get().getDefaultInstance();
    }

    @Override
    public SoundEvent getPickupSound() {
        return SoundEvents.BUCKET_FILL_FISH;
    }

    @Override
    public double getAttributeValue(Holder<Attribute> attribute) {
        double value = super.getAttributeValue(attribute);
        if (attribute != Attributes.ATTACK_DAMAGE) {
            return value;
        }
        // The vanilla bite reads this value at the time of the hit.
        double biteDamage = switch (level().getDifficulty()) {
            case EASY -> 3.0;
            case HARD -> 5.0;
            case NORMAL, PEACEFUL -> NORMAL_BITE_DAMAGE;
        };
        return value + (biteDamage - NORMAL_BITE_DAMAGE);
    }

    public static boolean checkSpawnRules(EntityType<BlacktipReefShark> type, LevelAccessor level,
                                          MobSpawnType reason, BlockPos pos, RandomSource random) {
        return level.getFluidState(pos).is(FluidTags.WATER)
                && level.getFluidState(pos.above()).is(FluidTags.WATER)
                && level.getFluidState(pos.below()).is(FluidTags.WATER);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new WaterFleeGoal(this, CRUISE_SPEED_MODIFIER, 1.80, this::activeThreat,
                fleeing -> setMotion(fleeing ? Motion.FLEE : Motion.SWIM)));
        addPredationGoal(1, HUNT);
        addCruiseGoal(2, CRUISE_SPEED_MODIFIER);
    }

    @Override
    protected boolean isAllowedPrey(LivingEntity prey) {
        return !(prey instanceof Player);
    }

    @Override
    protected void onPredationBite() {
        level().broadcastEntityEvent(this, BITE_EVENT);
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
            Vec3 danger = source.getEntity() != null ? source.getEntity().position() : source.getSourcePosition();
            if (danger == null || danger.distanceToSqr(position()) < 1.0E-6) {
                danger = position().subtract(getLookAngle());
            }
            threat = new WaterFleeGoal.Threat(danger, level().getGameTime() + TEST_FLEE_TICKS);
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
