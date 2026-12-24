package aquaticexpansion.entity.monster;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.worldgen.PelagicBiomes;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.phys.Vec3;

public final class SkeletonFish extends Monster {
    public static final String ID = "skeleton_fish";
    private static final double SWIM_SPEED = 0.45;
    private static final double PURSUIT_MULTIPLIER = 1.5;
    private static final double FOLLOW_RANGE = 16.0;
    private static final double MAX_HEALTH = 16.0;
    private static final int EASY_BITE_DAMAGE = 4, NORMAL_BITE_DAMAGE = 5, HARD_BITE_DAMAGE = 6;
    private static final int BITE_INTERVAL = 20;
    private static final int BITE_CONTACT = 6;
    private static final int FLOP_INTERVAL = 20;
    private static final int NATURAL_SPAWN_CHANCE_DENOMINATOR = 40;
    private static final int SEA_LEVEL_SPAWN_OFFSET = 5;
    private static final ResourceKey<DamageType> BITE_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "skeleton_fish_bite"));
    private static final EntityDataAccessor<Long> BITE_START = SynchedEntityData.defineId(SkeletonFish.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> FLOP_START = SynchedEntityData.defineId(SkeletonFish.class, EntityDataSerializers.LONG);
    private long nextFlop;

    public SkeletonFish(EntityType<? extends SkeletonFish> type, Level level) {
        super(type, level);
        // Random swimming rejects destinations with a nonzero pathfinding malus.
        setPathfindingMalus(BlockPathTypes.WATER, 0.0F);
        moveControl = new SmoothSwimmingMoveControl(this, 85, 10, 0.02F, 0.0F, false);
        lookControl = new LookControl(this) {
            @Override
            protected boolean resetXRotOnTick() {
                // Keep the swim controller's pitch between ticks while following a patrol path.
                return !mob.isInWater() || mob.getNavigation().isDone() || mob.getTarget() != null || isLookingAtTarget();
            }
        };
        xpReward = 5;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMonsterAttributes().add(Attributes.MAX_HEALTH, MAX_HEALTH).add(Attributes.MOVEMENT_SPEED, SWIM_SPEED)
                .add(Attributes.FOLLOW_RANGE, FOLLOW_RANGE).add(Attributes.ATTACK_DAMAGE, NORMAL_BITE_DAMAGE);
    }

    public static boolean checkSpawnRules(EntityType<SkeletonFish> type, ServerLevelAccessor level,
                                          MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (level.getDifficulty() == Difficulty.PEACEFUL || !level.getFluidState(pos).is(FluidTags.WATER)) return false;
        if (reason != MobSpawnType.NATURAL) return true;

        var biome = level.getBiome(pos);
        return (biome.is(BiomeTags.IS_OCEAN) || PelagicBiomes.isLayer(biome))
                && pos.getY() < level.getSeaLevel() - SEA_LEVEL_SPAWN_OFFSET
                && level.getFluidState(pos.below()).is(FluidTags.WATER)
                && level.getBrightness(LightLayer.BLOCK, pos) == 0
                && isDarkEnoughToSpawn(level, pos, random)
                && random.nextInt(NATURAL_SPAWN_CHANCE_DENOMINATOR) == 0;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(BITE_START, -1L);
        entityData.define(FLOP_START, -1L);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new BiteGoal());
        // Keep the vanilla despawn timer independent of whether this fish can start a cruise.
        goalSelector.addGoal(5, new RandomStrollGoal(this, 1.0, 20, false) {
            @Override public boolean canUse() { return isInWater() && super.canUse(); }
            @Override public boolean canContinueToUse() { return isInWater() && super.canContinueToUse(); }
            @Override protected Vec3 getPosition() { return BehaviorUtils.getRandomSwimmablePos(SkeletonFish.this, 10, 7); }
        });
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WaterBoundPathNavigation(this, level);
    }

    @Override
    public boolean checkSpawnObstruction(LevelReader level) {
        return level.isUnobstructed(this);
    }

    @Override public MobType getMobType() { return MobType.UNDEAD; }
    @Override public boolean canBreatheUnderwater() { return true; }
    @Override protected SoundEvent getAmbientSound() { return SoundEvents.SKELETON_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.SKELETON_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.SKELETON_DEATH; }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypeTags.IS_DROWNING) || super.isInvulnerableTo(source);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || !isAlive()) return;
        long now = level().getGameTime();
        if (isInWaterOrBubble()) {
            entityData.set(FLOP_START, -1L);
            return;
        }
        if (entityData.get(FLOP_START) < 0L) {
            entityData.set(FLOP_START, now);
            getNavigation().stop();
        }
        if (isSunBurnTick()) setSecondsOnFire(8);
        if (!isNoAi() && onGround() && now >= nextFlop) {
            nextFlop = now + FLOP_INTERVAL;
            setDeltaMovement(getDeltaMovement().add(random.triangle(0.0, 0.06), 0.26, random.triangle(0.0, 0.06)));
            setOnGround(false);
            hasImpulse = true;
            playSound(SoundEvents.SKELETON_STEP, getSoundVolume(), getVoicePitch());
        }
    }

    @Override
    public void travel(Vec3 input) {
        if (isEffectiveAi() && isInWater()) {
            moveRelative(getSpeed(), input.normalize());
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(0.9));
        } else {
            super.travel(isInWater() ? input : Vec3.ZERO);
        }
    }

    public float biteTicks(float partialTick) { return animationAge(entityData.get(BITE_START), partialTick); }
    public float flopTicks(float partialTick) { return animationAge(entityData.get(FLOP_START), partialTick); }

    private float animationAge(long start, float partialTick) {
        return start < 0 ? -1 : Math.max(0, level().getGameTime() - start) + partialTick;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        if (!(target instanceof Player player) || !canAttack(player) || !isInWater()) return false;
        var type = level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(BITE_DAMAGE);
        int damage = switch (level().getDifficulty()) {
            case PEACEFUL -> 0;
            case EASY -> EASY_BITE_DAMAGE;
            case NORMAL -> NORMAL_BITE_DAMAGE;
            case HARD -> HARD_BITE_DAMAGE;
        };
        if (damage == 0 || !target.hurt(new DamageSource(type, this), damage)) return false;
        setLastHurtMob(target);
        return true;
    }

    private final class BiteGoal extends Goal {
        private long nextPath, nextBite;
        private LivingEntity pending;

        BiteGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override
        public boolean canUse() {
            var target = getTarget();
            return isInWater() && target instanceof Player && target.isAlive() && canAttack(target)
                    && distanceToSqr(target) <= FOLLOW_RANGE * FOLLOW_RANGE;
        }

        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void stop() {
            pending = null;
            getNavigation().stop();
        }

        @Override
        public void tick() {
            var target = getTarget();
            if (target == null) return;
            long now = level().getGameTime();
            getLookControl().setLookAt(target, 30.0F, 30.0F);
            boolean canBite = isWithinMeleeAttackRange(target) && getSensing().hasLineOfSight(target);
            if (pending != null && biteTicks(0) >= BITE_CONTACT) {
                if (pending == target && canBite) doHurtTarget(target);
                pending = null;
            }
            if (canBite) {
                getNavigation().stop();
                if (now >= nextBite) {
                    nextBite = now + BITE_INTERVAL;
                    entityData.set(BITE_START, now);
                    pending = target;
                }
            } else if (now >= nextPath) {
                nextPath = now + 6;
                getNavigation().moveTo(target, PURSUIT_MULTIPLIER);
            }
        }
    }
}
