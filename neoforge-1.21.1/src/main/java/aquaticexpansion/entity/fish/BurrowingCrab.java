package aquaticexpansion.entity.fish;

import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

public final class BurrowingCrab extends AbstractBreedableMarineFish {
    public enum Action { IDLE, CRAWL, SWIM, FLEE, BURROW, BURIED, EMERGE }
    private static final Action[] ACTIONS = Action.values();
    private static final EntityDataAccessor<Byte> ACTION = SynchedEntityData.defineId(BurrowingCrab.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> SINCE = SynchedEntityData.defineId(BurrowingCrab.class, EntityDataSerializers.LONG);
    static final TagKey<Block> SUBSTRATE = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("aquatic_expansion", "crab_burrow_substrates"));
    private static final int THREAT_RADIUS = 10;
    private static final double FLEE_SPEED = 1.5;
    private BlockPos anchor;
    private Vec3 danger;
    private Vec3 swimTarget;
    private int fleeTicks;
    private int swimTicks;
    private long nextRoute;

    public BurrowingCrab(EntityType<? extends BurrowingCrab> type, Level level) {
        super(type, level);
        moveControl = new CrabControl();
    }

    public static AttributeSupplier.Builder attributes(double health, double speed) {
        return createMobAttributes().add(Attributes.STEP_HEIGHT, 1.0).add(Attributes.MAX_HEALTH, health).add(Attributes.MOVEMENT_SPEED, speed);
    }

    public static boolean checkSpawnRules(EntityType<BurrowingCrab> type, LevelAccessor level, MobSpawnType reason,
                                          BlockPos pos, RandomSource random) {
        return level.getFluidState(pos).is(FluidTags.WATER) && crawlCell(level, pos, false)
                && level.getFluidState(pos.above()).is(FluidTags.WATER);
    }

