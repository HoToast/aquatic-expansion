package aquaticexpansion.mixin;

import aquaticexpansion.entity.fish.FishBreeding;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.AbstractSchoolingFish;
import net.minecraft.world.entity.animal.Salmon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Salmon.class)
abstract class SalmonBreedingMixin extends AbstractSchoolingFish implements FishBreeding.Participant {
    @Unique private static final EntityDataAccessor<Boolean> aquaticExpansion$baby =
            SynchedEntityData.defineId(Salmon.class, EntityDataSerializers.BOOLEAN);
    @Unique private FishBreeding aquaticExpansion$life;

    protected SalmonBreedingMixin(EntityType<? extends AbstractSchoolingFish> type, Level level) {
        super(type, level);
    }

    @Override
    public void pathToLeader() {
        // Vanilla FollowFlockLeaderGoal does not reserve MOVE and can overwrite courtship paths.
        if (!aquaticExpansion$life.courting()) super.pathToLeader();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(aquaticExpansion$baby, false);
        aquaticExpansion$life = new FishBreeding(this, aquaticExpansion$baby);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(1, aquaticExpansion$life);
    }

    @Override
    public FishBreeding aquaticExpansion$breeding() {
        return aquaticExpansion$life;
    }

    @Override
    public boolean isBaby() {
        return entityData.get(aquaticExpansion$baby);
    }

    @Override
    public void setBaby(boolean young) {
        aquaticExpansion$life.setBaby(young);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (aquaticExpansion$baby.equals(key)) refreshDimensions();
    }

    @Override
    public void aiStep() {
        super.aiStep();
        aquaticExpansion$life.updateAge();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        return aquaticExpansion$life.feed(player, hand, super.mobInteract(player, hand));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        aquaticExpansion$life.save(tag, false);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        aquaticExpansion$life.load(tag, false);
    }

    @Override
    public void saveToBucketTag(ItemStack bucket) {
        super.saveToBucketTag(bucket);
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA, bucket, tag -> aquaticExpansion$life.save(tag, true));
    }

    @Override
    public void loadFromBucketTag(CompoundTag tag) {
        super.loadFromBucketTag(tag);
        aquaticExpansion$life.load(tag, true);
    }
}
