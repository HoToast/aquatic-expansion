package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class SkipjackTuna extends AbstractSchoolingMarineFish {
    public static final String ID = "skipjack_tuna";
    public static final float WIDTH = 0.95F;
    public static final float HEIGHT = 0.38F;
    private static final int FLEE_TICKS = 100;
    private static final SchoolingBehavior.Tuning SCHOOL_TUNING = new SchoolingBehavior.Tuning(1.15, 6.0, 0.6);
    private static final EntityDataAccessor<Boolean> FLEEING =
            SynchedEntityData.defineId(SkipjackTuna.class, EntityDataSerializers.BOOLEAN);
    private static final TagKey<EntityType<?>> PREDATORS = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "skipjack_tuna_predators"));

    private final PredatorAvoidance avoidance = new PredatorAvoidance(PREDATORS);

    public SkipjackTuna(EntityType<? extends SkipjackTuna> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 8.0).add(Attributes.MOVEMENT_SPEED, 0.80);
    }

    @Override
    protected SchoolingBehavior.Tuning schoolingTuning() {
        return SCHOOL_TUNING;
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
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new SchoolFleeGoal(this, CRUISE_SPEED_MODIFIER, 1.6, () -> avoidance.activeThreat(this),
                fleeing -> entityData.set(FLEEING, fleeing)));
    }

    @Override
    public boolean hurt(DamageSource damage, float amount) {
        boolean hurt = super.hurt(damage, amount);
        if (hurt && level() instanceof ServerLevel server) {
            SchoolThreats.get(server).alarm(schoolId(), PredatorAvoidance.damageOrigin(this, damage),
                    server.getGameTime(), FLEE_TICKS);
        }
        return hurt;
    }

    @Override
    public int getMaxSpawnClusterSize() {
        return schoolCapacity(6);
    }

    @Override
    public ItemStack getBucketItemStack() {
        return ModItems.SKIPJACK_TUNA_BUCKET.get().getDefaultInstance();
    }
}