    static boolean crawlCell(net.minecraft.world.level.BlockGetter level, BlockPos pos, boolean land) {
        if (SeabedNavigation.hasCrawlSurface(level, pos, land)) return true;
        // Mud supports the crab one eighth of a block below the normal cell boundary.
        return level.getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.MUD)
                && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && (level.getFluidState(pos).is(FluidTags.WATER) || land && level.getFluidState(pos).isEmpty());
    }

    private boolean swimmer() { return getType() == ModEntityTypes.SWIMMING_CRAB.get(); }
    @Override protected List<String> variants() { return List.of("default"); }
    @Override protected boolean canGrowHere() { return isInWater(); }
    @Override protected boolean inBreedingHabitat() { return isInWater() || onGround(); }
    @Override protected boolean canBreedInCurrentState() { return !digging() && fleeTicks == 0 && swimTicks == 0; }
    @Override protected boolean isSpeciesBreedingFood(ItemStack stack) { return stack.is(Items.KELP) || stack.is(Items.SEAGRASS); }
    @Override protected boolean flopsWhenStranded() { return false; }
    @Override protected void handleAirSupply(int air) { setAirSupply(getMaxAirSupply()); }
    @Override protected PathNavigation createNavigation(Level level) { return new SeabedNavigation(this, level, true); }
    @Override public ItemStack getBucketItemStack() {
        return new ItemStack(swimmer() ? ModItems.SWIMMING_CRAB_BUCKET.get() : ModItems.BROWN_CRAB_BUCKET.get());
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACTION, (byte) 0);
        builder.define(SINCE, 0L);
    }

    public Action action() { return ACTIONS[entityData.get(ACTION)]; }
    public long actionMillis(float partial) {
        return (long) (50 * (Math.max(0L, level().getGameTime() - entityData.get(SINCE)) + partial));
    }

    private void action(Action action) {
        if (action != action()) {
            entityData.set(SINCE, level().getGameTime());
            entityData.set(ACTION, (byte) action.ordinal());
        }
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ACTION.equals(key)) refreshDimensions();
    }

    @Override public EntityDimensions getDefaultDimensions(Pose pose) {
        EntityDimensions size = super.getDefaultDimensions(pose);
        return action() == Action.BURIED ? size.scale(0.85F, 0.4F) : size;
    }

    private boolean digging() {
        return action() == Action.BURROW || action() == Action.BURIED || action() == Action.EMERGE;
    }

    public static boolean visibleTo(LivingEntity observer, LivingEntity prey) {
        return !(prey instanceof BurrowingCrab crab) || crab.action() != Action.BURIED || observer instanceof HumpheadWrasse;
    }

    boolean isPredator(LivingEntity entity) {
        return entity instanceof HumpheadWrasse || entity instanceof GiantGrouper || entity instanceof TigerShark
                || swimmer() && (entity instanceof Grouper || entity instanceof Barracuda || entity instanceof BlacktipReefShark);
    }

    private LivingEntity nearestPredator() {
        return level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(THREAT_RADIUS),
                mob -> mob.isAlive() && isPredator(mob) && distanceToSqr(mob) <= THREAT_RADIUS * THREAT_RADIUS)
                .stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
    }

    private void clearActivity() {
        anchor = null;
        swimTarget = null;
        swimTicks = 0;
        nextRoute = 0;
        getNavigation().stop();
        action(Action.IDLE);
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        float before = getHealth() + getAbsorptionAmount();
        if (!super.hurt(source, amount)) return false;
        if (!level().isClientSide && isAlive() && getHealth() + getAbsorptionAmount() < before) {
            clearActivity();
            fleeTicks = 100;
            danger = source.getSourcePosition();
            action(Action.FLEE);
        }
        return true;
    }

    private void updateBurrow(ServerLevel level) {
        boolean scan = (tickCount + getId()) % 20 == 0;
        LivingEntity predator = scan ? nearestPredator() : null;
        if (digging()) {
            if (anchor == null || !anchor.equals(getOnPos()) || !level.getBlockState(anchor).is(SUBSTRATE)) {
                clearActivity();
                return;
            }
            long age = level.getGameTime() - entityData.get(SINCE);
            if (action() == Action.BURIED) {
                if (scan && predator == null && random.nextFloat() < 0.05F) action(Action.EMERGE);
            } else {
                boolean entering = action() == Action.BURROW;
                int duration = entering ? (swimmer() ? 21 : 33) : (swimmer() ? 14 : 25);
                if (age >= duration) {
                    if (entering) action(Action.BURIED);
                    else clearActivity();
                } else if (age % (entering ? 3 : 6) == 0) particles(level);
            }
            return;
        }
        if (fleeTicks > 0) fleeTicks--;
        if (fleeTicks == 0) danger = null;
        boolean routine = (tickCount + getId()) % 40 == 0 && random.nextFloat() < 0.01F && !isInLove();
        BlockPos floor = getOnPos();
        if ((predator != null || routine) && fleeTicks == 0 && swimTicks == 0 && onGround()
                && level.getBlockState(floor).is(SUBSTRATE)) {
            clearActivity();
            setDeltaMovement(0, getDeltaMovement().y, 0);
            anchor = floor;
            action(Action.BURROW);
            particles(level);
        } else if (predator != null && fleeTicks == 0) {
            danger = predator.position();
            fleeTicks = 20;
            nextRoute = 0;
            getNavigation().stop();
        }
    }

    private void particles(ServerLevel level) {
        double yaw = getYRot() * Mth.DEG_TO_RAD;
        var dust = new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(anchor));
        for (int side : new int[]{-1, 1}) {
            double offset = side * getBbWidth() * 0.4;
            level.sendParticles(dust, getX() + Math.cos(yaw) * offset, getY() + 0.025,
                    getZ() + Math.sin(yaw) * offset, 2, 0.05, 0.025, 0.05, 0.015);
        }
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("CrabSpeedUpdated", true);
        if (digging() && anchor != null) {
            tag.putString("BurrowAction", action().name());
            tag.putLong("BurrowFloor", anchor.asLong());
            tag.putInt("BurrowTicks", (int) Math.min(40, level().getGameTime() - entityData.get(SINCE)));
        }
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        // Older worlds serialized the original base speed. Keep modifiers and custom bases.
        if (!tag.getBoolean("CrabSpeedUpdated") && speed != null
                && speed.getBaseValue() == (swimmer() ? 0.115 : 0.09)) {
            speed.setBaseValue(speed.getBaseValue() / 2);
        }
        clearActivity();
        for (Action phase : List.of(Action.BURROW, Action.BURIED, Action.EMERGE)) {
            if (tag.contains("BurrowFloor") && tag.getString("BurrowAction").equals(phase.name())) {
                anchor = BlockPos.of(tag.getLong("BurrowFloor"));
                action(phase);
                entityData.set(SINCE, level().getGameTime() - Mth.clamp(tag.getInt("BurrowTicks"), 0, 40));
            }
        }
    }

    @Override public void aiStep() {
        if (level() instanceof ServerLevel server && isAlive() && !isNoAi()) updateBurrow(server);
        double x = getX(), z = getZ();
        super.aiStep();
        if (!level().isClientSide && !digging()) {
            double dx = getX() - x, dz = getZ() - z;
            action(swimTicks > 0 ? Action.SWIM : fleeTicks > 0 ? Action.FLEE
                    : dx * dx + dz * dz > 0.00002 ? Action.CRAWL : Action.IDLE);
        }
    }

    @Override protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(3, new RoamGoal());
    }

    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !isInWater()) {
            super.travel(input);
            return;
        }
        Vec3 v = getDeltaMovement();
        if (swimTicks == 0) v = v.add(0, -0.045, 0);
        move(MoverType.SELF, v);
        setDeltaMovement(v.scale(0.7));
    }

    private class CrabControl extends MoveControl {
        CrabControl() { super(BurrowingCrab.this); }
        @Override public void tick() {
            if (digging()) return;
            boolean swimming = swimTicks > 0 && swimTarget != null;
            if (!swimming && (operation != Operation.MOVE_TO || getNavigation().isDone())) return;
            operation = Operation.WAIT;
            Vec3 delta = (swimming ? swimTarget : new Vec3(wantedX, getY(), wantedZ)).subtract(position());
            double speed = swimming ? 0.175 : getAttributeValue(Attributes.MOVEMENT_SPEED) * speedModifier;
            if (swimming && fleeTicks > 0) speed *= FLEE_SPEED;
            Vec3 step = delta.normalize().scale(Math.min(speed, delta.length()));
            setYRot(rotlerp(getYRot(), (float)(Math.atan2(delta.z, delta.x) * Mth.RAD_TO_DEG) - 90, 45));
            setDeltaMovement(step.x, swimming ? step.y : getDeltaMovement().y, step.z);
        }
    }

    private class RoamGoal extends Goal {
        RoamGoal() { setFlags(EnumSet.of(Flag.MOVE)); }
        @Override public boolean canUse() { return !digging(); }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void stop() {
            getNavigation().stop();
            swimTicks = 0;
            swimTarget = null;
        }
        @Override public void tick() {
            if (swimTicks > 0) {
                if (!isInWater() || horizontalCollision || swimTarget.distanceToSqr(position()) < 0.16) swimTicks = 0;
                else swimTicks--;
                return;
            }
            long now = level().getGameTime();
            if (now < nextRoute || !getNavigation().isDone()) return;
            nextRoute = now + (fleeTicks > 0 ? 8 : 25);
            boolean swimming = swimmer() && isInWater() && (fleeTicks > 0 || random.nextInt(8) == 0);
            BlockPos origin = blockPosition();
            for (int attempt = 0; attempt < 12; attempt++) {
                BlockPos p = origin.offset(random.nextInt(11) - 5, swimming ? 1 + random.nextInt(2)
                        : random.nextInt(3) - 1, random.nextInt(11) - 5);
                Vec3 end = Vec3.atBottomCenterOf(p);
                if (end.distanceToSqr(position()) < 2 || danger != null
                        && end.subtract(position()).dot(position().subtract(danger)) <= 0) continue;
                if (swimming) {
                    if (!clearWaterPath(end)) continue;
                    swimTarget = end;
                    swimTicks = 18;
                } else {
                    if (!crawlCell(level(), p, !isInWater())) continue;
                    var path = getNavigation().createPath(p, 0);
                    if (path == null || !path.canReach()) continue;
                    getNavigation().moveTo(path, fleeTicks > 0 ? FLEE_SPEED : 1);
                }
                return;
            }
        }
    }

    private boolean clearWaterPath(Vec3 end) {
        Vec3 start = position();
        int steps = (int) Math.ceil(start.distanceTo(end) * 2);
        for (int i = 1; i <= steps; i++) {
            Vec3 p = start.lerp(end, (double) i / steps);
            if (!level().getFluidState(BlockPos.containing(p)).is(FluidTags.WATER)
                    || !level().noCollision(this, getBoundingBox().move(p.subtract(start)))) return false;
        }
        return true;
    }
}
