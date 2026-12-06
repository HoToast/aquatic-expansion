package aquaticexpansion.entity.projectile;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEffects;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

public final class GlydeJellyfish extends Projectile {
    public static final String ID = "glyde_jellyfish";
    public static final float LAUNCH_SPEED = 1.12F;
    public static final int BOUNCE_TICKS = 9;
    public static final int LIFETIME_TICKS = 300;
    private static final double BOUNCE_SPEED = 0.80D;
    private static final double DRAG = 0.99D;
    private static final double GRAVITY = 0.025D;
    private static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, ID));
    private static final EntityDataAccessor<Long> BOUNCE_START =
            SynchedEntityData.defineId(GlydeJellyfish.class, EntityDataSerializers.LONG);

    private int age;
    @Nullable private UUID firstHit;

    public GlydeJellyfish(EntityType<? extends GlydeJellyfish> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(BOUNCE_START, -1L);
    }

    @Override
    public void tick() {
        if (!level().isClientSide && ++age >= LIFETIME_TICKS) {
            discard();
            return;
        }
        super.tick();
        if (!level().isClientSide) {
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS && !EventHooks.onProjectileImpact(this, hit)) {
                // The rebound starts a new swept step next tick, including the blocks near the first target.
                onHit(hit);
                return;
            }
        }
        Vec3 movement = getDeltaMovement();
        updateRotation();
        setPos(position().add(movement));
        checkInsideBlocks();
        setDeltaMovement(movement.scale(DRAG).add(0.0D, isNoGravity() ? 0.0D : -GRAVITY, 0.0D));
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return entity instanceof LivingEntity living && living.isAlive()
                && entity != getOwner() && !entity.getUUID().equals(firstHit)
                && super.canHitEntity(entity);
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        setPos(hit.getLocation());
        discard();
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        if (!(hit.getEntity() instanceof LivingEntity target) || !canHitEntity(target)) {
            return;
        }
        Vec3 contact = target.getBoundingBox().inflate(0.3F)
                .clip(position(), position().add(getDeltaMovement())).orElse(position());
        Difficulty difficulty = level().getDifficulty();
        int damage = switch (difficulty) {
            case PEACEFUL -> 0;
            case EASY -> 4;
            case NORMAL -> 5;
            case HARD -> 6;
        };
        var type = level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE);
        if (damage > 0 && target.hurt(new DamageSource(type, this, getOwner()), damage) && target.isAlive()) {
            int duration = difficulty == Difficulty.HARD ? 300 : 160;
            target.addEffect(new MobEffectInstance(ModEffects.PARALYSIS, duration, 1), this);
        }
        setPos(contact);
        if (firstHit != null) {
            discard();
            return;
        }
        firstHit = target.getUUID();
        setDeltaMovement(randomBounce(random));
        hasImpulse = true;
        entityData.set(BOUNCE_START, level().getGameTime());
    }

    static Vec3 randomBounce(RandomSource random) {
        double yaw = random.nextDouble() * 2.0D * Math.PI;
        double pitch = Math.toRadians(15.0D + random.nextDouble() * 30.0D);
        double horizontal = Math.cos(pitch) * BOUNCE_SPEED;
        return new Vec3(Math.cos(yaw) * horizontal, Math.sin(pitch) * BOUNCE_SPEED, Math.sin(yaw) * horizontal);
    }

    public static Vec3 aim(Vec3 displacement) {
        double ticks = Math.log1p(-displacement.length() * (1.0D - DRAG) / LAUNCH_SPEED) / Math.log(DRAG);
        double steps = (1.0D - Math.pow(DRAG, ticks)) / (1.0D - DRAG);
        return displacement.add(0.0D, GRAVITY * (ticks - steps) / (1.0D - DRAG), 0.0D);
    }

    public float bounceTicks(float partialTick) {
        long start = entityData.get(BOUNCE_START);
        return start < 0 ? -1.0F : Math.max(0L, level().getGameTime() - start) + partialTick;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Age", age);
        tag.putLong("BounceStart", entityData.get(BOUNCE_START));
        if (firstHit != null) {
            tag.putUUID("FirstHit", firstHit);
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        age = Math.max(0, tag.getInt("Age"));
        firstHit = tag.hasUUID("FirstHit") ? tag.getUUID("FirstHit") : null;
        entityData.set(BOUNCE_START, tag.contains("BounceStart") ? tag.getLong("BounceStart") : -1L);
    }
}
