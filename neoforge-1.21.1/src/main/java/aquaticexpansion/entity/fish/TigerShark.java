package aquaticexpansion.entity.fish;

import aquaticexpansion.mako.MakoMelee;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.core.Holder;

import aquaticexpansion.AquaticExpansion;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.Iterator;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.pathfinder.Path;

public final class TigerShark extends AbstractSharkEntity {
    public static final String ID = "tiger_shark";
    public static final float WIDTH = 1.60F;
    public static final float HEIGHT = 0.95F;

    private static final EntityDataAccessor<Boolean> CURIOUS =
            SynchedEntityData.defineId(TigerShark.class, EntityDataSerializers.BOOLEAN);
    private static final ResourceKey<DamageType> BITE_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "tiger_shark_bite"));
    private static final TagKey<EntityType<?>> PREY = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "tiger_shark_prey"));

    private static final double NORMAL_BITE_DAMAGE = 12.0;
    private static final double LEGACY_NORMAL_BITE_DAMAGE = 9.0;
    private static final int BITE_INTERVAL = 20;
    private static final int PROBE_INTERVAL = 320;
    private static final int PROBE_COOLDOWN = 1200;
    private static final int PROBE_CANDIDATES_PER_CHECK = 16;
    private static final int PROBE_PATHS_PER_CHECK = 4;
    private static final double TARGET_RANGE = 24.0;

    // Provisional encounter tuning. Chase speeds are relative to normal cruising.
    private static final HuntSettings HUNT = new HuntSettings(PREY, TARGET_RANGE, 240, 0.20F,
            1.80, 1.8, 160, 900, 1200);
    private static final double RETALIATION_SPEED = 1.90;
    private static final double PROBE_SPEED = 2.00;
    private static final int MAX_PROBE_TICKS = 200;
    private static final int RIDER_REACQUIRE_TICKS = 12;
    private static final float TEST_BOAT_BITE_DAMAGE = 3.0F;
    private static final byte BITE_EVENT = 64;
    private static final byte HURT_EVENT = 65;

    @Nullable
    private LivingEntity retaliationTarget;
    private long nextBiteAt;
    private long nextProbeAt;
    private Iterator<Entity> probeCandidates = Collections.emptyIterator();
    private int clientBiteStartedAt = Integer.MIN_VALUE;
    private int clientHurtStartedAt = Integer.MIN_VALUE;

    public TigerShark(EntityType<? extends TigerShark> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.68)
                .add(Attributes.FOLLOW_RANGE, TARGET_RANGE + SWIM_PATH_PADDING)
                .add(Attributes.ATTACK_DAMAGE, NORMAL_BITE_DAMAGE);
    }

    @Override
    public double getAttributeValue(Holder<Attribute> attribute) {
        double value = super.getAttributeValue(attribute);
        if (attribute != Attributes.ATTACK_DAMAGE) {
            return value;
        }
        double damage = switch (level().getDifficulty()) {
            case EASY -> 9.0;
            case HARD -> 15.0;
            case NORMAL, PEACEFUL -> NORMAL_BITE_DAMAGE;
        };
        return value + damage - NORMAL_BITE_DAMAGE;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CURIOUS, false);
    }

    public boolean isCurious() {
        return entityData.get(CURIOUS);
    }

    @Nullable
    @Override
    @SuppressWarnings("deprecation") // Vanilla and Forge call this as part of spawn initialization.
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                       @Nullable SpawnGroupData group) {
        entityData.set(CURIOUS, getRandom().nextInt(100) < 15);
        return super.finalizeSpawn(level, difficulty, reason, group);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Curious", isCurious());
        tag.putLong("NextProbeAt", nextProbeAt);
        tag.putLong("NextBiteAt", nextBiteAt);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        migrateFollowRange(24.0, TARGET_RANGE + SWIM_PATH_PADDING);
        var biteDamage = getAttribute(Attributes.ATTACK_DAMAGE);
        if (biteDamage != null && biteDamage.getBaseValue() == LEGACY_NORMAL_BITE_DAMAGE) {
            biteDamage.setBaseValue(NORMAL_BITE_DAMAGE);
        }
        entityData.set(CURIOUS, tag.getBoolean("Curious"));
        nextProbeAt = tag.getLong("NextProbeAt");
        nextBiteAt = tag.getLong("NextBiteAt");
        probeCandidates = Collections.emptyIterator();
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new AttackGoal(false));
        goalSelector.addGoal(1, new AttackGoal(true));
        addPredationGoal(2, HUNT);
        addCruiseGoal(3, 1.0);
    }

    @Override
    protected boolean isAllowedPrey(LivingEntity prey) {
        return !(prey instanceof Player);
    }

    @Override
    protected int predationBiteLimit() {
        return Integer.MAX_VALUE;
    }

    @Override
    protected boolean tryBite(Entity target) {
        long now = level().getGameTime();
        if (now < nextBiteAt) {
            return false;
        }
        nextBiteAt = now + BITE_INTERVAL;
        return super.tryBite(target);
    }

    @Override
    protected void onPredationBite() {
        level().broadcastEntityEvent(this, BITE_EVENT);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        if (target instanceof Boat boat) {
            return boat.hurt(damageSources().mobAttack(this), TEST_BOAT_BITE_DAMAGE);
        }
        if (target instanceof Player && level().getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        // The bite value already reflects difficulty. The custom source avoids scaling player damage twice.
        var damageType = level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(BITE_DAMAGE);
        DamageSource source = new DamageSource(damageType, this);
        if (!target.hurt(source, (float) getAttributeValue(Attributes.ATTACK_DAMAGE))) {
            return false;
        }
        if (level() instanceof ServerLevel server) {
            EnchantmentHelper.doPostAttackEffects(server, target, source);
        }
        setLastHurtMob(target);
        return true;
    }

    @Override
    public boolean hurt(DamageSource damage, float amount) {
        if (!super.hurt(damage, amount)) {
            return false;
        }
        if (!level().isClientSide && isAlive()) {
            level().broadcastEntityEvent(this, HURT_EVENT);
            if (damage.getEntity() instanceof LivingEntity attacker && validOpponent(attacker)) {
                retaliationTarget = attacker;
                probeCandidates = Collections.emptyIterator();
                setTarget(null);
                getNavigation().stop();
            }
        }
        return true;
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == BITE_EVENT) {
            clientBiteStartedAt = tickCount;
        } else if (event == HURT_EVENT) {
            clientHurtStartedAt = tickCount;
        } else {
            super.handleEntityEvent(event);
        }
    }

    public float biteAnimationTicks(float ageInTicks) {
        return ageInTicks - clientBiteStartedAt;
    }

    public float hurtAnimationTicks(float ageInTicks) {
        return ageInTicks - clientHurtStartedAt;
    }

    private boolean validOpponent(LivingEntity target) {
        return target != this && target.level() == level() && target.isAlive() && !target.isSpectator()
                && canAttack(target) && (!(target instanceof Player player)
                || (!player.isCreative() && level().getDifficulty() != Difficulty.PEACEFUL));
    }

    @Nullable
    private Entity resolveAttackTarget(@Nullable Entity candidate, double range) {
        if (candidate == null || !candidate.isAlive()) {
            return null;
        }
        if (candidate instanceof Boat boat) {
            return nearbyWaterBoat(boat, range);
        }
        if (!(candidate instanceof LivingEntity target) || !validOpponent(target)) {
            return null;
        }
        if (target instanceof Player && target.getVehicle() instanceof Boat boat && boat.isAlive()) {
            return nearbyWaterBoat(boat, range);
        }
        BlockPos feet = target.blockPosition();
        var fluid = level().getFluidState(feet);
        return distanceToSqr(target) <= range * range && fluid.is(FluidTags.WATER)
                && target.getY() < feet.getY() + fluid.getHeight(level(), feet) ? target : null;
    }

    @Nullable
    private Boat nearbyWaterBoat(Boat boat, double range) {
        return boat.level() == level() && distanceToSqr(boat) <= range * range && boatWaterPosition(boat) != null
                ? boat : null;
    }

    @Nullable
    private BlockPos boatWaterPosition(Boat boat) {
        BlockPos belowHull = BlockPos.containing(boat.getX(), boat.getBoundingBox().minY - 0.25, boat.getZ());
        var fluid = level().getFluidState(belowHull);
        if (fluid.is(FluidTags.WATER)
                && belowHull.getY() + fluid.getHeight(level(), belowHull) >= boat.getBoundingBox().minY - 0.25) {
            return belowHull;
        }
        return boat.isInWaterOrBubble() && level().getFluidState(boat.blockPosition()).is(FluidTags.WATER)
                ? boat.blockPosition() : null;
    }

    private final class AttackGoal extends Goal {
        private final boolean probe;
        private final double speed;
        @Nullable
        private Entity anchor;
        @Nullable
        private Entity attackTarget;
        @Nullable
        private Path path;
        private int remainingBites;
        private long endsAt;
        private long nextPathAt;
        private long riderReacquireUntil;
        private boolean finished;

        private AttackGoal(boolean probe) {
            this.probe = probe;
            speed = probe ? PROBE_SPEED : RETALIATION_SPEED;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            if (!isInWater()) {
                probeCandidates = Collections.emptyIterator();
                return false;
            }
            if (!probe) {
                Entity target = resolveAttackTarget(retaliationTarget, TARGET_RANGE);
                if (target != null && prepare(retaliationTarget, target)) {
                    return true;
                }
                retaliationTarget = null;
                return false;
            }
            if (!isCurious() || level().dimension() != Level.OVERWORLD || retaliationTarget != null) {
                probeCandidates = Collections.emptyIterator();
                return false;
            }
            long now = level().getGameTime();
            if (nextProbeAt == 0) {
                nextProbeAt = now + PROBE_INTERVAL;
            }
            if (now >= nextProbeAt) {
                nextProbeAt = now + PROBE_INTERVAL;
                probeCandidates = Collections.emptyIterator();
                if (getRandom().nextFloat() >= 0.15F) {
                    return false;
                }
                probeCandidates = level().getEntities(TigerShark.this, getBoundingBox().inflate(TARGET_RANGE),
                                candidate -> resolveAttackTarget(candidate, TARGET_RANGE) != null)
                        .stream().sorted(Comparator.comparingDouble(TigerShark.this::distanceToSqr))
                        .map(this::probeAnchor).distinct().toList().iterator();
            }

            // Keep one probability roll per probe. Resume the same search on the next goal check
            // if closer candidates take up this check's visibility or pathfinding budget.
            int paths = 0;
            for (int checked = 0; checked < PROBE_CANDIDATES_PER_CHECK && paths < PROBE_PATHS_PER_CHECK
                    && probeCandidates.hasNext(); checked++) {
                Entity candidate = probeCandidates.next();
                Entity target = resolveAttackTarget(candidate, TARGET_RANGE);
                if (target != null && getSensing().hasLineOfSight(target)) {
                    if (prepare(candidate, target)) {
                        probeCandidates = Collections.emptyIterator();
                        return true;
                    }
                    paths++;
                }
            }
            return false;
        }

        private Entity probeAnchor(Entity candidate) {
            if (candidate instanceof Boat boat) {
                // Keep the original rider as the interest when the selected hull breaks or they dismount.
                for (Entity passenger : boat.getPassengers()) {
                    if (passenger instanceof Player player && validOpponent(player)) {
                        return player;
                    }
                }
            }
            return candidate;
        }

        private boolean prepare(Entity candidate, Entity target) {
            boolean inReach = canBite(target);
            Path approach = inReach ? null : createAttackPath(target);
            if (!inReach && (approach == null || !approach.canReach())) {
                return false;
            }
            anchor = candidate;
            attackTarget = target;
            path = approach;
            return true;
        }

        @Override
        public void start() {
            long now = level().getGameTime();
            finished = false;
            riderReacquireUntil = 0;
            if (probe) {
                remainingBites = getRandom().nextIntBetweenInclusive(1, 3);
                endsAt = now + MAX_PROBE_TICKS;
                nextProbeAt = now + PROBE_COOLDOWN;
            }
            nextPathAt = now + 10;
            setMotion(Motion.PREDATE);
            if (path != null) {
                getNavigation().moveTo(path, speed);
            }
        }

        @Override
        public boolean canContinueToUse() {
            return !finished && isInWater() && (probe
                    ? retaliationTarget == null && level().getGameTime() < endsAt
                    : anchor == retaliationTarget)
                    && (resolveAttackTarget(anchor, TARGET_RANGE) != null || waitingForRider());
        }

        private boolean waitingForRider() {
            if (!(attackTarget instanceof Boat boat) || boat.isAlive() || !(anchor instanceof Player rider)
                    || !validOpponent(rider) || distanceToSqr(rider) > TARGET_RANGE * TARGET_RANGE) {
                return false;
            }
            BlockPos belowRider = BlockPos.containing(rider.getX(), rider.getY() - 1.25, rider.getZ());
            if (!level().getFluidState(belowRider).is(FluidTags.WATER)) {
                return false;
            }
            long now = level().getGameTime();
            if (riderReacquireUntil == 0) {
                riderReacquireUntil = now + RIDER_REACQUIRE_TICKS;
            }
            return now < riderReacquireUntil;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (!canContinueToUse()) {
                return;
            }
            Entity target = resolveAttackTarget(anchor, TARGET_RANGE);
            if (target == null) {
                getNavigation().stop();
                setMotion(Motion.SWIM);
                return;
            }
            if (target != attackTarget) {
                attackTarget = target;
                riderReacquireUntil = 0;
                getNavigation().stop();
                nextPathAt = 0;
            }
            getLookControl().setLookAt(target);
            if (canBite(target)) {
                getNavigation().stop();
                if (tryBite(target) && probe && --remainingBites == 0) {
                    finished = true;
                } else if (probe) {
                    setMotion(Motion.INVESTIGATE);
                }
                return;
            }
            setMotion(Motion.PREDATE);
            long now = level().getGameTime();
            if (now >= nextPathAt) {
                nextPathAt = now + 10;
                Path approach = createAttackPath(target);
                if (approach == null || !approach.canReach() || !getNavigation().moveTo(approach, speed)) {
                    finished = true;
                }
            }
        }

        @Override
        public void stop() {
            if (probe) {
                nextProbeAt = level().getGameTime() + PROBE_COOLDOWN;
            } else if (anchor == retaliationTarget) {
                retaliationTarget = null;
            }
            getNavigation().stop();
            setMotion(Motion.SWIM);
            anchor = null;
            attackTarget = null;
            path = null;
        }

        private boolean canBite(Entity target) {
            return MakoMelee.box(target).distanceToSqr(getBoundingBox().getCenter()) <= 1.4 * 1.4
                    && MakoMelee.clearContact(TigerShark.this, target)
                    && getSensing().hasLineOfSight(target);
        }

        @Nullable
        private Path createAttackPath(Entity target) {
            if (target instanceof Boat boat) {
                BlockPos water = boatWaterPosition(boat);
                return water == null ? null : getNavigation().createPath(water, 1);
            }
            return getNavigation().createPath(target, 1);
        }
    }
}
