package aquaticexpansion.entity.fish;

import aquaticexpansion.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class Mackerel extends AbstractSchoolingMarineFish {
    public static final int SWIM_CYCLE_TICKS = 16;
    public static final int FLEE_CYCLE_TICKS = 8;

    private static final double MAX_HEALTH = 3.0;
    private static final int MAX_SCHOOL_SIZE = 10;
    private static final SchoolingBehavior.Tuning SCHOOL_TUNING = new SchoolingBehavior.Tuning(1.05, 5.0, 0.65);
    private static final int MIN_FLEE_TICKS = 5 * 20;
    private static final int MAX_FLEE_TICKS = 8 * 20;
    private static final float FLEE_BLEND_STEP = 1.0F / 3.0F;
    private static final EntityDataAccessor<Boolean> SCHOOL_FLEEING =
            SynchedEntityData.defineId(Mackerel.class, EntityDataSerializers.BOOLEAN);

    private float previousSwimPhase;
    private float swimPhase;
    private float previousFleeBlend;
    private float fleeBlend;

    public Mackerel(EntityType<? extends Mackerel> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, MAX_HEALTH);
    }

    @Override
    protected SchoolingBehavior.Tuning schoolingTuning() {
        return SCHOOL_TUNING;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SCHOOL_FLEEING, false);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new SchoolFleeGoal(this, CRUISE_SPEED_MODIFIER, 1.70,
                fleeing -> entityData.set(SCHOOL_FLEEING, fleeing)));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            previousFleeBlend = fleeBlend;
            float targetBlend = entityData.get(SCHOOL_FLEEING) && isInWater() && isAlive() && !isNoAi() ? 1.0F : 0.0F;
            fleeBlend = Mth.approach(fleeBlend, targetBlend, FLEE_BLEND_STEP);

            previousSwimPhase = swimPhase;
            swimPhase += Mth.lerp(fleeBlend, 1.0F / SWIM_CYCLE_TICKS, 1.0F / FLEE_CYCLE_TICKS);
            if (swimPhase >= 1.0F) {
                // Wrap both samples so rendering interpolates across the end of the cycle.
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
    public boolean hurt(DamageSource damage, float amount) {
        boolean hurt = super.hurt(damage, amount);
        if (hurt && level() instanceof ServerLevel server) {
            Entity attacker = damage.getEntity();
            Vec3 source = attacker == null ? damage.getSourcePosition() : attacker.position();
            if (source != null) {
                int duration = getRandom().nextIntBetweenInclusive(MIN_FLEE_TICKS, MAX_FLEE_TICKS);
                SchoolThreats.get(server).alarm(schoolId(), source, server.getGameTime(), duration);
            }
        }
        return hurt;
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        var health = getAttribute(Attributes.MAX_HEALTH);
        if (health != null && health.getBaseValue() == 6.0) {
            health.setBaseValue(MAX_HEALTH);
            setHealth(getHealth());
        }
    }

    @Override
    public int getMaxSpawnClusterSize() {
        return schoolCapacity(MAX_SCHOOL_SIZE);
    }

    @Override
    public ItemStack getBucketItemStack() {
        return ModItems.MACKEREL_BUCKET.get().getDefaultInstance();
    }
}
