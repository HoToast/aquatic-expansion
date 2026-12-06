package aquaticexpansion.entity.projectile;

import aquaticexpansion.mixin.HarpoonArrowAccess;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.item.HarpoonItem;
import aquaticexpansion.item.HarpoonVariant;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModSoundEvents;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;

import net.neoforged.fml.common.Mod;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class HarpoonProjectile extends AbstractArrow {
    public static final String ID = "harpoon";
    private static final int RECOVERY_TICKS = 24_000;
    private static final EntityDataAccessor<ItemStack> HARPOON_ITEM =
            SynchedEntityData.defineId(HarpoonProjectile.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Boolean> RECOVERABLE =
            SynchedEntityData.defineId(HarpoonProjectile.class, EntityDataSerializers.BOOLEAN);

    private int recoveryTicks;
    private boolean thrownByPlayer;
    private LivingShieldBlockEvent shieldBlock;
    private boolean shotFromCrossbow;
    private List<UUID> piercedTargets;
    private boolean piercedThisTick;

    public HarpoonProjectile(EntityType<? extends HarpoonProjectile> type, Level level) {
        super(type, level);
    }

    public HarpoonProjectile(Level level, Vec3 position, ItemStack stack) {
        this(ModEntityTypes.HARPOON.get(), level);
        setPos(position.x, position.y, position.z);
        setPickupItemStack(stack);
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(ModItems.harpoon(HarpoonVariant.BAMBOO));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(HARPOON_ITEM, ItemStack.EMPTY);
        builder.define(RECOVERABLE, false);
    }

    @Override
    protected void setPickupItemStack(ItemStack stack) {
        ItemStack harpoon = stack.getItem() instanceof HarpoonItem ? stack.copyWithCount(1) : getDefaultPickupItem();
        super.setPickupItemStack(harpoon);
        entityData.set(HARPOON_ITEM, harpoon.copy());
    }

    public HarpoonVariant variant() {
        return entityData.get(HARPOON_ITEM).getItem() instanceof HarpoonItem item
                ? item.variant() : HarpoonVariant.BAMBOO;
    }

    public void launchFromPlayer(Player player) {
        setOwner(player);
        pickup = player.hasInfiniteMaterials() ? Pickup.CREATIVE_ONLY : Pickup.ALLOWED;
        thrownByPlayer = true;
        launch(player.getLookAngle());
    }

    @Override
    public boolean shotFromCrossbow() {
        return shotFromCrossbow;
    }

    public void prepareCrossbowShot(Entity shooter, int piercingLevel) {
        setOwner(shooter);
        shotFromCrossbow = true;
        if (shooter instanceof Player player && player.hasInfiniteMaterials()) pickup = Pickup.CREATIVE_ONLY;
        ((HarpoonArrowAccess) (AbstractArrow) this).aquaticExpansion$setPierceLevel((byte) Math.min(4, piercingLevel));
        setBaseDamage((playerThrowDamage(variant()) * 1.25F + 1.0F) * 1.2F);
    }

    private static float playerThrowDamage(HarpoonVariant material) {
        return material.damage() + 1.0F;
    }

    public void launch(Vec3 aim) {
        Vec3 forward = aim.normalize();
        Vec3 reference = Math.abs(forward.y) < 0.999 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
        Vec3 right = reference.cross(forward).normalize();
        Vec3 up = forward.cross(right);

        // Sample uniformly over the cone's solid angle.
        HarpoonVariant material = variant();
        double maxSpread = getOwner() instanceof Mob ? material.mobMaxSpreadRadians() : material.maxSpreadRadians();
        double cosLimit = Math.cos(maxSpread);
        double oneMinusCos = (1.0 - cosLimit) * (1.0 - random.nextDouble());
        double azimuth = 2.0 * Math.PI * random.nextDouble();
        double radial = Math.sqrt(oneMinusCos * (2.0 - oneMinusCos));
        Vec3 offset = right.scale(Math.cos(azimuth)).add(up.scale(Math.sin(azimuth)));
        Vec3 direction = forward.scale(1.0 - oneMinusCos).add(offset.scale(radial));

        // The angle is already set. Disable the vanilla per-axis perturbation.
        super.shoot(direction.x, direction.y, direction.z, TridentItem.SHOOT_POWER, 0.0F);
    }

    @Override
    public void tick() {
        if (!level().isClientSide && entityData.get(RECOVERABLE) && ++recoveryTicks >= RECOVERY_TICKS) {
            discard();
            return;
        }
        boolean wasEmbedded = inGround;
        Vec3 start = position();
        Vec3 incoming = getDeltaMovement();
        piercedThisTick = false;
        super.tick();
        if (piercedThisTick && !isRemoved() && !inGround && !entityData.get(RECOVERABLE)) {
            finishPiercingTrace(start, incoming);
        }
        if (inGround && !level().isClientSide && !entityData.get(RECOVERABLE)) {
            entityData.set(RECOVERABLE, true);
        }
        if (!isRemoved() && (!wasEmbedded || !inGround)) {
            alignTo(inGround ? incoming : getDeltaMovement());
        }
    }

    private void finishPiercingTrace(Vec3 start, Vec3 incoming) {
        // AbstractArrow drops its block result after an entity hit in the piercing loop.
        var wall = level().clip(new ClipContext(start, start.add(incoming), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this));
        if (wall.getType() == HitResult.Type.MISS) return;

        if (EventHooks.onProjectileImpact(this, wall)) return;
        setPos(start.x, start.y, start.z);
        setDeltaMovement(incoming);
        onHit(wall);
        Vec3 embedded = position().add(getDeltaMovement());
        setPos(embedded.x, embedded.y, embedded.z);
        hasImpulse = true;
    }

    private void alignTo(Vec3 direction) {
        if (direction.lengthSqr() < 1.0E-7) {
            return;
        }
        float yaw = (float) Math.toDegrees(Mth.atan2(direction.x, direction.z));
        float pitch = (float) Math.toDegrees(Mth.atan2(direction.y, direction.horizontalDistance()));
        // A shield can reverse the shot within one tick. Draw the new heading immediately on a reversal.
        if (Math.abs(Mth.wrapDegrees(yaw - yRotO)) > 90.0F) {
            yRotO = yaw;
            xRotO = pitch;
        }
        setYRot(yaw);
        setXRot(pitch);
    }

    @Override
    protected void tickDespawn() {
        // The recovery timer also runs while a deflected harpoon is falling.
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    protected float getWaterInertia() {
        // Match AbstractArrow's air drag while retaining its underwater bubble trail.
        return 0.99F;
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return !entityData.get(RECOVERABLE)
                && (!level().isClientSide || getPierceLevel() <= 0)
                && (piercedTargets == null || !piercedTargets.contains(target.getUUID()))
                && super.canHitEntity(target)
                && (!(target instanceof Player defender) || !(getOwner() instanceof Player attacker)
                    || attacker.canHarmPlayer(defender));
    }

    @Nullable
    @Override
    protected EntityHitResult findHitEntity(Vec3 start, Vec3 end) {
        EntityHitResult hit = super.findHitEntity(start, end);
        if (hit == null) {
            return null;
        }
        Entity target = hit.getEntity();
        // The arrow trace reports the target's position; keep its actual contact point for the bounce.
        Vec3 contact = target.getBoundingBox().inflate(0.3F).clip(start, end).orElse(start);
        return new EntityHitResult(target, contact);
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        if (level().isClientSide || isRemoved() || entityData.get(RECOVERABLE)) {
            return;
        }

        boolean piercing = shotFromCrossbow && getPierceLevel() > 0;
        if (piercing && piercedTargets != null && piercedTargets.size() > getPierceLevel()) {
            discard();
            return;
        }
        Entity owner = getOwner();
        DamageSource source = damageSources().trident(this, owner == null ? this : owner);
        float damage = shotFromCrossbow ? (float) getBaseDamage()
                : thrownByPlayer ? playerThrowDamage(variant()) : variant().damage();
        boolean hurt = hit.getEntity().hurt(source, damage);

        // The damage container records the applied block after the shield event finishes.
        LivingShieldBlockEvent block = shieldBlock;
        shieldBlock = null;
        Vec3 contact = hit.getLocation();
        if (block != null && block.getDamageSource() == source && !block.isCanceled()
                && block.getBlocked() && block.getDamageContainer().getBlockedDamage() >= damage) {
            setPos(contact.x, contact.y, contact.z);
            entityData.set(RECOVERABLE, true);
            if (piercing) ((HarpoonArrowAccess) (AbstractArrow) this).aquaticExpansion$setPierceLevel((byte) 0);
            setDeltaMovement(getDeltaMovement().scale(-0.2).add(0.0, 0.1, 0.0));
        } else {
            if (hurt && hit.getEntity().getType() != EntityType.ENDERMAN) {
                playSound(ModSoundEvents.HARPOON_HIT.get(), 1.0F, 1.2F / (random.nextFloat() * 0.2F + 0.9F));
            }
            if (piercing && hurt) {
                if (piercedTargets == null) piercedTargets = new ArrayList<>(getPierceLevel() + 1);
                piercedTargets.add(hit.getEntity().getUUID());
                piercedThisTick = true;
            } else {
                setPos(contact.x, contact.y, contact.z);
                discard();
            }
        }
    }

    @SubscribeEvent(receiveCanceled = true)
    public static void recordShieldBlock(LivingShieldBlockEvent event) {
        if (event.getDamageSource().getDirectEntity() instanceof HarpoonProjectile harpoon) {
            harpoon.shieldBlock = event;
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        setSoundEvent(ModSoundEvents.HARPOON_HIT.get());
        super.onHitBlock(hit);
        setSoundEvent(ModSoundEvents.HARPOON_HIT.get());
    }

    @Override
    protected SoundEvent getDefaultHitGroundSoundEvent() {
        return ModSoundEvents.HARPOON_HIT.get();
    }

    @Override
    public void playerTouch(Player player) {
        if (isAlive() && !entityData.get(HARPOON_ITEM).isEmpty()) {
            super.playerTouch(player);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("ShotFromCrossbow", shotFromCrossbow);
        tag.putBoolean("Recoverable", entityData.get(RECOVERABLE));
        tag.putInt("RecoveryTicks", recoveryTicks);
        tag.putBoolean("ThrownByPlayer", thrownByPlayer);
        if (piercedTargets != null && getPierceLevel() > 0) {
            ListTag targets = new ListTag();
            for (UUID target : piercedTargets) targets.add(NbtUtils.createUUID(target));
            tag.put("PiercedTargets", targets);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        shotFromCrossbow = tag.getBoolean("ShotFromCrossbow");
        entityData.set(RECOVERABLE, tag.getBoolean("Recoverable"));
        recoveryTicks = Math.max(0, tag.getInt("RecoveryTicks"));
        thrownByPlayer = tag.getBoolean("ThrownByPlayer");
        piercedTargets = null;
        ListTag targets = tag.getList("PiercedTargets", Tag.TAG_INT_ARRAY);
        if (shotFromCrossbow && getPierceLevel() > 0 && !targets.isEmpty()) {
            piercedTargets = new ArrayList<>(Math.min(5, targets.size()));
            for (int i = 0; i < Math.min(5, targets.size()); i++) {
                if (targets.getIntArray(i).length == 4) piercedTargets.add(NbtUtils.loadUUID(targets.get(i)));
            }
        }
    }
}
