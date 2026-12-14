package aquaticexpansion.entity.fish;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public abstract class AbstractFeedableSchoolFish extends AbstractSchoolingMarineFish implements FishBreeding.Participant {
    private static final EntityDataAccessor<Boolean> BABY =
            SynchedEntityData.defineId(AbstractFeedableSchoolFish.class, EntityDataSerializers.BOOLEAN);
    private FishBreeding breeding;

    protected AbstractFeedableSchoolFish(EntityType<? extends AbstractFeedableSchoolFish> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BABY, false);
        breeding = new FishBreeding(this, BABY);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(1, breeding);
    }

    @Override
    public FishBreeding aquaticExpansion$breeding() {
        return breeding;
    }

    @Override
    public boolean isBaby() {
        return entityData.get(BABY);
    }

    @Override
    public void setBaby(boolean young) {
        breeding.setBaby(young);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (BABY.equals(key)) refreshDimensions();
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

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        breeding.save(tag, false);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        breeding.load(tag, false);
    }

    @Override
    public void saveToBucketTag(ItemStack bucket) {
        super.saveToBucketTag(bucket);
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA, bucket, tag -> breeding.save(tag, true));
    }

    @Override
    public void loadFromBucketTag(CompoundTag tag) {
        super.loadFromBucketTag(tag);
        breeding.load(tag, true);
    }
}
