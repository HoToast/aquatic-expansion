package aquaticexpansion.entity.fish;

import aquaticexpansion.registry.ModSoundEvents;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public abstract class AbstractMarineFish extends WaterAnimal {
    // Water paths start at a block node for the bounding box, which can lie behind the entity center.
    protected static final double SWIM_PATH_PADDING = 2.0;
    private static final int FLOP_INTERVAL = 10;
    private static final EntityDataAccessor<Boolean> STRANDED =
            SynchedEntityData.defineId(AbstractMarineFish.class, EntityDataSerializers.BOOLEAN);

    private int nextFlopTick;
    private int clientStrandingStartedAt;

    protected AbstractMarineFish(EntityType<? extends AbstractMarineFish> entityType, Level level) {
        super(entityType, level);
        // Use vanilla steering without passive lift. Vertical movement comes from the path.
        moveControl = new SmoothSwimmingMoveControl(this, 85, 10, 0.02F, 0.1F, false);
        lookControl = new LookControl(this) {
            @Override
            protected boolean resetXRotOnTick() {
                // Let the swimming controller build up pitch when following a path between depths.
                return !isInWater() || !(moveControl instanceof SmoothSwimmingMoveControl)
                        || getNavigation().isDone();
            }
        };
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STRANDED, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STRANDED.equals(key) && level().isClientSide && isStranded()) {
            clientStrandingStartedAt = tickCount;
        }
    }

    public final boolean isStranded() {
        return entityData.get(STRANDED);
    }

    public final float strandingAnimationTicks(float ageInTicks) {
        return Math.max(0.0F, ageInTicks - clientStrandingStartedAt);
    }

    @Override
    public boolean canAttack(net.minecraft.world.entity.LivingEntity target) {
        return BurrowingCrab.visibleTo(this, target) && super.canAttack(target);
    }

    protected boolean flopsWhenStranded() {
        return true;
    }

    protected double strandedHopScale() {
        return 1.0;
    }

    protected final void migrateFollowRange(double oldDefault, double newDefault) {
        var followRange = getAttribute(Attributes.FOLLOW_RANGE);
        if (followRange != null && followRange.getBaseValue() == oldDefault) {
            followRange.setBaseValue(newDefault);
        }
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WaterBoundPathNavigation(this, level);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        var sounds = ModSoundEvents.forFish(getType());
        return sounds == null ? super.getHurtSound(source) : sounds.hurt().get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        var sounds = ModSoundEvents.forFish(getType());
        return sounds == null ? super.getDeathSound() : sounds.death().get();
    }

    @Override
    protected SoundEvent getSwimSound() {
        var sounds = ModSoundEvents.forFish(getType());
        return sounds == null ? super.getSwimSound() : sounds.swim().get();
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || !flopsWhenStranded()) {
            return;
        }

        boolean grounded = onGround() && verticalCollision;
        boolean stranded = isAlive() && !isNoAi() && !isInWaterOrBubble() && (grounded || isStranded());
        entityData.set(STRANDED, stranded);
        if (!stranded || !grounded || tickCount < nextFlopTick) {
            return;
        }

        nextFlopTick = tickCount + FLOP_INTERVAL;
        double hopScale = strandedHopScale();
        if (hopScale > 0.0) {
            double dx = (random.nextFloat() * 2.0F - 1.0F) * 0.05 * hopScale;
            double dz = (random.nextFloat() * 2.0F - 1.0F) * 0.05 * hopScale;
            setDeltaMovement(getDeltaMovement().add(dx, 0.4 * hopScale, dz));
            setOnGround(false);
            hasImpulse = true;
        }
        var sounds = ModSoundEvents.forFish(getType());
        if (sounds != null) {
            playSound(sounds.flop().get(), getSoundVolume(), getVoicePitch());
        }
    }

    @Override
    public void travel(Vec3 input) {
        if (!isEffectiveAi() || !isInWater()) {
            super.travel(input);
            return;
        }

        // The swim controller already includes the movement attribute and goal multiplier in getSpeed().
        moveRelative(getSpeed(), swimDirection(input));
        move(MoverType.SELF, getDeltaMovement());
        setDeltaMovement(getDeltaMovement().scale(0.9));
    }

    private Vec3 swimDirection(Vec3 input) {
        Vec3 direction = input.normalize();
        if (!moveControl.hasWanted()) {
            return direction;
        }

        double dx = moveControl.getWantedX() - getX();
        double dz = moveControl.getWantedZ() - getZ();
        double distance = Math.hypot(dx, dz);
        if (distance < 1.0E-5) {
            return direction;
        }

        // Keep turning toward close waypoints without powering a circle around them.
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        double alignment = (dz * Mth.cos(yaw) - dx * Mth.sin(yaw)) / distance;
        return new Vec3(direction.x, direction.y, direction.z * Mth.clamp(alignment, 0.0, 1.0));
    }
}
