package aquaticexpansion.entity.monster;

import net.minecraft.world.level.storage.loot.LootTable;

import net.minecraft.resources.ResourceKey;

import aquaticexpansion.entity.projectile.HarpoonProjectile;
import aquaticexpansion.item.HarpoonItem;
import aquaticexpansion.item.HarpoonVariant;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModSoundEvents;
import java.util.EnumSet;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class DrownedFisherman extends AbstractAdultDrowned {
    public static final String ID = "drowned_fisherman";
    private static final int AIM_TICKS = 12;
    private static final int THROW_TICKS = 8;
    private static final int RELEASE_TICK = 3;
    private static final int MELEE_TICKS = 15;
    private static final int PREVIOUS_MELEE_WINDUP = 7;
    private static final int RANGED_INTERVAL = 40;
    private static final int MELEE_INTERVAL = 20;
    private static final int RANGED_RANGE_SQR = 10 * 10;
    private static final EntityDataAccessor<Integer> ATTACK_PHASE =
            SynchedEntityData.defineId(DrownedFisherman.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> PHASE_START =
            SynchedEntityData.defineId(DrownedFisherman.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Boolean> HARPOON_RELEASED =
            SynchedEntityData.defineId(DrownedFisherman.class, EntityDataSerializers.BOOLEAN);

    public DrownedFisherman(EntityType<? extends DrownedFisherman> type, Level level) {
        super(type, level);
    }

    public static EntityType<?> selectWildDrownedVariant(EntityType<?> candidate, RandomSource random) {
        if (candidate != EntityType.DROWNED) {
            return candidate;
        }
        // Keep the original fisherman range, then use five of the remaining slots for sailors.
        int roll = random.nextInt(100);
        if (roll < 25) {
            return ModEntityTypes.DROWNED_FISHERMAN.get();
        }
        return roll < 30 ? ModEntityTypes.DROWNED_SAILOR.get() : candidate;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ATTACK_PHASE, AttackPhase.NONE.ordinal());
        builder.define(PHASE_START, 0L);
        builder.define(HARPOON_RELEASED, false);
    }

    @Override
    protected void addBehaviourGoals() {
        super.addBehaviourGoals();
        goalSelector.removeAllGoals(goal -> goal instanceof MeleeAttackGoal || goal instanceof RangedAttackGoal);
        goalSelector.addGoal(2, new HarpoonCombatGoal());
    }

    @Override
    protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
        equipHarpoonIfMissing(random);
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (!level().isClientSide) {
            // With custom NBT, /summon can skip finalizeSpawn entirely.
            equipHarpoonIfMissing(random);
        }
    }

    private void equipHarpoonIfMissing(RandomSource random) {
        if (getMainHandItem().getItem() instanceof HarpoonItem harpoon
                && (harpoon.variant() == HarpoonVariant.BAMBOO || harpoon.variant() == HarpoonVariant.FLINT
                    || harpoon.variant() == HarpoonVariant.IRON)) {
            return;
        }
        HarpoonVariant variant = switch (random.nextInt(4)) {
            case 0 -> HarpoonVariant.BAMBOO;
            case 3 -> HarpoonVariant.IRON;
            default -> HarpoonVariant.FLINT;
        };
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.harpoon(variant)));
    }

    @Override
    public boolean wantsToPickUp(ItemStack stack) {
        return false;
    }

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }

    @Override
    protected void handleAttributes(float specialMultiplier) {
        super.handleAttributes(specialMultiplier);
        // A vanilla leader can gain extra health. This variant always starts with 20 HP.
        var health = getAttribute(Attributes.MAX_HEALTH);
        health.getModifiers().stream()
                .filter(modifier -> modifier.id().equals(ResourceLocation.withDefaultNamespace("leader_zombie_bonus")))
                .toList().forEach(health::removeModifier);
    }

    @Override
    public ResourceKey<LootTable> getDefaultLootTable() {
        return EntityType.DROWNED.getDefaultLootTable();
    }

    @Override
    public void performRangedAttack(LivingEntity target, float distanceFactor) {
        if (level().isClientSide || !(getMainHandItem().getItem() instanceof HarpoonItem)) {
            return;
        }
        Vec3 hand = getEyePosition().add(Vec3.directionFromRotation(0.0F, yBodyRot + 90.0F).scale(0.3))
                .add(0.0, -0.2, 0.0).add(Vec3.directionFromRotation(0.0F, yBodyRot).scale(0.4));
        HarpoonProjectile projectile = new HarpoonProjectile(level(), hand, getMainHandItem());
        projectile.setOwner(this);
        projectile.launch(new Vec3(target.getX(), target.getY(0.5), target.getZ()).subtract(hand));
        if (level().addFreshEntity(projectile)) {
            entityData.set(HARPOON_RELEASED, true);
            playSound(ModSoundEvents.HARPOON_THROW.get(), 1.0F, 1.0F);
        }
    }

    public boolean isHarpoonReleased() {
        return attackPhase() == AttackPhase.THROW && entityData.get(HARPOON_RELEASED);
    }

    public Animation animation(float partialTick, boolean moving) {
        if (isDeadOrDying()) {
            return Animation.DEATH;
        }
        return switch (attackPhase()) {
            case AIM -> Animation.AIM;
            case THROW -> Animation.THROW;
            case MELEE -> Animation.MELEE;
            case NONE -> hurtTime > 0 && hurtDuration - hurtTime + partialTick < 8.0F
                    ? Animation.HURT : isVisuallySwimming() ? Animation.SWIM : moving ? Animation.MOVE : Animation.IDLE;
        };
    }

    public float animationTicks(Animation animation, float partialTick) {
        return switch (animation) {
            case AIM, THROW, MELEE -> phaseTicks() + partialTick;
            case HURT -> hurtDuration - hurtTime + partialTick;
            case DEATH -> deathTime + partialTick;
            default -> tickCount + partialTick;
        };
    }

    private AttackPhase attackPhase() {
        return AttackPhase.VALUES[entityData.get(ATTACK_PHASE)];
    }

    private int phaseTicks() {
        return (int) Math.max(0L, level().getGameTime() - entityData.get(PHASE_START));
    }

    private void setAttackPhase(AttackPhase phase) {
        entityData.set(ATTACK_PHASE, phase.ordinal());
        entityData.set(PHASE_START, level().getGameTime());
        entityData.set(HARPOON_RELEASED, false);
    }

    public enum Animation {
        IDLE, SWIM, MOVE, AIM, THROW, MELEE, HURT, DEATH
    }

    private enum AttackPhase {
        NONE, AIM, THROW, MELEE;

        private static final AttackPhase[] VALUES = values();
    }

    private final class HarpoonCombatGoal extends Goal {
        private long nextMeleeAt;
        private long nextAttackAt;
        private int pathRetryTicks;
        private LivingEntity attackTarget;

        private HarpoonCombatGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            return level().getDifficulty() != Difficulty.PEACEFUL
                    && target != null && target.isAlive() && canAttack(target) && okTarget(target);
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void stop() {
            attackTarget = null;
            setAttackPhase(AttackPhase.NONE);
            setAggressive(false);
            getNavigation().stop();
        }

        @Override
        public void start() {
            setAggressive(true);
            pathRetryTicks = 0;
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null) {
                return;
            }
            getLookControl().setLookAt(target, 30.0F, 30.0F);
            boolean inReach = isWithinMeleeAttackRange(target);
            boolean visible = getSensing().hasLineOfSight(target);
            boolean canThrow = visible && distanceToSqr(target) <= RANGED_RANGE_SQR
                    && getMainHandItem().getItem() instanceof HarpoonItem;
            long now = level().getGameTime();
            int elapsed = phaseTicks();
            switch (attackPhase()) {
                case AIM -> {
                    if (!canThrow || target != attackTarget || inReach) {
                        setAttackPhase(AttackPhase.NONE);
                    } else if (elapsed >= AIM_TICKS) {
                        setAttackPhase(AttackPhase.THROW);
                    }
                }
                case THROW -> {
                    if (elapsed == RELEASE_TICK) {
                        if (target == attackTarget && canThrow && !inReach) {
                            performRangedAttack(target, 1.0F);
                        }
                        scheduleNextAttack(now, RANGED_INTERVAL);
                    }
                    if (elapsed >= THROW_TICKS) {
                        setAttackPhase(AttackPhase.NONE);
                    }
                }
                case MELEE -> {
                    if (elapsed >= MELEE_TICKS) {
                        setAttackPhase(AttackPhase.NONE);
                    }
                }
                case NONE -> {
                    if (visible && (inReach || canThrow)) {
                        getNavigation().stop();
                        pathRetryTicks = 0;
                        if (inReach && now >= nextMeleeAt) {
                            scheduleNextAttack(now, MELEE_INTERVAL);
                            setAttackPhase(AttackPhase.MELEE);
                            doHurtTarget(target);
                        } else if (!inReach && now >= nextAttackAt) {
                            attackTarget = target;
                            setAttackPhase(AttackPhase.AIM);
                        }
                    } else if (--pathRetryTicks <= 0) {
                        pathRetryTicks = 10;
                        getNavigation().moveTo(target, 1.0);
                    }
                }
            }
        }

        private void scheduleNextAttack(long now, int interval) {
            nextAttackAt = now + interval;
            // Preserve the old hit-to-hit interval now that the melee damage occurs on the first frame.
            nextMeleeAt = nextAttackAt + PREVIOUS_MELEE_WINDUP;
        }
    }
}
