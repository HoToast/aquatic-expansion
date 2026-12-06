package aquaticexpansion.entity.monster;

import aquaticexpansion.effect.Paralysis;
import aquaticexpansion.entity.projectile.GlydeJellyfish;
import aquaticexpansion.registry.ModEntityTypes;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class Glyde extends Monster {
    public static final String ID = "glyde";
    public static final double WATERLINE_HEIGHT = 14.0D / 16.0D;
    public static final double ATTACK_RANGE = 16.0D;
    public static final int ATTACK_INTERVAL = 96;
    public static final int PREPARE_TICKS = 14;
    public static final int THROW_TICKS = 10;
    public static final int RECOVER_TICKS = 16;
    public static final int RELEASE_TICK = 3;
    private static final float MAX_HEALTH = 30.0F;
    private static final float LEGACY_MAX_HEALTH = 20.0F;
    private static final int DEATH_TICKS = 80;
    private static final double ATTACK_RANGE_SQR = ATTACK_RANGE * ATTACK_RANGE;
    private static final double SURFACE_THRUST = 0.025D;
    private static final Vec3 RELEASE_OFFSET = new Vec3(-0.4921, 29.4026, 24.2224).scale(1.0D / 16.0D);
    private static final EntityDataAccessor<Long> ATTACK_START =
            SynchedEntityData.defineId(Glyde.class, EntityDataSerializers.LONG);

    @Nullable private Vec3 throwAim;
    @Nullable private LivingEntity throwTarget;
    private long nextAttack;
    private int nextDriftTurn;
    private float driftYaw;

    public Glyde(EntityType<? extends Glyde> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMonsterAttributes().add(Attributes.MAX_HEALTH, MAX_HEALTH).add(Attributes.FOLLOW_RANGE, ATTACK_RANGE);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ATTACK_START, -1L);
    }

    @Override
    protected void registerGoals() {
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public static boolean checkSurfaceSpawnRules(EntityType<Glyde> type, ServerLevelAccessor level, MobSpawnType reason,
                                                 BlockPos pos, RandomSource random) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        if (reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION) {
            var biome = level.getBiome(pos);
            if (!biome.is(Biomes.WARM_OCEAN) && !biome.is(Biomes.LUKEWARM_OCEAN)
                    && !biome.is(Biomes.DEEP_LUKEWARM_OCEAN)) {
                return false;
            }
        }
        double feet = surfaceFeet(level, pos);
        return Double.isFinite(feet) && level.noCollision(type.getDimensions().makeBoundingBox(pos.getX() + 0.5D, feet, pos.getZ() + 0.5D));
    }

    @Override
    public boolean checkSpawnRules(LevelAccessor level, MobSpawnType reason) {
        // NaturalSpawner and Forge reach this check after the registered placement predicate.
        // PathfinderMob otherwise rejects bright positions through Monster.getWalkTargetValue.
        return reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION
                ? level.getDifficulty() != Difficulty.PEACEFUL
                : super.checkSpawnRules(level, reason);
    }

    @Override
    public boolean checkSpawnObstruction(LevelReader level) {
        return level.isUnobstructed(this);
    }

    @Override
    public int getMaxSpawnClusterSize() {
        return 1;
    }

    @Override
    @Nullable
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData group) {
        if (reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION) {
            double feet = surfaceFeet(level, blockPosition());
            if (Double.isFinite(feet)) {
                setPos(getX(), feet, getZ());
            }
        }
        return super.finalizeSpawn(level, difficulty, reason, group);
    }

    @Override
    protected void customServerAiStep() {
        LivingEntity target = getTarget();
        if (isLegalTarget(target) && getSensing().hasLineOfSight(target)) {
            startThrow(target.getBoundingBox().getCenter(), target);
        }
    }

    private boolean isLegalTarget(@Nullable LivingEntity target) {
        return target != null && target.level() == level() && target.isAlive() && canAttack(target)
                && (!(target instanceof Player player) || !player.isCreative() && !player.isSpectator())
                && distanceToSqr(target) <= ATTACK_RANGE_SQR;
    }

    public boolean beginThrow(Vec3 aim) {
        return position().distanceToSqr(aim) <= ATTACK_RANGE_SQR && startThrow(aim, null);
    }

    private boolean startThrow(Vec3 aim, @Nullable LivingEntity target) {
        long now = level().getGameTime();
        if (level().isClientSide || !isAlive() || Paralysis.isActive(this) || now < nextAttack
                || entityData.get(ATTACK_START) >= 0 || !isAtSurface()) {
            return false;
        }
        throwAim = aim;
        throwTarget = target;
        nextAttack = now + ATTACK_INTERVAL;
        faceThrowTarget(aim);
        entityData.set(ATTACK_START, now);
        return true;
    }

    public float attackTicks(float partialTick) {
        long start = entityData.get(ATTACK_START);
        return start < 0 ? -1.0F : Math.max(0L, level().getGameTime() - start) + partialTick;
    }

    public Vec3 releasePosition() {
        return position().add(RELEASE_OFFSET.yRot(-yBodyRot * Mth.DEG_TO_RAD));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || entityData.get(ATTACK_START) < 0) {
            return;
        }
        int ticks = (int) attackTicks(0.0F);
        if (!isAlive() || Paralysis.isActive(this) || ticks >= PREPARE_TICKS + THROW_TICKS + RECOVER_TICKS) {
            stopThrow();
            return;
        }
        if (throwAim == null) {
            return;
        }
        if (!isAtSurface() || throwTarget != null && (!isLegalTarget(throwTarget)
                || !getSensing().hasLineOfSight(throwTarget))) {
            stopThrow();
            return;
        }
        Vec3 aim = throwTarget == null ? throwAim : throwTarget.getBoundingBox().getCenter();
        faceThrowTarget(aim);
        if (ticks >= PREPARE_TICKS + RELEASE_TICK) {
            releaseJellyfish(aim);
            throwAim = null;
            throwTarget = null;
        }
    }

    private void stopThrow() {
        throwAim = null;
        throwTarget = null;
        entityData.set(ATTACK_START, -1L);
    }

    private void faceThrowTarget(Vec3 aim) {
        Vec3 direction = aim.subtract(position());
        float yaw = (float) (Mth.atan2(-direction.x, direction.z) * Mth.RAD_TO_DEG);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    private void releaseJellyfish(Vec3 aim) {
        Vec3 origin = releasePosition();
        Vec3 displacement = aim.subtract(origin);
        if (displacement.lengthSqr() < 1.0E-6D || level().clip(new ClipContext(getEyePosition(), origin,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) {
            return;
        }
        var projectile = ModEntityTypes.GLYDE_JELLYFISH.get().create(level());
        if (projectile != null) {
            Vec3 direction = GlydeJellyfish.aim(displacement);
            projectile.setOwner(this);
            projectile.setPos(origin);
            projectile.shoot(direction.x, direction.y, direction.z, GlydeJellyfish.LAUNCH_SPEED, 0.0F);
            level().addFreshEntity(projectile);
        }
    }

    @Override
    public void travel(Vec3 input) {
        if (isDeadOrDying()) {
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        if (level().isClientSide || !isEffectiveAi()) {
            super.travel(Vec3.ZERO);
            return;
        }
        boolean maySteer = !Paralysis.isActive(this);
        double feet = currentSurface();
        if (!Double.isFinite(feet)) {
            if (maySteer && onGround()) {
                setDeltaMovement(getDeltaMovement().add(shoreRecovery()));
            }
            super.travel(Vec3.ZERO);
            return;
        }
        Vec3 steer = maySteer && Math.abs(feet - getY()) <= 0.5D && attackTicks(0.0F) < 0.0F
                ? surfaceSteering(feet) : Vec3.ZERO;
        Vec3 velocity = getDeltaMovement();
        double rise = velocity.y * 0.5D + Mth.clamp((feet - getY()) * 0.38D, -0.23D, 0.23D);
        Vec3 motion = new Vec3(velocity.x + steer.x, rise, velocity.z + steer.z);
        setDeltaMovement(motion);
        move(MoverType.SELF, motion);
        setDeltaMovement(getDeltaMovement().multiply(0.80D, 1.0D, 0.80D));
    }

    private Vec3 surfaceSteering(double feet) {
        LivingEntity target = getTarget();
        Vec3 direction;
        if (isLegalTarget(target)) {
            Vec3 difference = target.position().subtract(position()).multiply(1.0D, 0.0D, 1.0D);
            direction = difference.horizontalDistanceSqr() > 81.0D ? difference.normalize() : Vec3.ZERO;
        } else {
            if (tickCount >= nextDriftTurn) {
                driftYaw = getYRot() + (getRandom().nextFloat() - 0.5F) * 150.0F;
                nextDriftTurn = tickCount + 60 + getRandom().nextInt(41);
            }
            direction = Vec3.directionFromRotation(0.0F, driftYaw);
        }
        if (direction.lengthSqr() < 1.0E-6D) {
            return Vec3.ZERO;
        }
        Vec3 lead = direction.scale(1.25D);
        BlockPos ahead = BlockPos.containing(getX() + lead.x, feet, getZ() + lead.z);
        double destination = nearbySurface(ahead);
        if (!Double.isFinite(destination) || Math.abs(destination - feet) > 0.35D
                || !level().noCollision(this, getBoundingBox().move(lead.x, destination - getY(), lead.z))) {
            nextDriftTurn = Math.min(nextDriftTurn, tickCount + 12);
            return Vec3.ZERO;
        }
        float yaw = (float) (Mth.atan2(-direction.x, direction.z) * Mth.RAD_TO_DEG);
        setYRot(getYRot() + Mth.clamp(Mth.wrapDegrees(yaw - getYRot()), -8.0F, 8.0F));
        return direction.scale(SURFACE_THRUST);
    }

    private Vec3 shoreRecovery() {
        BlockPos origin = blockPosition();
        Vec3 nearest = Vec3.ZERO;
        double distance = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-2, 0, -2), origin.offset(2, 0, 2))) {
            double feet = nearbySurface(pos);
            if (!Double.isFinite(feet) || feet > getY() + 0.05D || feet < getY() - 1.25D) {
                continue;
            }
            Vec3 direction = new Vec3(pos.getX() + 0.5D - getX(), 0.0D, pos.getZ() + 0.5D - getZ());
            double candidate = direction.lengthSqr();
            if (candidate < distance && level().noCollision(this, getBoundingBox().move(direction))) {
                nearest = direction;
                distance = candidate;
            }
        }
        return nearest.normalize().scale(SURFACE_THRUST);
    }

    private boolean isAtSurface() {
        return Math.abs(currentSurface() - getY()) <= 0.5D;
    }

    private double currentSurface() {
        BlockPos feet = blockPosition();
        double nearby = nearbySurface(feet);
        if (Double.isFinite(nearby) || !level().hasChunkAt(feet)
                || !level().getFluidState(feet).is(FluidTags.WATER)) {
            return nearby;
        }
        // A submerged Glyde can rise toward the surface in its own column after a knockback.
        BlockPos top = level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, feet).below();
        double exposed = top.getY() > feet.getY() ? surfaceFeet(level(), top) : Double.NaN;
        if (Double.isFinite(exposed)) {
            return exposed;
        }
        // Under a bridge the heightmap points at the bridge. Check the local water column.
        var water = feet.mutable();
        for (int rise = 1; rise <= 12; rise++) {
            water.setWithOffset(feet, 0, rise, 0);
            if (!level().getFluidState(water).is(FluidTags.WATER)) {
                break;
            }
            double covered = surfaceFeet(level(), water);
            if (Double.isFinite(covered)) {
                return covered;
            }
        }
        return Double.NaN;
    }

    private double nearbySurface(BlockPos feet) {
        if (!level().hasChunkAt(feet)) {
            return Double.NaN;
        }
        for (int dy = 1; dy >= -1; dy--) {
            double surface = surfaceFeet(level(), feet.above(dy));
            if (Double.isFinite(surface)) {
                return surface;
            }
        }
        return Double.NaN;
    }

    private static double surfaceFeet(LevelReader level, BlockPos water) {
        var fluid = level.getFluidState(water);
        BlockPos above = water.above();
        return fluid.is(FluidTags.WATER) && level.getFluidState(above).isEmpty()
                && level.getBlockState(above).getCollisionShape(level, above).isEmpty()
                ? water.getY() + fluid.getHeight(level, water) - WATERLINE_HEIGHT : Double.NaN;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong("NextAttack", nextAttack);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (!tag.contains("NextAttack", Tag.TAG_LONG)) {
            migrateLegacyHealth(tag);
        }
        nextAttack = tag.getLong("NextAttack");
        stopThrow();
    }

    private void migrateLegacyHealth(CompoundTag tag) {
        var health = getAttribute(Attributes.MAX_HEALTH);
        if (health == null) {
            return;
        }
        String maxHealthId = Attributes.MAX_HEALTH.unwrapKey().orElseThrow().location().toString();
        boolean savedMaxHealth = tag.getList("Attributes", Tag.TAG_COMPOUND).stream()
                .map(CompoundTag.class::cast)
                .anyMatch(attribute -> maxHealthId.equals(attribute.getString("Name")));
        if (savedMaxHealth && health.getBaseValue() != LEGACY_MAX_HEALTH) {
            return;
        }
        float oldMaxHealth = savedMaxHealth ? getMaxHealth() : LEGACY_MAX_HEALTH;
        health.setBaseValue(MAX_HEALTH);
        if (tag.getFloat("Health") == oldMaxHealth) {
            setHealth(getMaxHealth());
        }
    }

    @Override
    protected void tickDeath() {
        if (++deathTime >= DEATH_TICKS && !level().isClientSide && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(RemovalReason.KILLED);
        }
    }
}
