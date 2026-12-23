package aquaticexpansion.entity.fish;

import aquaticexpansion.mako.MakoMelee;
import net.minecraft.server.level.ServerLevel;

import net.minecraft.world.item.enchantment.EnchantmentHelper;

import net.minecraft.core.Holder;

import aquaticexpansion.AquaticExpansion;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

public final class ShortfinMakoShark extends AbstractSharkEntity {
    public static final String ID = "shortfin_mako_shark";
    public static final float WIDTH = 1.35F;
    public static final float HEIGHT = 0.95F;
    private static final double CRUISE_SPEED = 1.0;
    private static final double CHASE_SPEED = 2.5;
    private static final double CHASE_RANGE = 32.0;
    private static final double BITE_RANGE = 1.8;
    private static final double NORMAL_DAMAGE = 7.0;
    private static final int CHASE_TICKS = 160;
    private static final int BITE_INTERVAL = 20;
    private static final int KILL_COOLDOWN = 1200;
    private static final byte BITE_EVENT = 64;
    private static final TagKey<EntityType<?>> PREY = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, ID + "_prey"));
    private static final ResourceKey<DamageType> BITE_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, ID + "_bite"));
    private static final HuntSettings HUNT = new HuntSettings(PREY, 24.0, 240, 0.20F,
            CHASE_SPEED, BITE_RANGE, CHASE_TICKS, 900, 1200, CHASE_RANGE);
    static final int BREACH_TICKS = 30;
    private static final double BREACH_FORWARD = 0.40;
    private static final double BREACH_LIFT = 0.54;
    private static final double BREACH_GRAVITY = 0.046;

    @Nullable private LivingEntity attacker;
    private long retaliationUntil;
    private long nextBiteAt;
    private int clientBiteStartedAt = Integer.MIN_VALUE;
    private Vec3 breachVelocity = Vec3.ZERO;
    private int breachSurfaceY;
    private boolean breachFinishedMoving;

    public ShortfinMakoShark(EntityType<? extends ShortfinMakoShark> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 30.0).add(Attributes.MOVEMENT_SPEED, 0.8)
                .add(Attributes.ATTACK_DAMAGE, NORMAL_DAMAGE)
                .add(Attributes.FOLLOW_RANGE, CHASE_RANGE + SWIM_PATH_PADDING);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new RetaliateGoal());
        goalSelector.addGoal(1, new BreachGoal());
        addPredationGoal(2, HUNT);
        addCruiseGoal(3, CRUISE_SPEED);
    }

    @Override
    protected int predationBiteLimit() {
        return Integer.MAX_VALUE;
    }

    @Override
    protected int predationKillCooldownTicks() {
        return KILL_COOLDOWN;
    }

    @Override
    protected boolean isAllowedPrey(LivingEntity prey) {
        return !(prey instanceof Player);
    }

    @Override
    public double getAttributeValue(Holder<Attribute> attribute) {
        double value = super.getAttributeValue(attribute);
        if (attribute != Attributes.ATTACK_DAMAGE) {
            return value;
        }
        return value + switch (level().getDifficulty()) {
            case EASY -> -2;
            case HARD -> 2;
            default -> 0;
        };
    }

    @Override
    protected boolean tryBite(Entity target) {
        long now = level().getGameTime();
        if (now < nextBiteAt) {
            return false;
        }
        nextBiteAt = now + BITE_INTERVAL;
        level().broadcastEntityEvent(this, BITE_EVENT);
        return doHurtTarget(target);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        if (!(target instanceof LivingEntity victim) || !validOpponent(victim)) {
            return false;
        }
        var type = level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(BITE_DAMAGE);
        var source = new DamageSource(type, this);
        if (!victim.hurt(source, (float) getAttributeValue(Attributes.ATTACK_DAMAGE))) {
            return false;
        }
        if (level() instanceof ServerLevel server) EnchantmentHelper.doPostAttackEffects(server, victim, source);
        setLastHurtMob(victim);
        return true;
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == BITE_EVENT) {
            clientBiteStartedAt = tickCount;
        } else {
            super.handleEntityEvent(event);
        }
    }

    public float biteAnimationTicks(float ageInTicks) {
        return ageInTicks - clientBiteStartedAt;
    }

    @Override
    public boolean hurt(DamageSource damage, float amount) {
        boolean hit = super.hurt(damage, amount);
        if (hit && !level().isClientSide && isAlive() && damage.getEntity() instanceof LivingEntity source
                && validOpponent(source) && distanceToSqr(source) <= CHASE_RANGE * CHASE_RANGE
                && (attacker == null || attacker == source || getTarget() != attacker)) {
            attacker = source;
            retaliationUntil = level().getGameTime() + CHASE_TICKS;
        }
        return hit;
    }

    private boolean validOpponent(LivingEntity target) {
        return target != this && target.level() == level() && target.isAlive() && canAttack(target)
                && !PelagicDepth.unsafeTarget(this, target)
                && (!(target instanceof Player player) || !player.isCreative() && !player.isSpectator()
                && level().getDifficulty() != Difficulty.PEACEFUL);
    }

    private boolean withinBiteRange(LivingEntity target) {
        return MakoMelee.distanceSqr(this, target) <= BITE_RANGE * BITE_RANGE
                && getSensing().hasLineOfSight(target) && MakoMelee.clearContact(this, target);
    }

    private final class RetaliateGoal extends Goal {
        @Nullable private LivingEntity target;
        @Nullable private Path approach;
        private long nextPathAt;
        private boolean blocked;

        private RetaliateGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            if (attacker == null || !validOpponent(attacker) || level().getGameTime() >= retaliationUntil) {
                attacker = null;
                return false;
            }
            if (!isInWater() || !attacker.isInWater() || distanceToSqr(attacker) > CHASE_RANGE * CHASE_RANGE) {
                return false;
            }
            target = attacker;
            boolean inReach = withinBiteRange(target);
            approach = inReach ? null : getNavigation().createPath(target, 1);
            if (!inReach && (approach == null || !approach.canReach())) {
                attacker = null;
                return false;
            }
            return true;
        }

        @Override
        public void start() {
            setTarget(target);
            setMotion(Motion.PREDATE);
            nextPathAt = level().getGameTime() + 10;
            blocked = approach != null && !getNavigation().moveTo(approach, CHASE_SPEED);
        }

        @Override
        public boolean canContinueToUse() {
            return !blocked && target != null && target == attacker && getTarget() == target
                    && level().getGameTime() < retaliationUntil && isInWater() && target.isInWater()
                    && validOpponent(target) && distanceToSqr(target) <= CHASE_RANGE * CHASE_RANGE;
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
            getLookControl().setLookAt(target);
            if (withinBiteRange(target)) {
                getNavigation().stop();
                tryBite(target);
            } else if (level().getGameTime() >= nextPathAt) {
                nextPathAt = level().getGameTime() + 10;
                Path path = getNavigation().createPath(target, 1);
                blocked = path == null || !path.canReach() || !getNavigation().moveTo(path, CHASE_SPEED);
            }
        }

        @Override
        public void stop() {
            if (getTarget() == target) {
                setTarget(null);
            }
            if (attacker == target) {
                attacker = null;
            }
            target = null;
            approach = null;
            getNavigation().stop();
            setMotion(Motion.SWIM);
        }
    }

    @Override
    public void travel(Vec3 input) {
        if (level().isClientSide || motion() != Motion.BREACH || breachFinishedMoving) {
            super.travel(input);
            return;
        }
        setDeltaMovement(breachVelocity);
        move(MoverType.SELF, breachVelocity);
        if (horizontalCollision || verticalCollision || (breachVelocity.y < 0 && getY() <= breachSurfaceY - 0.75)) {
            breachFinishedMoving = true;
            setDeltaMovement(Vec3.ZERO);
        } else {
            breachVelocity = breachVelocity.add(0, -BREACH_GRAVITY, 0);
            setDeltaMovement(breachVelocity);
        }
    }

    private Vec3 breachLaunch() {
        return Vec3.directionFromRotation(0, getYRot()).scale(BREACH_FORWARD).add(0, BREACH_LIFT, 0);
    }

    @Nullable
    BlockPos findBreachSurface() {
        if (!isInWater()) {
            return null;
        }
        BlockPos top = blockPosition();
        if (level().getFluidState(top.above()).is(FluidTags.WATER)) {
            top = top.above();
        }
        int surfaceY = top.getY() + 1;
        double depth = surfaceY - getY();
        if (depth < 0.75 || depth > 2.0 || !openWater(top)) {
            return null;
        }

        Vec3 offset = Vec3.ZERO;
        Vec3 velocity = breachLaunch();
        for (int step = 0; step < BREACH_TICKS; step++) {
            offset = offset.add(velocity);
            var box = getBoundingBox().move(offset);
            BlockPos surface = BlockPos.containing(getX() + offset.x, top.getY(), getZ() + offset.z);
            if (!openWater(surface) || !level().noCollision(this, box)) {
                return null;
            }
            if (velocity.y < 0 && getY() + offset.y <= surfaceY - 0.75) {
                return top;
            }
            velocity = velocity.add(0, -BREACH_GRAVITY, 0);
        }
        return null;
    }

    private boolean openWater(BlockPos surface) {
        if (!level().hasChunksAt(surface.offset(-2, 0, -2), surface.offset(2, 0, 2))
                || !level().isEmptyBlock(surface.above())
                || level().getHeight(Heightmap.Types.MOTION_BLOCKING, surface.getX(), surface.getZ()) > surface.getY() + 1
                || !level().getFluidState(surface).is(FluidTags.WATER)
                || !WaterColumn.isDeep(level(), surface)) {
            return false;
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (!level().getFluidState(surface.relative(direction, 2)).is(FluidTags.WATER)) {
                return false;
            }
        }
        return true;
    }

    private final class BreachGoal extends Goal {
        private long nextCheckAt;
        private long endAt;
        private int launchSurfaceY;

        private BreachGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            long now = level().getGameTime();
            if (getTarget() != null || !isInWater() || now < nextCheckAt) {
                return false;
            }
            nextCheckAt = now + 120;
            if (getRandom().nextFloat() >= 0.20F) {
                return false;
            }
            BlockPos surface = findBreachSurface();
            if (surface == null) {
                return false;
            }
            launchSurfaceY = surface.getY() + 1;
            return true;
        }

        @Override
        public void start() {
            long now = level().getGameTime();
            endAt = now + BREACH_TICKS;
            nextCheckAt = now + 900 + getRandom().nextInt(301);
            getNavigation().stop();
            breachVelocity = breachLaunch();
            breachSurfaceY = launchSurfaceY;
            breachFinishedMoving = false;
            setDeltaMovement(breachVelocity);
            hasImpulse = true;
            setMotion(Motion.BREACH);
        }

        @Override
        public boolean canContinueToUse() {
            return !onGround() && level().getGameTime() < endAt;
        }

        @Override
        public void stop() {
            setMotion(Motion.SWIM);
            breachVelocity = Vec3.ZERO;
            breachFinishedMoving = false;
            if (isInWater()) {
                setDeltaMovement(Vec3.ZERO);
            }
        }
    }
}
