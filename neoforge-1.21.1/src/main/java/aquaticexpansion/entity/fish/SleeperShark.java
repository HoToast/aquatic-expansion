package aquaticexpansion.entity.fish;

import aquaticexpansion.mako.MakoMelee;
import net.minecraft.server.level.ServerLevel;

import net.minecraft.world.item.enchantment.EnchantmentHelper;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.worldgen.PelagicBiomes;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class SleeperShark extends AbstractSharkEntity {
    public static final String ID = "sleeper_shark";
    public static final float WIDTH = 1.55F;
    public static final float HEIGHT = 0.95F;
    private static final double BASE_SPEED = 0.30;
    private static final double CRUISE_SPEED = 1.0;
    private static final double HUNT_SPEED = 2.0;
    private static final double RETALIATION_SPEED = 1.90;
    private static final double SEARCH_RANGE = 16.0;
    private static final double CHASE_RANGE = 24.0;
    private static final double BITE_REACH = 1.1;
    private static final int CHASE_TICKS = 240;
    private static final int RETALIATION_TICKS = 160;
    private static final int BITE_INTERVAL = 40;
    private static final int BITE_HIT_TICK = 6;
    private static final int PATH_INTERVAL = 10;
    private static final int NO_BITE = Integer.MIN_VALUE;
    private static final TagKey<EntityType<?>> PREY = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, ID + "_prey"));
    private static final ResourceKey<DamageType> BITE_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, ID + "_bite"));
    private static final HuntSettings HUNT = new HuntSettings(PREY, SEARCH_RANGE, 20, 1.0F,
            HUNT_SPEED, BITE_REACH, CHASE_TICKS, 20, 20, CHASE_RANGE);
    private static final EntityDataAccessor<Integer> BITE_START =
            SynchedEntityData.defineId(SleeperShark.class, EntityDataSerializers.INT);

    @Nullable private LivingEntity attacker;
    @Nullable private LivingEntity pendingBite;
    private long retaliationUntil;
    private long nextBiteAt;
    private long biteAt;

    public SleeperShark(EntityType<? extends SleeperShark> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, BASE_SPEED).add(Attributes.ATTACK_DAMAGE, 7.0)
                .add(Attributes.FOLLOW_RANGE, CHASE_RANGE + SWIM_PATH_PADDING);
    }

    public static boolean checkSpawnRules(EntityType<SleeperShark> type, LevelAccessor level,
                                          MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) {
            return true;
        }
        if (!isMidnight(level, pos)) {
            return false;
        }
        AABB box = type.getDimensions().makeBoundingBox(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        for (BlockPos cell : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            var fluid = level.getFluidState(cell);
            if (!fluid.is(FluidTags.WATER) || cell.getY() + fluid.getHeight(level, cell) < box.maxY) {
                return false;
            }
        }
        return level.noCollision(box);
    }

    private static boolean isMidnight(LevelAccessor level, BlockPos pos) {
        return pos.getY() < 0 && level.getBiome(pos).is(PelagicBiomes.MIDNIGHT_ZONE);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BITE_START, NO_BITE);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new RetaliateGoal());
        addPredationGoal(1, HUNT);
        goalSelector.addGoal(2, new RandomSwimmingGoal(this, CRUISE_SPEED, 24) {
            @Override
            public boolean canUse() {
                return isInWater() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return isInWater() && super.canContinueToUse();
            }

            @Override
            protected Vec3 getPosition() {
                BlockPos current = blockPosition();
                if (current.getY() >= 0 && isMidnight(level(), current.atY(-8))) {
                    BlockPos below = current.below(8);
                    if (level().getFluidState(below).is(FluidTags.WATER)) {
                        return Vec3.atBottomCenterOf(below);
                    }
                }
                Vec3 candidate = super.getPosition();
                return candidate != null && (allowsHabitat(BlockPos.containing(candidate))
                        || current.getY() >= 0 && candidate.y < getY()) ? candidate : null;
            }
        });
    }

    private boolean staysInMidnight() {
        var pos = blockPosition();
        return isMidnight(level(), pos) || pos.getY() >= 0 && isMidnight(level(), pos.atY(-8));
    }

    private boolean allowsHabitat(BlockPos pos) {
        return !staysInMidnight() || isMidnight(level(), pos);
    }

    @Override
    protected boolean isAllowedPrey(LivingEntity prey) {
        return opponent(prey) && activeAttacker() == null && allowsHabitat(prey.blockPosition());
    }

    @Override
    protected int predationCandidateLimit() {
        return 4;
    }

    @Override
    protected boolean isPredationPathAllowed(LivingEntity prey, Path path) {
        if (!staysInMidnight()) {
            return true;
        }
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
            if (!isMidnight(level(), path.getNode(i).asBlockPos())) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected boolean isWithinPredationBiteRange(LivingEntity target, double reach) {
        AABB a = getBoundingBox();
        AABB b = MakoMelee.box(target);
        double dx = Math.max(0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
        double dy = Math.max(0, Math.max(a.minY - b.maxY, b.minY - a.maxY));
        double dz = Math.max(0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
        return dx * dx + dy * dy + dz * dz <= reach * reach && MakoMelee.clearContact(this, target);
    }

    @Override
    protected int predationKillCooldownTicks() {
        return 40 * 20;
    }

    @Override
    protected int predationBiteLimit() {
        return Integer.MAX_VALUE;
    }

    private boolean opponent(LivingEntity target) {
        return target != this && target.isAlive() && target.isInWater() && canAttack(target)
                && (!(target instanceof Player player) || !player.isCreative() && !player.isSpectator()
                    && level().getDifficulty() != Difficulty.PEACEFUL);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && isAlive() && source.getEntity() instanceof LivingEntity aggressor
                && opponent(aggressor) && allowsHabitat(aggressor.blockPosition())
                && distanceToSqr(aggressor) <= CHASE_RANGE * CHASE_RANGE
                && (attacker == null || attacker == aggressor || getTarget() != attacker)) {
            attacker = aggressor;
            retaliationUntil = level().getGameTime() + RETALIATION_TICKS;
            if (getTarget() != aggressor) {
                setTarget(null);
                getNavigation().stop();
                cancelPendingBite();
            }
        }
        return hurt;
    }

    @Nullable
    private LivingEntity activeAttacker() {
        if (attacker != null && (level().getGameTime() >= retaliationUntil || !opponent(attacker)
                || !allowsHabitat(attacker.blockPosition()) || distanceToSqr(attacker) > CHASE_RANGE * CHASE_RANGE)) {
            attacker = null;
        }
        return attacker;
    }

    private boolean face(LivingEntity victim) {
        var direction = victim.position().subtract(position());
        if (direction.horizontalDistanceSqr() < 1.0E-6) {
            return true;
        }
        float yaw = (float) (Mth.atan2(-direction.x, direction.z) * Mth.RAD_TO_DEG);
        setYRot(Mth.approachDegrees(getYRot(), yaw, 15.0F));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
        return Math.abs(Mth.wrapDegrees(yaw - getYRot())) <= 30.0F;
    }

    private boolean canBite(LivingEntity victim) {
        LivingEntity aggressor = activeAttacker();
        return isInWater() && victim == getTarget() && opponent(victim) && allowsHabitat(victim.blockPosition())
                && (aggressor == null ? victim.getType().is(PREY) : victim == aggressor)
                && isWithinPredationBiteRange(victim, BITE_REACH) && getSensing().hasLineOfSight(victim);
    }

    @Override
    protected boolean tryBite(Entity target) {
        if (level().isClientSide || !(target instanceof LivingEntity victim) || !canBite(victim)) {
            return false;
        }
        getNavigation().stop();
        long now = level().getGameTime();
        if (!face(victim) || now < nextBiteAt) {
            return false;
        }
        pendingBite = victim;
        biteAt = now + BITE_HIT_TICK;
        nextBiteAt = now + BITE_INTERVAL;
        entityData.set(BITE_START, (int) now);
        return true;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        return tryBite(target);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || pendingBite == null) {
            return;
        }
        if (!isAlive() || isNoAi() || !isInWater() || getTarget() != pendingBite) {
            cancelPendingBite();
        } else if (level().getGameTime() >= biteAt) {
            LivingEntity victim = pendingBite;
            pendingBite = null;
            if (canBite(victim) && face(victim)) {
                applyBite(victim);
            }
        }
    }

    private void applyBite(LivingEntity victim) {
        double adjustment = switch (level().getDifficulty()) {
            case EASY -> -1.0;
            case HARD -> 1.0;
            default -> 0.0;
        };
        var type = level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(BITE_DAMAGE);
        var source = new DamageSource(type, this);
        if (victim.hurt(source, (float) (getAttributeValue(Attributes.ATTACK_DAMAGE) + adjustment))) {
            setLastHurtMob(victim);
            if (level() instanceof ServerLevel server) EnchantmentHelper.doPostAttackEffects(server, victim, source);
            recordPredationHit(victim);
        }
    }

    private void cancelPendingBite() {
        if (pendingBite != null) {
            pendingBite = null;
            entityData.set(BITE_START, NO_BITE);
        }
    }

    public float biteAnimationTicks(float ageInTicks) {
        int started = entityData.get(BITE_START);
        return started == NO_BITE ? -1.0F
                : Math.max(0, (int) level().getGameTime() - started + ageInTicks - tickCount);
    }

    private final class RetaliateGoal extends Goal {
        @Nullable private LivingEntity victim;
        private long nextPathAt;
        private boolean failed;

        private RetaliateGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            return isInWater() && activeAttacker() != null;
        }

        @Override
        public void start() {
            victim = activeAttacker();
            setTarget(victim);
            setMotion(Motion.PREDATE);
            nextPathAt = 0;
            failed = false;
        }

        @Override
        public boolean canContinueToUse() {
            return !failed && victim != null && victim == getTarget() && victim == activeAttacker() && isInWater();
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
            getLookControl().setLookAt(victim);
            if (canBite(victim)) {
                tryBite(victim);
                return;
            }
            long now = level().getGameTime();
            if (now >= nextPathAt) {
                nextPathAt = now + PATH_INTERVAL;
                var path = getNavigation().createPath(victim, 1);
                failed = path == null || !path.canReach() || !isPredationPathAllowed(victim, path)
                        || !getNavigation().moveTo(path, RETALIATION_SPEED);
            }
        }

        @Override
        public void stop() {
            if (getTarget() == victim) {
                setTarget(null);
            }
            if (attacker == victim) {
                attacker = null;
            }
            victim = null;
            getNavigation().stop();
            setMotion(Motion.SWIM);
        }
    }
}
