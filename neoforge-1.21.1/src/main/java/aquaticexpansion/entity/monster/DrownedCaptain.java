package aquaticexpansion.entity.monster;

import aquaticexpansion.mako.MakoMelee;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import net.minecraft.world.item.enchantment.Enchantments;

import net.minecraft.core.registries.Registries;

import net.minecraft.server.level.ServerLevel;

import aquaticexpansion.config.DrownedCaptainConfig;
import aquaticexpansion.entity.projectile.FlintlockCombat;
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
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class DrownedCaptain extends AbstractShipwreckDrowned {
    public static final String ID = "drowned_captain";
    public static final float SIZE_SCALE = 1.20F;
    private static final double PURSUIT_RADIUS = 48.0;
    private static final double RETURN_RADIUS = 5.0;
    private static final double MELEE_SWITCH_DISTANCE = 3.0;
    private static final double RANGED_SWITCH_DISTANCE = 6.0;
    private static final double CUTLASS_REACH = 1.0;
    private static final int SWITCH_EQUIP_TICK = 4;
    private static final int SWITCH_TICKS = 9;
    private static final int MELEE_TICKS = 16;
    private static final int MELEE_INTERVAL = 20;
    public static final int GUN_FIRE_ANIMATION_OFFSET = 2;
    private static final int FIRE_TICKS = 13;
    private static final int DEATH_TICKS = 50;
    private static final EntityDataAccessor<Integer> ACTION =
            SynchedEntityData.defineId(DrownedCaptain.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> ACTION_START =
            SynchedEntityData.defineId(DrownedCaptain.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Byte> DEATH_ANIMATION =
            SynchedEntityData.defineId(DrownedCaptain.class, EntityDataSerializers.BYTE);

    private ItemStack stowedWeapon = ItemStack.EMPTY;
    @Nullable private BlockPos shipwreck;
    @Nullable private ResourceLocation shipwreckDimension;
    private boolean returning;
    private boolean useReacquireRadius;

    public DrownedCaptain(EntityType<? extends DrownedCaptain> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        var vanilla = Drowned.createAttributes().build();
        return Drowned.createAttributes().add(Attributes.MAX_HEALTH, 70.0)
                .add(Attributes.MOVEMENT_SPEED, vanilla.getBaseValue(Attributes.MOVEMENT_SPEED) * 1.66)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.4);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACTION, Action.NONE.ordinal());
        builder.define(ACTION_START, 0L);
        builder.define(DEATH_ANIMATION, (byte) DeathAnimation.PENDING.ordinal());
    }

    @Override
    protected void addBehaviourGoals() {
        super.addBehaviourGoals();
        goalSelector.removeAllGoals(goal -> goal instanceof MeleeAttackGoal || goal instanceof RangedAttackGoal);
        goalSelector.addGoal(0, new ReturnToShipwreckGoal());
        goalSelector.addGoal(2, new CaptainCombatGoal());
    }

    @Override
    protected void equipWeapons() {
        ItemStack held = getMainHandItem();
        if (!holdsGun() && !held.is(ModItems.SEA_PLATINUM_CUTLASS.get())) {
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.SEA_PLATINUM_CUTLASS.get()));
        }
        var otherWeapon = holdsGun() ? ModItems.SEA_PLATINUM_CUTLASS.get() : ModItems.BARNACLE_FLINTLOCK.get();
        if (!stowedWeapon.is(otherWeapon)) {
            stowedWeapon = new ItemStack(otherWeapon);
        }
    }

    private boolean holdsGun() {
        return getMainHandItem().is(ModItems.BARNACLE_FLINTLOCK.get());
    }

    private boolean withinCutlassReach(Entity target) {
        AABB attacker = getBoundingBox();
        AABB victim = MakoMelee.box(target);
        double x = axisGap(attacker.minX, attacker.maxX, victim.minX, victim.maxX);
        double y = axisGap(attacker.minY, attacker.maxY, victim.minY, victim.maxY);
        double z = axisGap(attacker.minZ, attacker.maxZ, victim.minZ, victim.maxZ);
        return x * x + y * y + z * z <= CUTLASS_REACH * CUTLASS_REACH
                && MakoMelee.clearContact(this, target);
    }

    private static double axisGap(double minA, double maxA, double minB, double maxB) {
        return Math.max(0.0, Math.max(minA - maxB, minB - maxA));
    }

    private boolean hasClearCutlassPath(Entity target) {
        Vec3 from = getBoundingBox().getCenter();
        Vec3 to = target.getBoundingBox().getCenter();
        if (level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this))
                .getType() != HitResult.Type.MISS) {
            return false;
        }
        var between = new AABB(from, to).inflate(1.0E-7);
        return level().getEntities(this, between, entity -> entity != target && entity.isPickable() && !entity.isSpectator())
                .stream().noneMatch(entity -> entity.getBoundingBox().contains(from)
                        || entity.getBoundingBox().clip(from, to).isPresent());
    }

    private void swapWeapons() {
        equipWeapons();
        ItemStack held = getMainHandItem();
        setItemSlot(EquipmentSlot.MAINHAND, stowedWeapon);
        stowedWeapon = held;
    }

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }

    public void bindShipwreck(BlockPos center) {
        shipwreck = center.immutable();
        shipwreckDimension = level().dimension().location();
        returning = false;
        useReacquireRadius = false;
    }

    @Nullable
    public BlockPos shipwreck() {
        return shipwreck != null && level().dimension().location().equals(shipwreckDimension)
                && level().isInWorldBounds(shipwreck) && level().getWorldBorder().isWithinBounds(shipwreck)
                ? shipwreck : null;
    }

    private static boolean withinTerritory(BlockPos home, LivingEntity target, double radius) {
        return Vec3.atCenterOf(home).distanceToSqr(target.position()) <= radius * radius;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        var home = shipwreck();
        if (home == null) {
            return super.canAttack(target);
        }
        double radius = useReacquireRadius && target != getTarget()
                ? DrownedCaptainConfig.reacquireDistance() : PURSUIT_RADIUS;
        return !returning && withinTerritory(home, target, radius) && super.canAttack(target);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target == null || canAttack(target)) {
            super.setTarget(target);
            if (getTarget() != null) {
                useReacquireRadius = false;
            }
        }
    }

    @Override
    public void aiStep() {
        if (!level().isClientSide && isAlive()) {
            var home = shipwreck();
            var target = getTarget();
            if (home == null) {
                returning = false;
                useReacquireRadius = false;
            } else if (target != null && !withinTerritory(home, target, PURSUIT_RADIUS)) {
                super.setTarget(null);
                returning = true;
                useReacquireRadius = true;
            }
        }
        super.aiStep();
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        return isAlive() && (!returning || shipwreck() == null) && !holdsGun() && hurtWithBlade(target, 8, 10, 12);
    }

    @Override
    protected void blockedByShield(LivingEntity defender) {
        super.blockedByShield(defender);
        if (!level().isClientSide && defender instanceof Player player && player.isBlocking()
                && getMainHandItem().is(ModItems.SEA_PLATINUM_CUTLASS.get())) {
            player.disableShield();
        }
    }

    @Override
    public void performRangedAttack(LivingEntity target, float distanceFactor) {
        var home = shipwreck();
        if (isAlive() && holdsGun() && (home == null || (!returning && withinTerritory(home, target, PURSUIT_RADIUS)))) {
            Vec3 aimAt = target.getEyePosition().lerp(target.position(), 0.3);
            Vec3 forward = aimAt.subtract(getEyePosition()).normalize();
            Vec3 muzzle = getEyePosition().add(forward.scale(0.65)).add(0.0, -0.16, 0.0);
            FlintlockCombat.fireCaptain(this, InteractionHand.MAIN_HAND, muzzle, aimAt.subtract(muzzle));
        }
    }

    public Action action() {
        return Action.VALUES[entityData.get(ACTION)];
    }

    public float actionTicks(float partialTick) {
        return Math.max(0L, level().getGameTime() - entityData.get(ACTION_START)) + partialTick;
    }

    private void startAction(Action action) {
        entityData.set(ACTION_START, level().getGameTime());
        entityData.set(ACTION, action.ordinal());
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (isDeadOrDying()) {
            if (dead) {
                selectDeathAnimation();
            }
            startAction(Action.NONE);
            getNavigation().stop();
            setDeltaMovement(Vec3.ZERO);
        }
    }

    public DeathAnimation deathAnimation() {
        return DeathAnimation.VALUES[entityData.get(DEATH_ANIMATION)];
    }

    private void selectDeathAnimation() {
        if (!level().isClientSide && deathAnimation() == DeathAnimation.PENDING) {
            setDeathAnimation(isInWaterOrBubble() ? DeathAnimation.WATER : DeathAnimation.LAND);
        }
    }

    private void setDeathAnimation(DeathAnimation animation) {
        entityData.set(DEATH_ANIMATION, (byte) animation.ordinal());
    }

    @Override
    public void travel(Vec3 movement) {
        if (isDeadOrDying()) {
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        super.travel(movement);
    }

    @Override
    protected void tickDeath() {
        selectDeathAnimation();
        if (++deathTime >= DEATH_TICKS && !level().isClientSide && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(RemovalReason.KILLED);
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean creditedToPlayer) {
        super.dropCustomDeathLoot(level, source, creditedToPlayer);
        int looting = source.getWeaponItem() == null ? 0 : EnchantmentHelper.getItemEnchantmentLevel(
                level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.LOOTING),
                source.getWeaponItem());
        dropWithLooting(getMainHandItem(), looting, 0.085F, 0.01F);
        dropWithLooting(stowedWeapon, looting, 0.085F, 0.01F);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (shipwreck != null && shipwreckDimension != null) {
            tag.put("Shipwreck", NbtUtils.writeBlockPos(shipwreck));
            tag.putString("ShipwreckDimension", shipwreckDimension.toString());
            boolean boundHere = shipwreck() != null;
            tag.putBoolean("ReturningToShipwreck", boundHere && returning);
            tag.putBoolean("UseReacquireRadius", boundHere && useReacquireRadius);
        }
        tag.put("StowedWeapon", stowedWeapon.save(registryAccess()));
        if (deathAnimation() != DeathAnimation.PENDING) {
            tag.putBoolean("LandDeath", deathAnimation() == DeathAnimation.LAND);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        var home = tag.getCompound("Shipwreck");
        shipwreck = NbtUtils.readBlockPos(tag, "Shipwreck").orElseGet(() -> home.contains("X", Tag.TAG_INT) && home.contains("Y", Tag.TAG_INT) && home.contains("Z", Tag.TAG_INT)
                ? new BlockPos(home.getInt("X"), home.getInt("Y"), home.getInt("Z")) : null);
        // Older shipwreck saves only include the position, so use their current dimension.
        shipwreckDimension = tag.contains("ShipwreckDimension") ? ResourceLocation.tryParse(tag.getString("ShipwreckDimension"))
                : level().dimension().location();
        boolean boundHere = shipwreck() != null;
        returning = boundHere && tag.getBoolean("ReturningToShipwreck");
        useReacquireRadius = boundHere && tag.getBoolean("UseReacquireRadius");
        stowedWeapon = ItemStack.parseOptional(registryAccess(), tag.getCompound("StowedWeapon"));
        if (isDeadOrDying() && (deathTime > 0 || tag.contains("LandDeath", Tag.TAG_BYTE))) {
            // A corpse from an older save was already playing the original clip.
            setDeathAnimation(tag.getBoolean("LandDeath") ? DeathAnimation.LAND : DeathAnimation.WATER);
        } else {
            setDeathAnimation(DeathAnimation.PENDING);
        }
    }

    public enum DeathAnimation {
        PENDING, LAND, WATER;

        private static final DeathAnimation[] VALUES = values();
    }

    public enum Action {
        NONE, MELEE, GUN_AIM, GUN_FIRE, WEAPON_SWITCH_TO_MELEE, WEAPON_SWITCH_TO_RANGED;

        private static final Action[] VALUES = values();
    }

    private final class CaptainCombatGoal extends Goal {
        private long nextMeleeAt;
        private int pathRetry;

        private CaptainCombatGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            var target = getTarget();
            return isAlive() && level().getDifficulty() != Difficulty.PEACEFUL && target != null && target.isAlive()
                    && canAttack(target) && okTarget(target);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            setAggressive(true);
            pathRetry = 0;
        }

        @Override
        public void stop() {
            if (isAlive()) {
                startAction(Action.NONE);
            }
            setAggressive(false);
            getNavigation().stop();
        }

        @Override
        public void tick() {
            var target = getTarget();
            if (target == null || !canUse()) {
                return;
            }
            getLookControl().setLookAt(target, 30.0F, 30.0F);
            int elapsed = (int) actionTicks(0.0F);
            long now = level().getGameTime();
            double distance = distanceToSqr(target);
            boolean visible = getSensing().hasLineOfSight(target);
            boolean inReach = withinCutlassReach(target);
            switch (action()) {
                case WEAPON_SWITCH_TO_MELEE, WEAPON_SWITCH_TO_RANGED -> {
                    if (elapsed >= SWITCH_EQUIP_TICK && holdsGun() == (action() == Action.WEAPON_SWITCH_TO_MELEE)) {
                        swapWeapons();
                    }
                    if (elapsed >= SWITCH_TICKS) {
                        startAction(Action.NONE);
                    }
                }
                case MELEE -> {
                    if (elapsed >= MELEE_TICKS) {
                        startAction(Action.NONE);
                    }
                }
                case GUN_FIRE -> {
                    if (elapsed >= FIRE_TICKS - GUN_FIRE_ANIMATION_OFFSET) {
                        startAction(Action.GUN_AIM);
                    }
                }
                case NONE, GUN_AIM -> {
                    if (holdsGun() && distance <= Mth.square(MELEE_SWITCH_DISTANCE)) {
                        beginAction(Action.WEAPON_SWITCH_TO_MELEE);
                    } else if (!holdsGun() && distance >= Mth.square(RANGED_SWITCH_DISTANCE)) {
                        beginAction(Action.WEAPON_SWITCH_TO_RANGED);
                    } else if (visible && (inReach || holdsGun())) {
                        getNavigation().stop();
                        pathRetry = 0;
                        if (holdsGun()) {
                            if (FlintlockCombat.captainRegenerationRemaining(DrownedCaptain.this) == 0) {
                                startAction(Action.GUN_FIRE);
                                performRangedAttack(target, 1.0F);
                            } else if (action() != Action.GUN_AIM) {
                                startAction(Action.GUN_AIM);
                            }
                        } else if (now >= nextMeleeAt && hasClearCutlassPath(target)) {
                            nextMeleeAt = now + MELEE_INTERVAL;
                            startAction(Action.MELEE);
                            doHurtTarget(target);
                        }
                    } else {
                        if (action() == Action.GUN_AIM) {
                            startAction(Action.NONE);
                        }
                        if (--pathRetry <= 0) {
                            pathRetry = 10;
                            getNavigation().moveTo(target, 1.0);
                        }
                    }
                }
            }
        }

        private void beginAction(Action action) {
            getNavigation().stop();
            pathRetry = 0;
            startAction(action);
        }
    }

    private final class ReturnToShipwreckGoal extends Goal {
        private int pathRetry;

        private ReturnToShipwreckGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return returning && isAlive() && shipwreck() != null;
        }

        @Override
        public void start() {
            pathRetry = 0;
        }

        @Override
        public void stop() {
            setSearchingForLand(false);
            getNavigation().stop();
        }

        @Override
        public void tick() {
            var home = shipwreck();
            if (home == null || home.closerToCenterThan(position(), RETURN_RADIUS)) {
                returning = false;
                return;
            }
            setSearchingForLand(isInWater() && level().getFluidState(home).is(FluidTags.WATER));
            if (--pathRetry <= 0) {
                pathRetry = adjustedTickDelay(12);
                Vec3 center = Vec3.atBottomCenterOf(home);
                if (!getNavigation().moveTo(center.x, center.y, center.z, 1.0)) {
                    Vec3 waypoint = DefaultRandomPos.getPosTowards(DrownedCaptain.this, 12, 7, center, Math.PI / 2);
                    if (waypoint != null) {
                        getNavigation().moveTo(waypoint.x, waypoint.y, waypoint.z, 1.0);
                    }
                }
            }
        }
    }
}
