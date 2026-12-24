package aquaticexpansion.entity.fish;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.world.item.enchantment.EnchantmentHelper;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.worldgen.PelagicBiomes;
import java.util.Comparator;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class GiantGrouper extends AbstractMarineFish {
    public static final String ID = "giant_grouper";
    public static final float WIDTH = 1.30F;
    public static final float HEIGHT = 1.0F;
    private static final int MAX_NATURAL_SPAWN_Y = 52;
    private static final double BASE_SPEED = 0.30;
    private static final double CHASE_SPEED = 1.35;
    private static final double RETALIATION_SPEED = 1.5;
    private static final double SEARCH_RANGE = 12.0;
    private static final double CHASE_RANGE = 18.0;
    private static final double MOUTH_OFFSET = 0.98;
    private static final double BITE_REACH = 0.90;
    private static final int BITE_HIT_TICK = 5;
    private static final int BITE_TICKS = 10;
    private static final int BITE_COOLDOWN = 24;
    private static final double SUCTION_RANGE = 3.5;
    private static final double SUCTION_CONE_COSINE = Mth.SQRT_OF_TWO / 2.0;
    private static final double SUCTION_IMPULSE = 0.085;
    private static final double MAX_PULL_SPEED = 0.24;
    private static final int SUCTION_TICKS = 18;
    private static final int SUCTION_FIRST_TICK = 4;
    private static final int SUCTION_LAST_TICK = 10;
    private static final int SUCTION_COOLDOWN = 50;
    private static final int HUNT_COOLDOWN = 200;
    private static final int KILL_COOLDOWN = 30 * 20;
    private static final int RETALIATION_TICKS = 180;
    private static final TagKey<EntityType<?>> PREY = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, ID + "_prey"));
    private static final ResourceKey<DamageType> BITE_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, ID + "_bite"));
    private static final Motion[] MOTIONS = Motion.values();
    private static final EntityDataAccessor<Byte> MOTION =
            SynchedEntityData.defineId(GiantGrouper.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> MOTION_START =
            SynchedEntityData.defineId(GiantGrouper.class, EntityDataSerializers.INT);

    @Nullable private LivingEntity attacker;
    private long retaliationUntil;
    private long nextBiteAt;
    private long nextSuctionAt;
    private long huntReadyAt;
    private Motion combatMotion = Motion.IDLE;

    public GiantGrouper(EntityType<? extends GiantGrouper> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 30).add(Attributes.MOVEMENT_SPEED, BASE_SPEED)
                .add(Attributes.ATTACK_DAMAGE, 6).add(Attributes.FOLLOW_RANGE, CHASE_RANGE + SWIM_PATH_PADDING);
    }

    public static boolean checkSpawnRules(EntityType<GiantGrouper> type, LevelAccessor level,
                                          MobSpawnType reason, BlockPos pos, RandomSource random) {
        boolean natural = reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION;
        if ((natural && pos.getY() > MAX_NATURAL_SPAWN_Y)
                || !water(level, pos) || !water(level, pos.above()) || !water(level, pos.below())) {
            return false;
        }
        if (!natural) {
            return true;
        }
        var biome = level.getBiome(pos);
        if (biome.is(Biomes.DEEP_LUKEWARM_OCEAN) || biome.is(Biomes.DEEP_OCEAN)) {
            return true;
        }
        return pos.getY() < 0 && biome.is(PelagicBiomes.MIDNIGHT_ZONE);
    }

    private static boolean water(LevelAccessor level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(1, new HuntGoal());
        goalSelector.addGoal(2, new RandomSwimmingGoal(this, 1.0, 35) {
            @Override
            public boolean canUse() {
                return isInWaterOrBubble() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return isInWaterOrBubble() && super.canContinueToUse();
            }

            @Override
            protected Vec3 getPosition() {
                Vec3 candidate = super.getPosition();
                if (candidate == null) {
                    return null;
                }
                BlockPos pos = BlockPos.containing(candidate);
                for (int depth = 0; depth < 9 && water(level(), pos); depth++, pos = pos.below()) {
                    BlockPos floor = pos.below();
                    if (level().getBlockState(floor).isFaceSturdy(level(), floor, Direction.UP)) {
                        BlockPos cruise = pos.above(2);
                        return water(level(), cruise) && water(level(), cruise.above())
                                ? Vec3.atBottomCenterOf(cruise) : null;
                    }
                }
                return candidate.y <= getY() + 1 && candidate.y < level().getSeaLevel() - 4 ? candidate : null;
            }
        });
    }

    @Override
    protected double strandedHopScale() {
        return 0.0;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MOTION, (byte) Motion.IDLE.ordinal());
        builder.define(MOTION_START, 0);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide) {
            Motion next = isAlive() && isInWater() && !isNoAi()
                    ? combatMotion != Motion.IDLE ? combatMotion
                    : getNavigation().isDone() ? Motion.IDLE : Motion.SWIM
                    : Motion.IDLE;
            if (next != motion()) {
                entityData.set(MOTION_START, (int) level().getGameTime());
                entityData.set(MOTION, (byte) next.ordinal());
            }
        }
    }

    public Motion motion() {
        return MOTIONS[entityData.get(MOTION)];
    }

    public float motionTicks(float ageInTicks) {
        return Math.max(0, (int) level().getGameTime() - entityData.get(MOTION_START) + ageInTicks - tickCount);
    }

    @Override
    public boolean hurt(DamageSource source, float damage) {
        boolean hit = super.hurt(source, damage);
        if (hit && !level().isClientSide && isAlive() && source.getEntity() instanceof LivingEntity mob
                && validTarget(mob, CHASE_RANGE)) {
            attacker = mob;
            retaliationUntil = level().getGameTime() + RETALIATION_TICKS;
        }
        return hit;
    }

    private boolean validTarget(LivingEntity target, double range) {
        return target != this && target.level() == level() && target.isAlive() && target.isInWater()
                && !target.isSpectator() && level().getDifficulty() != Difficulty.PEACEFUL
                && (!(target instanceof Player player) || !player.isCreative())
                && canAttack(target) && distanceToSqr(target) <= range * range;
    }

    private boolean isPrey(LivingEntity target) {
        return target.getType().is(PREY) && !(target instanceof Player)
                && target.getBbWidth() <= 1.1F && target.getBbHeight() <= 0.8F;
    }

    private Vec3 forward() {
        return Vec3.directionFromRotation(0, getYRot());
    }

    private Vec3 mouth() {
        return position().add(0, HEIGHT * 0.48, 0).add(forward().scale(MOUTH_OFFSET));
    }

    private boolean visibleInFront(LivingEntity target) {
        Vec3 offset = target.getBoundingBox().getCenter().subtract(mouth());
        return offset.lengthSqr() > 1.0E-6 && forward().dot(offset.normalize()) >= SUCTION_CONE_COSINE
                && clearShot(target);
    }

    private boolean withinBite(LivingEntity target) {
        Vec3 toward = target.getBoundingBox().getCenter().subtract(getBoundingBox().getCenter());
        return target.getBoundingBox().distanceToSqr(mouth()) <= BITE_REACH * BITE_REACH
                && forward().dot(toward.normalize()) >= 0.45 && clearShot(target);
    }

    private boolean clearShot(LivingEntity target) {
        return getSensing().hasLineOfSight(target)
                && level().clip(new ClipContext(mouth(), target.getBoundingBox().getCenter(),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    private boolean bite(LivingEntity target) {
        double damage = getAttributeValue(Attributes.ATTACK_DAMAGE) + switch (level().getDifficulty()) {
            case EASY -> -2;
            case HARD -> 2;
            default -> 0;
        };
        var type = level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(BITE_DAMAGE);
        var source = new DamageSource(type, this);
        if (target.hurt(source, (float) damage)) {
            if (level() instanceof ServerLevel server) EnchantmentHelper.doPostAttackEffects(server, target, source);
            setLastHurtMob(target);
            return target.isDeadOrDying();
        }
        return false;
    }

    public enum Motion { IDLE, SWIM, CHASE, BITE, SUCTION }

    private final class HuntGoal extends Goal {
        @Nullable private LivingEntity target;
        private boolean retaliation;
        private boolean finished;
        private long nextSearch;
        private long chaseEnds;
        private long nextPath;
        private long actionStarted;

        private HuntGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            long now = level().getGameTime();
            if (!isInWater() || level().getDifficulty() == Difficulty.PEACEFUL) {
                return false;
            }
            var aggressor = activeAttacker(now);
            retaliation = aggressor != null;
            if (retaliation) {
                target = aggressor;
                return true;
            }
            if (now < huntReadyAt || now < nextSearch) {
                return false;
            }
            nextSearch = now + 30;
            target = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(SEARCH_RANGE),
                            prey -> isPrey(prey) && validTarget(prey, SEARCH_RANGE)
                                    && getSensing().hasLineOfSight(prey))
                    .stream().min(Comparator.comparingDouble(GiantGrouper.this::distanceToSqr)).orElse(null);
            return target != null;
        }

        @Nullable
        private LivingEntity activeAttacker(long now) {
            if (attacker != null && (now >= retaliationUntil || !validTarget(attacker, CHASE_RANGE))) {
                attacker = null;
            }
            return attacker;
        }

        @Override
        public void start() {
            chaseEnds = level().getGameTime() + RETALIATION_TICKS;
            nextPath = 0;
            finished = false;
            combatMotion = Motion.CHASE;
            setTarget(target);
        }

        @Override
        public boolean canContinueToUse() {
            long now = level().getGameTime();
            return !finished && now < chaseEnds && isInWater() && target != null && target == getTarget()
                    && validTarget(target, CHASE_RANGE) && (retaliation
                    ? activeAttacker(now) == target : activeAttacker(now) == null && isPrey(target));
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
            var toward = target.position().subtract(position());
            if (toward.horizontalDistanceSqr() > 1.0E-6) {
                float facing = (float) (Mth.atan2(-toward.x, toward.z) * Mth.RAD_TO_DEG);
                setYRot(Mth.approachDegrees(getYRot(), facing, 12.0F));
                yBodyRot = getYRot();
                setYHeadRot(getYRot());
            }
            long elapsed = now - actionStarted;
            switch (combatMotion) {
                case BITE -> {
                    if (elapsed == BITE_HIT_TICK && withinBite(target)) {
                        if (bite(target) && !retaliation) {
                            huntReadyAt = now + KILL_COOLDOWN;
                        }
                    }
                    if (elapsed >= BITE_TICKS) {
                        combatMotion = Motion.CHASE;
                    }
                }
                case SUCTION -> {
                    if (elapsed >= SUCTION_TICKS) {
                        if (now >= nextBiteAt && withinBite(target)) {
                            begin(Motion.BITE, now);
                        } else {
                            finished = true;
                        }
                    } else if (elapsed >= SUCTION_FIRST_TICK && elapsed <= SUCTION_LAST_TICK) {
                        pull();
                    }
                }
                case CHASE -> {
                    if (withinBite(target)) {
                        getNavigation().stop();
                        if (now >= nextBiteAt) {
                            begin(Motion.BITE, now);
                        }
                    } else if (!retaliation && now >= nextSuctionAt && inSuctionCone()) {
                        begin(Motion.SUCTION, now);
                    } else if (now >= nextPath) {
                        nextPath = now + 12;
                        var path = getNavigation().createPath(target, 1);
                        finished = path == null || !path.canReach()
                                || !getNavigation().moveTo(path, retaliation ? RETALIATION_SPEED : CHASE_SPEED);
                    }
                }
                default -> { }
            }
        }

        private void begin(Motion motion, long now) {
            getNavigation().stop();
            combatMotion = motion;
            actionStarted = now;
            if (motion == Motion.BITE) {
                nextBiteAt = now + BITE_COOLDOWN;
            } else {
                nextSuctionAt = now + SUCTION_TICKS + SUCTION_COOLDOWN;
            }
        }

        private boolean inSuctionCone() {
            return isPrey(target) && target.getBoundingBox().getCenter().distanceToSqr(mouth())
                    <= SUCTION_RANGE * SUCTION_RANGE && visibleInFront(target);
        }

        private void pull() {
            if (!inSuctionCone()) {
                return;
            }
            Vec3 towardMouth = mouth().subtract(target.getBoundingBox().getCenter());
            // Stop pulling at the lips rather than letting a short impulse flip the prey through the fish.
            double distance = towardMouth.length();
            if (distance < 0.35) {
                return;
            }
            Vec3 direction = towardMouth.scale(1.0 / distance);
            Vec3 velocity = target.getDeltaMovement();
            double impulse = Math.min(SUCTION_IMPULSE, MAX_PULL_SPEED - velocity.dot(direction));
            if (impulse > 0) {
                target.setDeltaMovement(velocity.add(direction.scale(impulse)));
                target.hasImpulse = true;
            }
        }

        @Override
        public void stop() {
            if (getTarget() == target) {
                setTarget(null);
            }
            if (retaliation && attacker == target) {
                attacker = null;
            }
            if (!retaliation) {
                huntReadyAt = Math.max(huntReadyAt, level().getGameTime() + HUNT_COOLDOWN);
            }
            target = null;
            getNavigation().stop();
            combatMotion = Motion.IDLE;
        }
    }
}
