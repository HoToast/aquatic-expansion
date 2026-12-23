package aquaticexpansion.entity.fish;

import aquaticexpansion.mako.MakoMelee;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.core.Holder;

import aquaticexpansion.AquaticExpansion;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.UUID;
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
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.pathfinder.Path;

public final class Barracuda extends AbstractMarineFish {
    public static final String ID = "barracuda";
    public static final float WIDTH = 1.125F;
    public static final float HEIGHT = 0.5F;

    private static final TagKey<EntityType<?>> PREY = TagKey.create(Registries.ENTITY_TYPE, id("barracuda_prey"));
    private static final TagKey<Item> REFLECTIVE_EQUIPMENT =
            TagKey.create(Registries.ITEM, id("barracuda_reflective_equipment"));
    private static final ResourceKey<DamageType> BITE_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, id("barracuda_bite"));
    private static final EntityDataAccessor<Boolean> DASHING =
            SynchedEntityData.defineId(Barracuda.class, EntityDataSerializers.BOOLEAN);
    private static final byte BITE_EVENT = 64;
    private static final double NORMAL_BITE_DAMAGE = 5.0;
    private static final int POINTS_PER_METAL_SLOT = 75;
    private static final int TOTAL_CHANCE_POINTS = 1000;
    private static final EquipmentSlot[] REFLECTIVE_SLOTS = {
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    // Provisional timing, distances, and dash speed for the first gameplay pass.
    private static final double CRUISE_SPEED = 1.0;
    private static final double DASH_MOVEMENT_RATIO = 2.5;
    private static final double DASH_SPEED = CRUISE_SPEED * DASH_MOVEMENT_RATIO;
    private static final double BITE_RANGE = 1.6;
    private static final int MAX_DASH_TICKS = 60;
    private static final int PATH_UPDATE_TICKS = 8;
    private static final int BITE_COOLDOWN_TICKS = 20;
    private static final double DETECTION_RANGE = 32.0;
    private static final int HUNT_INTERVAL_TICKS = 200;
    private static final float HUNT_CHANCE = 0.25F;
    private static final int HUNT_COOLDOWN_TICKS = 700;
    private static final int REFLECTION_INTERVAL_TICKS = 200;
    private static final int REFLECTION_COOLDOWN_TICKS = 600;
    private static final double RETALIATION_RANGE = 14.0;

    private final InkAvoidance inkAvoidance = new InkAvoidance();
    private AttackGoal attackGoal;
    @Nullable
    private LivingEntity pendingRetaliation;
    @Nullable
    private LivingEntity retaliatingAgainst;
    private long retaliationExpiresAt;
    private long nextBiteAt;
    private int clientMovementStartedAt;
    private int clientBiteStartedAt = Integer.MIN_VALUE;

    public Barracuda(EntityType<? extends Barracuda> type, Level level) {
        super(type, level);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 12.0)
                .add(Attributes.MOVEMENT_SPEED, 0.55)
                .add(Attributes.FOLLOW_RANGE, DETECTION_RANGE + SWIM_PATH_PADDING)
                .add(Attributes.ATTACK_DAMAGE, NORMAL_BITE_DAMAGE);
    }

    @Override
    public double getAttributeValue(Holder<Attribute> attribute) {
        double value = super.getAttributeValue(attribute);
        if (attribute != Attributes.ATTACK_DAMAGE) {
            return value;
        }
        return value + switch (level().getDifficulty()) {
            case EASY -> -1.0;
            case HARD -> 1.0;
            case NORMAL, PEACEFUL -> 0.0;
        };
    }

    public static boolean checkSpawnRules(EntityType<Barracuda> type, LevelAccessor level,
                                          MobSpawnType reason, BlockPos pos, RandomSource random) {
        return level.getFluidState(pos).is(FluidTags.WATER)
                && level.getFluidState(pos.above()).is(FluidTags.WATER)
                && level.getFluidState(pos.below()).is(FluidTags.WATER);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        attackGoal = new AttackGoal();
        goalSelector.addGoal(0, attackGoal);
        goalSelector.addGoal(2, PelagicDepth.cruise(this, CRUISE_SPEED, 10));
    }

    void onCuttlefishInk(UUID source) {
        if (attackGoal.isHunting(source)) {
            inkAvoidance.avoid(source, level().getGameTime());
            attackGoal.finished = true;
            setTarget(null);
            getNavigation().stop();
            entityData.set(DASHING, false);
        }
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return !inkAvoidance.isAvoided(target.getUUID(), level().getGameTime()) && super.canAttack(target);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        inkAvoidance.save(tag, level().getGameTime());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        migrateFollowRange(14.0, DETECTION_RANGE + SWIM_PATH_PADDING);
        inkAvoidance.load(tag, level().getGameTime());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DASHING, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DASHING.equals(key) && level().isClientSide) {
            clientMovementStartedAt = tickCount;
        }
    }

    public boolean isDashing() {
        return entityData.get(DASHING);
    }

    public float movementAnimationTicks(float ageInTicks) {
        return Math.max(0.0F, ageInTicks - clientMovementStartedAt);
    }

    public float biteAnimationTicks(float ageInTicks) {
        return ageInTicks - clientBiteStartedAt;
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == BITE_EVENT) {
            clientBiteStartedAt = tickCount;
        } else {
            super.handleEntityEvent(event);
        }
    }

    @Override
    public boolean hurt(DamageSource damage, float amount) {
        if (!super.hurt(damage, amount)) {
            return false;
        }
        if (!level().isClientSide && isAlive() && damage.getEntity() instanceof LivingEntity attacker
                && attacker != retaliatingAgainst && validTarget(attacker, RETALIATION_RANGE)) {
            pendingRetaliation = attacker;
            retaliationExpiresAt = level().getGameTime() + MAX_DASH_TICKS;
        }
        return true;
    }

    @Override
    public boolean doHurtTarget(Entity entity) {
        if (!(entity instanceof LivingEntity target)) {
            return false;
        }
        level().broadcastEntityEvent(this, BITE_EVENT);
        // Damage is already selected by difficulty, including against players.
        var type = level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(BITE_DAMAGE);
        DamageSource source = new DamageSource(type, this);
        if (!target.hurt(source, (float) getAttributeValue(Attributes.ATTACK_DAMAGE))) {
            return false;
        }
        setLastHurtMob(target);
        if (level() instanceof ServerLevel server) {
            EnchantmentHelper.doPostAttackEffects(server, target, source);
        }
        return true;
    }

    private boolean validTarget(LivingEntity candidate, double range) {
        return candidate != this && candidate.level() == level() && candidate.isAlive() && candidate.isInWater()
                && !candidate.isSpectator() && canAttack(candidate) && distanceToSqr(candidate) <= range * range
                && !PelagicDepth.unsafeTarget(this, candidate)
                && (!(candidate instanceof Player player)
                || (!player.isCreative() && level().getDifficulty() != Difficulty.PEACEFUL));
    }

    static int attractionChancePoints(LivingEntity target) {
        if (target.hasEffect(MobEffects.GLOWING)) {
            return TOTAL_CHANCE_POINTS;
        }
        int chance = 0;
        for (EquipmentSlot slot : REFLECTIVE_SLOTS) {
            if (target.getItemBySlot(slot).is(REFLECTIVE_EQUIPMENT)) {
                chance += POINTS_PER_METAL_SLOT;
            }
        }
        return chance;
    }

    private boolean withinBiteRange(LivingEntity target) {
        return MakoMelee.box(target).distanceToSqr(getBoundingBox().getCenter()) <= BITE_RANGE * BITE_RANGE
                && MakoMelee.clearContact(this, target);
    }

    private enum AttackKind {
        RETALIATION(RETALIATION_RANGE), REFLECTION(DETECTION_RANGE), HUNT(DETECTION_RANGE);

        private final double range;

        AttackKind(double range) {
            this.range = range;
        }
    }

    private record Attack(LivingEntity target, AttackKind kind, @Nullable Path path) {
    }

    private final class AttackGoal extends Goal {
        @Nullable
        private Attack attack;
        private long nextHuntAt;
        private long nextReflectionAt;
        private long endsAt;
        private long nextPathAt;
        private boolean finished;

        private AttackGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.TARGET));
        }

        private boolean isHunting(UUID source) {
            return attack != null && attack.kind() == AttackKind.HUNT
                    && getTarget() == attack.target() && attack.target().getUUID().equals(source);
        }

        @Override
        public boolean canUse() {
            long now = level().getGameTime();
            if (now >= retaliationExpiresAt) {
                pendingRetaliation = null;
            }
            if (!isInWater()) {
                return false;
            }
            if (pendingRetaliation != null) {
                if (now < nextBiteAt) {
                    return false;
                }
                LivingEntity attacker = pendingRetaliation;
                pendingRetaliation = null;
                attack = prepareAttack(attacker, AttackKind.RETALIATION);
                if (attack != null) {
                    return true;
                }
            }
            if (getTarget() != null) {
                return false;
            }
            if (now < nextBiteAt) {
                return false;
            }
            if (nextReflectionAt == 0) {
                nextReflectionAt = now + 1 + getRandom().nextInt(REFLECTION_INTERVAL_TICKS);
                nextHuntAt = now + 1 + getRandom().nextInt(HUNT_INTERVAL_TICKS);
            }
            if (now >= nextReflectionAt) {
                nextReflectionAt = now + REFLECTION_INTERVAL_TICKS;
                attack = findAttack(AttackKind.REFLECTION);
                if (attack != null) {
                    return true;
                }
            }
            if (now >= nextHuntAt) {
                nextHuntAt = now + HUNT_INTERVAL_TICKS;
                if (getRandom().nextFloat() < HUNT_CHANCE) {
                    attack = findAttack(AttackKind.HUNT);
                    return attack != null;
                }
            }
            return false;
        }

        @Nullable
        private Attack findAttack(AttackKind kind) {
            var candidates = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(kind.range),
                    target -> validTarget(target, kind.range)
                            && (kind != AttackKind.HUNT || (!(target instanceof Player) && target.getType().is(PREY)))
                            && getSensing().hasLineOfSight(target));
            candidates.sort(Comparator.comparingDouble(Barracuda.this::distanceToSqr));
            if (kind == AttackKind.REFLECTION) {
                for (LivingEntity candidate : candidates) {
                    if (candidate.hasEffect(MobEffects.GLOWING)) {
                        Attack reachable = prepareAttack(candidate, kind);
                        if (reachable != null) {
                            return reachable;
                        }
                    }
                }
            }
            for (LivingEntity candidate : candidates) {
                if (kind == AttackKind.REFLECTION && (candidate.hasEffect(MobEffects.GLOWING)
                        || getRandom().nextInt(TOTAL_CHANCE_POINTS) >= attractionChancePoints(candidate))) {
                    continue;
                }
                Attack reachable = prepareAttack(candidate, kind);
                if (reachable != null) {
                    return reachable;
                }
            }
            return null;
        }

        @Nullable
        private Attack prepareAttack(LivingEntity target, AttackKind kind) {
            if (!validTarget(target, kind.range) || !getSensing().hasLineOfSight(target)) {
                return null;
            }
            if (withinBiteRange(target)) {
                return new Attack(target, kind, null);
            }
            Path path = getNavigation().createPath(target, 1);
            return path != null && path.canReach() && PelagicDepth.allowsPursuitPath(target, path)
                    ? new Attack(target, kind, path) : null;
        }

        @Override
        public void start() {
            setTarget(attack.target());
            if (getTarget() != attack.target()) {
                finished = true;
                return;
            }
            long now = level().getGameTime();
            finished = false;
            retaliatingAgainst = attack.kind() == AttackKind.RETALIATION ? attack.target() : null;
            endsAt = now + MAX_DASH_TICKS;
            nextPathAt = now;
            if (attack.path() != null) {
                finished = !getNavigation().moveTo(attack.path(), DASH_SPEED);
                nextPathAt += PATH_UPDATE_TICKS;
            }
            entityData.set(DASHING, attack.path() != null && !finished);
        }

        @Override
        public boolean canContinueToUse() {
            return !finished && attack != null && pendingRetaliation == null
                    && isInWater() && getTarget() == attack.target()
                    && validTarget(attack.target(), attack.kind().range) && level().getGameTime() < endsAt;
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
            long now = level().getGameTime();
            LivingEntity target = attack.target();
            getLookControl().setLookAt(target);
            if (withinBiteRange(target) && getSensing().hasLineOfSight(target)) {
                getNavigation().stop();
                entityData.set(DASHING, false);
                if (now >= nextBiteAt) {
                    nextBiteAt = now + BITE_COOLDOWN_TICKS;
                    finished = true;
                    doHurtTarget(target);
                }
                return;
            }
            if (now >= nextPathAt) {
                nextPathAt = now + PATH_UPDATE_TICKS;
                Path path = getNavigation().createPath(target, 1);
                finished = path == null || !path.canReach() || !PelagicDepth.allowsPursuitPath(target, path)
                        || !getNavigation().moveTo(path, DASH_SPEED);
                entityData.set(DASHING, !finished);
            }
        }

        @Override
        public void stop() {
            if (attack != null) {
                startCooldown(attack.kind(), level().getGameTime());
                if (getTarget() == attack.target()) {
                    setTarget(null);
                }
            }
            attack = null;
            retaliatingAgainst = null;
            getNavigation().stop();
            entityData.set(DASHING, false);
        }

        private void startCooldown(AttackKind kind, long now) {
            switch (kind) {
                case HUNT -> nextHuntAt = now + HUNT_COOLDOWN_TICKS;
                case REFLECTION -> nextReflectionAt = now + REFLECTION_COOLDOWN_TICKS;
                case RETALIATION -> { }
            }
        }
    }
}
