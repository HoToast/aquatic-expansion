package aquaticexpansion.entity.fish;

import aquaticexpansion.mako.MakoMelee;
import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.worldgen.PelagicBiomes;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class SeaDrake extends AbstractMarinePredator implements Enemy {
    public static final String ID = "sea_drake";
    public static final float WIDTH = 1.8F;
    public static final float HEIGHT = 1.4F;
    public static final float BODY_PIVOT = 0.75F;
    public static final float MAX_SWIM_PITCH = 45.0F;
    public static final int BITE_HIT_TICK = 7;
    public static final int BITE_DURATION_TICKS = 13;

    private static final double BASE_SPEED = 0.40;
    private static final double CHASE_SPEED = 1.8;
    private static final double SEARCH_RANGE = 24.0;
    private static final double CHASE_RANGE = 32.0;
    private static final int MAX_CHASE_TICKS = 400;
    private static final float BASE_BITE_DAMAGE = 7.0F;
    private static final float BASE_TAIL_DAMAGE = 6.0F;
    private static final int ATTACK_INTERVAL = 32;
    private static final int TAIL_INTERVAL = 100;
    private static final int TAIL_SCAN_INTERVAL = 10;
    private static final double SNOUT_DISTANCE = 2.04;
    private static final double BITE_PADDING = 0.60;
    private static final double TAIL_RANGE = 3.25;
    private static final double TAIL_PADDING = 0.28;
    private static final double TAIL_KNOCKBACK = 1.10;
    private static final int MIN_DEPTH = 22;
    private static final double SPAWN_MARGIN = 0.30;
    private static final double SPAWN_SEPARATION = 32.0;
    private static final int POSE_HISTORY = 18;
    private static final float STEER_YAW = 6.0F;
    private static final float STEER_PITCH = 5.0F;

    private static final TagKey<EntityType<?>> PREY = TagKey.create(Registries.ENTITY_TYPE, key(ID + "_prey"));
    private static final HuntSettings HUNT = new HuntSettings(PREY, SEARCH_RANGE, 16, 1.0F, CHASE_SPEED,
            SNOUT_DISTANCE + BITE_PADDING, MAX_CHASE_TICKS, 20, 20, CHASE_RANGE);
    private static final ResourceKey<DamageType> BITE_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, key(ID + "_bite"));
    private static final ResourceKey<DamageType> TAIL_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, key(ID + "_tail"));
    private static final Attack[] ATTACKS = Attack.values();
    private static final EntityDataAccessor<Byte> ATTACK = SynchedEntityData.defineId(SeaDrake.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> ATTACK_START = SynchedEntityData.defineId(SeaDrake.class, EntityDataSerializers.INT);

    private final Set<UUID> tailHits = new HashSet<>();
    private final float[] yawHistory = new float[POSE_HISTORY];
    private final float[] pitchHistory = new float[POSE_HISTORY];
    @Nullable private Vec3 lastPosePosition;
    private int poseCursor;
    @Nullable private LivingEntity biteTarget;
    private long attackStartedAt;
    private long nextAttackAt;
    private long nextTailAt;
    private long nextTailScanAt;
    private float attackYaw;
    private float attackPitch;

    public SeaDrake(EntityType<? extends SeaDrake> type, Level level) {
        super(type, level);
        moveControl = new SmoothSwimmingMoveControl(this, (int) MAX_SWIM_PITCH, (int) STEER_YAW, 0.02F, 0.1F, false);
    }

    private static ResourceLocation key(String path) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 50).add(Attributes.MOVEMENT_SPEED, BASE_SPEED)
                .add(Attributes.FOLLOW_RANGE, SEARCH_RANGE).add(Attributes.ATTACK_DAMAGE, BASE_BITE_DAMAGE);
    }

    public static boolean checkSpawnRules(EntityType<SeaDrake> type, LevelAccessor level, MobSpawnType reason,
                                          BlockPos pos, RandomSource random) {
        if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) {
            return true;
        }
        var biome = level.getBiome(pos);
        if (level.getDifficulty() == Difficulty.PEACEFUL
                || !PelagicBiomes.isVanillaDeepOcean(biome) && !biome.is(PelagicBiomes.MIDNIGHT_ZONE)
                || pos.getY() > level.getSeaLevel() - MIN_DEPTH) {
            return false;
        }

        AABB clearance = type.getSpawnAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5)
                .inflate(SPAWN_MARGIN, 0.0, SPAWN_MARGIN).expandTowards(0, 0.35, 0);
        for (BlockPos cell : BlockPos.betweenClosed(BlockPos.containing(clearance.minX, clearance.minY, clearance.minZ),
                BlockPos.containing(clearance.maxX, clearance.maxY, clearance.maxZ))) {
            var fluid = level.getFluidState(cell);
            if (!fluid.is(FluidTags.WATER)
                    || cell.getY() + fluid.getHeight(level, cell) < Math.min(cell.getY() + 1.0, clearance.maxY)) {
                return false;
            }
        }
        return level.noCollision(clearance) && level.getEntitiesOfClass(SeaDrake.class,
                clearance.inflate(SPAWN_SEPARATION, 16.0, SPAWN_SEPARATION), SeaDrake::isAlive).isEmpty();
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return true;
    }

    @Override
    public SoundSource getSoundSource() {
        return SoundSource.HOSTILE;
    }

    @Override
    public int getMaxSpawnClusterSize() {
        return 1;
    }

    @Override
    protected double strandedHopScale() {
        return 0.0;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ATTACK, (byte) Attack.NONE.ordinal());
        builder.define(ATTACK_START, 0);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        addPredationGoal(1, HUNT);
        addCruiseGoal(2, 1.0);
    }

    @Override
    protected int predationCandidateLimit() {
        return 4;
    }

    @Override
    protected int predationBiteLimit() {
        return Integer.MAX_VALUE;
    }

    @Override
    protected boolean isAllowedPrey(LivingEntity prey) {
        return level().getDifficulty() != Difficulty.PEACEFUL && !prey.isSpectator() && !isAlliedTo(prey)
                && (!(prey instanceof Player player) || !player.isCreative());
    }

    @Override
    protected boolean isWithinPredationBiteRange(LivingEntity target, double reach) {
        return MakoMelee.box(target).distanceToSqr(bodyPivot()) <= reach * reach;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        return tryBite(target);
    }

    @Override
    protected boolean tryBite(Entity target) {
        if (level().isClientSide || attack() != Attack.NONE || !(target instanceof LivingEntity prey) || !validOpponent(prey)
                || prey != getTarget() || !isInWater()
                || !isWithinPredationBiteRange(prey, SNOUT_DISTANCE + BITE_PADDING)) {
            return false;
        }
        getNavigation().stop();
        Vec3 toward = MakoMelee.box(prey).getCenter().subtract(bodyPivot());
        float yaw = (float) (Mth.atan2(-toward.x, toward.z) * Mth.RAD_TO_DEG);
        float pitch = (float) (Mth.atan2(-toward.y, toward.horizontalDistance()) * Mth.RAD_TO_DEG);
        setYRot(Mth.approachDegrees(getYRot(), yaw, STEER_YAW));
        setXRot(Mth.approachDegrees(getXRot(), Mth.clamp(pitch, -MAX_SWIM_PITCH, MAX_SWIM_PITCH), STEER_PITCH));
        if (level().getGameTime() < nextAttackAt || Math.abs(Mth.wrapDegrees(yaw - getYRot())) > 22.0F
                || !mouthTouches(prey)) {
            return false;
        }
        biteTarget = prey;
        startAttack(Attack.BITE);
        return true;
    }

    private void startAttack(Attack attack) {
        attackStartedAt = level().getGameTime();
        nextAttackAt = attackStartedAt + ATTACK_INTERVAL;
        attackYaw = getYRot();
        attackPitch = Mth.clamp(getXRot(), -MAX_SWIM_PITCH, MAX_SWIM_PITCH);
        entityData.set(ATTACK_START, (int) attackStartedAt);
        entityData.set(ATTACK, (byte) attack.ordinal());
        if (attack == Attack.TAIL) {
            nextTailAt = attackStartedAt + TAIL_INTERVAL;
        }
        getNavigation().stop();
        setDeltaMovement(getDeltaMovement().scale(0.35));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        long now = level().getGameTime();
        Attack action = attack();
        if (action != Attack.NONE) {
            int elapsed = (int) (now - attackStartedAt);
            int duration = action == Attack.BITE ? BITE_DURATION_TICKS : SeaDrakeTailSweep.DURATION_TICKS;
            if (!isAlive() || !isInWater() || elapsed >= duration || level().getDifficulty() == Difficulty.PEACEFUL) {
                entityData.set(ATTACK, (byte) Attack.NONE.ordinal());
                tailHits.clear();
                biteTarget = null;
                return;
            }
            getNavigation().stop();
            setYRot(attackYaw);
            setXRot(attackPitch);
            if (action == Attack.BITE && elapsed >= BITE_HIT_TICK && biteTarget != null) {
                LivingEntity victim = biteTarget;
                biteTarget = null;
                if (victim == getTarget() && validOpponent(victim) && mouthTouches(victim)) {
                    dealDamage(victim, BITE_DAMAGE, (float) getAttributeValue(Attributes.ATTACK_DAMAGE));
                }
            } else if (action == Attack.TAIL && elapsed >= SeaDrakeTailSweep.WINDUP_TICKS
                    && elapsed <= SeaDrakeTailSweep.SWEEP_END_TICK) {
                sweep(elapsed);
            }
            return;
        }
        if (isInWater() && getTarget() != null && now >= nextAttackAt && now >= nextTailAt && now >= nextTailScanAt) {
            nextTailScanAt = now + TAIL_SCAN_INTERVAL;
            if (nearbyOpponents().stream().anyMatch(this::behindWithinTailRange)) {
                startAttack(Attack.TAIL);
            }
        }
    }

    private boolean validOpponent(LivingEntity victim) {
        return victim != this && victim.isAlive() && victim.isInWater() && victim.getType().is(PREY) && isAllowedPrey(victim)
                && canAttack(victim);
    }

    private Vec3 bodyPivot() {
        return position().add(0, BODY_PIVOT, 0);
    }

    private boolean mouthTouches(LivingEntity victim) {
        Vec3 forward = Vec3.directionFromRotation(Mth.clamp(getXRot(), -MAX_SWIM_PITCH, MAX_SWIM_PITCH), getYRot());
        Vec3 mouth = bodyPivot().add(forward.scale(SNOUT_DISTANCE));
        return touches(MakoMelee.box(victim).inflate(BITE_PADDING), bodyPivot().add(forward.scale(0.8)), mouth)
                && getSensing().hasLineOfSight(victim) && MakoMelee.clearContact(this, victim);
    }

    private List<LivingEntity> nearbyOpponents() {
        return level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(TAIL_RANGE),
                this::validOpponent);
    }

    private boolean behindWithinTailRange(LivingEntity victim) {
        Vec3 direction = MakoMelee.box(victim).getCenter().subtract(bodyPivot());
        Vec3 forward = Vec3.directionFromRotation(getXRot(), getYRot());
        return direction.dot(forward) < -0.7 && direction.lengthSqr() <= TAIL_RANGE * TAIL_RANGE
                && getSensing().hasLineOfSight(victim);
    }

    private void sweep(int elapsed) {
        var targets = nearbyOpponents();
        if (targets.isEmpty()) {
            return;
        }
        float from = Math.max(SeaDrakeTailSweep.WINDUP_TICKS, elapsed - 1);
        for (float time = from; time <= elapsed; time += 0.5F) {
            var segments = SeaDrakeTailSweep.strikingSegments(bodyPivot(), attackYaw, attackPitch, time);
            for (LivingEntity victim : targets) {
                if (tailHits.contains(victim.getUUID()) || !getSensing().hasLineOfSight(victim)) {
                    continue;
                }
                AABB hitbox = MakoMelee.box(victim).inflate(TAIL_PADDING);
                for (int point = 1; point < segments.length; point++) {
                    if (!touches(hitbox, segments[point - 1], segments[point])
                            || !clearSweepLine(segments[point])) {
                        continue;
                    }
                    tailHits.add(victim.getUUID());
                    if (dealDamage(victim, TAIL_DAMAGE, BASE_TAIL_DAMAGE)) {
                        victim.knockback(TAIL_KNOCKBACK, getX() - victim.getX(), getZ() - victim.getZ());
                        victim.hurtMarked = true;
                    }
                    break;
                }
            }
        }
    }

    private static boolean touches(AABB bounds, Vec3 from, Vec3 to) {
        return bounds.contains(from) || bounds.contains(to) || bounds.clip(from, to).isPresent();
    }

    private boolean clearSweepLine(Vec3 end) {
        return level().clip(new ClipContext(bodyPivot(), end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this))
                .getType() == HitResult.Type.MISS;
    }

    private boolean dealDamage(LivingEntity target, ResourceKey<DamageType> type, float normalDamage) {
        float damage = switch (level().getDifficulty()) {
            case PEACEFUL -> 0.0F;
            case EASY -> normalDamage - 2.0F;
            case NORMAL -> normalDamage;
            case HARD -> normalDamage + 2.0F;
        };
        var damageType = level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type);
        if (damage <= 0.0F || !target.hurt(new DamageSource(damageType, this), damage)) {
            return false;
        }
        setLastHurtMob(target);
        if (level() instanceof net.minecraft.server.level.ServerLevel server) net.minecraft.world.item.enchantment.EnchantmentHelper.doPostAttackEffects(server, target, damageSources().mobAttack(this));
        recordPredationHit(target);
        return true;
    }

    public Attack attack() {
        return ATTACKS[entityData.get(ATTACK)];
    }

    public float attackTicks(float ageInTicks) {
        return Math.max(0.0F, (int) level().getGameTime() - entityData.get(ATTACK_START) + ageInTicks - tickCount);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            updatePoseHistory();
        }
    }

    private void updatePoseHistory() {
        Vec3 current = position();
        float yaw = getYRot();
        float pitch = Mth.clamp(getXRot(), -MAX_SWIM_PITCH, MAX_SWIM_PITCH);
        if (lastPosePosition == null || current.distanceToSqr(lastPosePosition) > 9.0) {
            Arrays.fill(yawHistory, yaw);
            Arrays.fill(pitchHistory, pitch);
        } else {
            Vec3 travel = current.subtract(lastPosePosition);
            if (isInWater() && travel.horizontalDistanceSqr() > 0.0004) {
                float travelYaw = (float) (Mth.atan2(-travel.x, travel.z) * Mth.RAD_TO_DEG);
                yaw += 0.25F * Mth.clamp(Mth.wrapDegrees(travelYaw - yaw), -28.0F, 28.0F);
                float travelPitch = (float) (Mth.atan2(-travel.y, travel.horizontalDistance()) * Mth.RAD_TO_DEG);
                pitch += 0.25F * Mth.clamp(travelPitch - pitch, -24.0F, 24.0F);
            }
            float previousYaw = yawHistory[poseCursor];
            float previousPitch = pitchHistory[poseCursor];
            poseCursor = (poseCursor + 1) % POSE_HISTORY;
            yawHistory[poseCursor] = Mth.wrapDegrees(Mth.approachDegrees(previousYaw, yaw, STEER_YAW));
            pitchHistory[poseCursor] = Mth.approach(previousPitch, pitch, STEER_PITCH);
        }
        lastPosePosition = current;
    }

    public float historicalYaw(int delay, float partialTick) {
        return lastPosePosition == null ? getYRot() : historicalRotation(yawHistory, delay, partialTick);
    }

    public float historicalPitch(int delay, float partialTick) {
        return lastPosePosition == null ? getXRot() : historicalRotation(pitchHistory, delay, partialTick);
    }

    private float historicalRotation(float[] history, int delay, float partialTick) {
        int recent = (poseCursor + POSE_HISTORY - delay) % POSE_HISTORY;
        int previous = (recent + POSE_HISTORY - 1) % POSE_HISTORY;
        return Mth.rotLerp(partialTick, history[previous], history[recent]);
    }

    public enum Attack { NONE, BITE, TAIL }
}
