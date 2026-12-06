package aquaticexpansion.entity.monster;

import net.minecraft.world.item.enchantment.EnchantmentHelper;

import net.minecraft.world.item.enchantment.Enchantments;

import net.minecraft.core.registries.Registries;

import net.minecraft.server.level.ServerLevel;

import aquaticexpansion.registry.ModItems;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.ZombieAttackGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class DrownedSailor extends AbstractShipwreckDrowned {
    public static final String ID = "drowned_sailor";
    private static final int OUTFIT_COUNT = 3;
    private static final int TERRITORY_RADIUS = 40;
    private static final double RETURN_RADIUS = 38.0;
    private static final double NAVIGATION_RADIUS = 39.0;
    public static final int BLADE_SWING_TICKS = 14;
    private static final EntityDataAccessor<Integer> OUTFIT =
            SynchedEntityData.defineId(DrownedSailor.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> BLADE_SWING_START =
            SynchedEntityData.defineId(DrownedSailor.class, EntityDataSerializers.LONG);
    @Nullable private BlockPos shipwreck;
    @Nullable private ResourceLocation shipwreckDimension;
    private boolean returning;
    private long nextBoundaryPath;

    public DrownedSailor(EntityType<? extends DrownedSailor> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OUTFIT, -1);
        builder.define(BLADE_SWING_START, -1L);
    }

    @Override
    protected void addBehaviourGoals() {
        super.addBehaviourGoals();
        goalSelector.removeAllGoals(goal -> goal instanceof MeleeAttackGoal || goal instanceof RangedAttackGoal);
        goalSelector.addGoal(0, new ReturnToShipwreckGoal());
        goalSelector.addGoal(2, new SailorAttackGoal());
    }

    public void bindShipwreck(BlockPos center) {
        shipwreck = center.immutable();
        shipwreckDimension = level().dimension().location();
    }

    private boolean hasShipwreckHere() {
        return shipwreck != null && level().dimension().location().equals(shipwreckDimension);
    }

    private double distanceFromShipwreckSqr(double x, double z) {
        double dx = x - (shipwreck.getX() + 0.5D);
        double dz = z - (shipwreck.getZ() + 0.5D);
        return dx * dx + dz * dz;
    }

    @Override
    public boolean hasRestriction() {
        return hasShipwreckHere() || super.hasRestriction();
    }

    @Override
    public BlockPos getRestrictCenter() {
        return hasShipwreckHere() ? shipwreck.atY(blockPosition().getY()) : super.getRestrictCenter();
    }

    @Override
    public float getRestrictRadius() {
        return hasShipwreckHere() ? TERRITORY_RADIUS : super.getRestrictRadius();
    }

    @Override
    public boolean isWithinRestriction() {
        return hasShipwreckHere() ? distanceFromShipwreckSqr(getX(), getZ()) <= TERRITORY_RADIUS * TERRITORY_RADIUS
                : super.isWithinRestriction();
    }

    @Override
    public boolean isWithinRestriction(BlockPos pos) {
        return hasShipwreckHere()
                ? distanceFromShipwreckSqr(pos.getX() + 0.5D, pos.getZ() + 0.5D) <= TERRITORY_RADIUS * TERRITORY_RADIUS
                : super.isWithinRestriction(pos);
    }

    private boolean mayPursue(LivingEntity target) {
        return !hasShipwreckHere() || !returning && isWithinRestriction()
                && distanceFromShipwreckSqr(target.getX(), target.getZ()) <= TERRITORY_RADIUS * TERRITORY_RADIUS;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return super.canAttack(target) && mayPursue(target);
    }

    @Override
    public boolean okTarget(@Nullable LivingEntity target) {
        return target != null && mayPursue(target) && super.okTarget(target);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target == null || mayPursue(target)) {
            super.setTarget(target);
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!hasShipwreckHere()) {
            return;
        }
        var target = getTarget();
        if (target != null && !mayPursue(target)) {
            setTarget(null);
            stopShipwreckMovement();
        }
        // Check the actual next waypoint, including paths that arc outside toward an inside target.
        var control = getMoveControl();
        if (!returning && (!isWithinRestriction() || !getNavigation().isDone() && control.hasWanted()
                && distanceFromShipwreckSqr(control.getWantedX(), control.getWantedZ())
                        > NAVIGATION_RADIUS * NAVIGATION_RADIUS)) {
            stopShipwreckMovement();
            nextBoundaryPath = level().getGameTime() + 20;
        }
    }

    private void stopShipwreckMovement() {
        getNavigation().stop();
        getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0.0D);
        setSpeed(0.0F);
        setZza(0.0F);
        setXxa(0.0F);
        setJumping(false);
    }

    @Override
    protected void equipWeapons() {
        if (entityData.get(OUTFIT) < 0) {
            entityData.set(OUTFIT, random.nextInt(OUTFIT_COUNT));
        }
        ItemStack held = getMainHandItem();
        if (isBlade(held) || held.is(ModItems.FLINTLOCK_PISTOL.get())) {
            return;
        }
        int roll = random.nextInt(100);
        Item weapon;
        if (roll < 35) {
            weapon = ModItems.IRON_CUTLASS.get();
        } else if (roll < 50) {
            weapon = ModItems.RUSTED_CUTLASS.get();
        } else if (roll < 85) {
            weapon = Items.IRON_SWORD;
        } else {
            weapon = ModItems.FLINTLOCK_PISTOL.get();
        }
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon));
    }

    public int outfit() {
        return Math.max(0, entityData.get(OUTFIT));
    }

    public boolean hasBlade() {
        return isBlade(getMainHandItem());
    }

    public float bladeSwingTicks(float partialTick) {
        long start = entityData.get(BLADE_SWING_START);
        return start < 0 ? -1.0F : Math.max(0L, level().getGameTime() - start) + partialTick;
    }

    private static boolean isBlade(ItemStack stack) {
        return stack.is(ModItems.IRON_CUTLASS.get()) || stack.is(ModItems.RUSTED_CUTLASS.get())
                || stack.is(Items.IRON_SWORD);
    }

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }

    @Override
    public void performRangedAttack(LivingEntity target, float distanceFactor) {
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        ItemStack held = getMainHandItem();
        if (held.is(ModItems.IRON_CUTLASS.get())) {
            return hurtWithBlade(target, 5, 6, 7);
        }
        if (held.is(ModItems.RUSTED_CUTLASS.get())) {
            return hurtWithBlade(target, 3, 4, 5);
        }
        if (held.is(Items.IRON_SWORD)) {
            return hurtWithBlade(target, 6, 7, 8);
        }
        return super.doHurtTarget(target);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean creditedToPlayer) {
        super.dropCustomDeathLoot(level, source, creditedToPlayer);
        int looting = source.getWeaponItem() == null ? 0 : EnchantmentHelper.getItemEnchantmentLevel(
                level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.LOOTING),
                source.getWeaponItem());
        dropWithLooting(getMainHandItem(), looting, 0.085F, 0.01F);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Outfit", entityData.get(OUTFIT));
        if (shipwreck != null && shipwreckDimension != null) {
            tag.put("Shipwreck", NbtUtils.writeBlockPos(shipwreck));
            tag.putString("ShipwreckDimension", shipwreckDimension.toString());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        int outfit = tag.contains("Outfit", Tag.TAG_INT) ? tag.getInt("Outfit") : -1;
        entityData.set(OUTFIT, outfit >= 0 && outfit < OUTFIT_COUNT ? outfit : -1);
        shipwreckDimension = ResourceLocation.tryParse(tag.getString("ShipwreckDimension"));
        shipwreck = shipwreckDimension != null
                ? NbtUtils.readBlockPos(tag, "Shipwreck").orElse(null) : null;
        returning = false;
        nextBoundaryPath = 0;
    }

    private final class ReturnToShipwreckGoal extends Goal {
        private long nextPath;

        private ReturnToShipwreckGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return hasShipwreckHere() && !isWithinRestriction();
        }

        @Override
        public boolean canContinueToUse() {
            return hasShipwreckHere() && distanceFromShipwreckSqr(getX(), getZ()) > RETURN_RADIUS * RETURN_RADIUS;
        }

        @Override
        public void start() {
            returning = true;
            setTarget(null);
            stopShipwreckMovement();
            nextPath = level().getGameTime();
        }

        @Override
        public void tick() {
            setSearchingForLand(isInWater());
            long now = level().getGameTime();
            if (!getNavigation().isDone() || now < nextPath) {
                return;
            }
            nextPath = now + 20;
            Vec3 center = Vec3.atCenterOf(shipwreck);
            Vec3 towardCenter = new Vec3(center.x - getX(), 0, center.z - getZ()).normalize();
            Vec3 waypoint = position().add(towardCenter.scale(12));
            var path = getNavigation().createPath(BlockPos.containing(waypoint), 1);
            if (path == null || !path.canReach()) {
                Vec3 fallback = DefaultRandomPos.getPosTowards(DrownedSailor.this, 16, 8, center, Math.PI / 3);
                if (fallback != null && distanceFromShipwreckSqr(fallback.x, fallback.z)
                        < distanceFromShipwreckSqr(getX(), getZ())) {
                    path = getNavigation().createPath(BlockPos.containing(fallback), 1);
                }
            }
            getNavigation().moveTo(path, 1.0D);
        }

        @Override
        public void stop() {
            returning = false;
            setSearchingForLand(false);
            stopShipwreckMovement();
        }
    }

    private final class SailorAttackGoal extends ZombieAttackGoal {
        private long nextBladeAttackAt;

        private SailorAttackGoal() {
            super(DrownedSailor.this, 1.0, false);
        }

        @Override
        public boolean canUse() {
            return level().getGameTime() >= nextBoundaryPath && okTarget(getTarget()) && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return level().getGameTime() >= nextBoundaryPath && okTarget(getTarget()) && super.canContinueToUse();
        }

        @Override
        protected void checkAndPerformAttack(LivingEntity target) {
            if (!okTarget(target)) {
                return;
            }
            if (!hasBlade()) {
                super.checkAndPerformAttack(target);
                return;
            }
            long now = level().getGameTime();
            if (mob.isWithinMeleeAttackRange(target) && isTimeToAttack() && now >= nextBladeAttackAt
                    && target.isAlive() && getSensing().hasLineOfSight(target)) {
                resetAttackCooldown();
                // Vanilla resets its counter when the goal restarts. Retain the last blade swing's cooldown.
                nextBladeAttackAt = now + getAttackInterval();
                entityData.set(BLADE_SWING_START, now);
                swing(InteractionHand.MAIN_HAND);
                doHurtTarget(target);
            }
        }
    }
}
