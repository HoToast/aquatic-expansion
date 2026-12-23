package aquaticexpansion.mako;

import aquaticexpansion.advancement.OceanAdvancements;
import aquaticexpansion.block.NavalMineTrigger;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Server-driven vehicle. Vanilla client-authoritative vehicle movement is intentionally unused. */
public final class MakoEntity extends Entity implements MenuProvider, NavalMineTrigger {
    public static final float MAX_HP = 120, START_HP = 20;
    private static final float BASE_ARMOR = 10;
    public static final double EYES = 3.0;
    private static final EntityDataAccessor<Float> HP = SynchedEntityData.defineId(MakoEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> FUEL = SynchedEntityData.defineId(MakoEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> AIR = SynchedEntityData.defineId(MakoEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MOTION = SynchedEntityData.defineId(MakoEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STATUS = SynchedEntityData.defineId(MakoEntity.class, EntityDataSerializers.INT);
    // A stationary remote passenger does not reliably send pitch to other clients.
    // A negative value means off. Otherwise pack both angles in units of 1/32 degree.
    private static final EntityDataAccessor<Integer> LAMPS = SynchedEntityData.defineId(MakoEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<ItemStack> LEFT_ARM = SynchedEntityData.defineId(MakoEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<ItemStack> RIGHT_ARM = SynchedEntityData.defineId(MakoEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<ItemStack> THRUSTER = SynchedEntityData.defineId(MakoEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<ItemStack> ARMOR = SynchedEntityData.defineId(MakoEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Integer> AMMO = SynchedEntityData.defineId(MakoEntity.class, EntityDataSerializers.INT);
    private final MakoBay bay = new MakoBay();
    final ArmControl arms = new ArmControl();
    private final MakoDrive drive = new MakoDrive();
    private final HullDamage damage = new HullDamage();
    private boolean settled;
    private int lerpSteps;
    private final MakoMotion gait = new MakoMotion();
    public MakoMotion gait() { return gait; }
    private int lastFootfall = -32;
    private double nextX, nextY, nextZ;
    private float nextYaw;
    private int hatch, oldHatch;
    private static final float HEAVY_HIT_THRESHOLD = 10F;
    private static final int HURT_SOUND_INTERVAL = 5;
    private boolean lastHurtWasHeavy;
    private int lastHurtSound = -HURT_SOUND_INTERVAL;
    private long airTick = Long.MIN_VALUE;
    private boolean supplied;

    public MakoEntity(EntityType<? extends MakoEntity> type, Level level) {
        super(type, level);
        blocksBuilding = true;
        bay.addListener(changed -> {
            sync();
            if (!level().isClientSide && !settled) {
                syncArm(LEFT_ARM, bay.getItem(MakoBay.LEFT));
                syncArm(RIGHT_ARM, bay.getItem(MakoBay.RIGHT));
                syncStack(THRUSTER, bay.getItem(MakoBay.THRUSTER));
                syncPlating();
                entityData.set(AMMO, bay.ammoCount());
            }
        });
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(HP, MAX_HP);
        builder.define(FUEL, 0);
        builder.define(AIR, 0);
        builder.define(MOTION, 0);
        builder.define(STATUS, 0);
        builder.define(LAMPS, -1);
        builder.define(LEFT_ARM, ItemStack.EMPTY);
        builder.define(RIGHT_ARM, ItemStack.EMPTY);
        builder.define(THRUSTER, ItemStack.EMPTY);
        builder.define(ARMOR, ItemStack.EMPTY);
        builder.define(AMMO, 0);
    }

    public MakoBay bay() { return bay; }
    public int ammoCount() { return entityData.get(AMMO); }
    public ItemStack installedArm(MakoModule.Mount side) {
        return switch (side) {
            case LEFT -> entityData.get(LEFT_ARM);
            case RIGHT -> entityData.get(RIGHT_ARM);
            default -> ItemStack.EMPTY;
        };
    }

    private void syncArm(EntityDataAccessor<ItemStack> key, ItemStack stack) {
        var side = key == LEFT_ARM ? MakoModule.Mount.LEFT : MakoModule.Mount.RIGHT;
        long ready = bay.ready(side);
        if (ready > level().getGameTime()) stack = MakoArmItem.display(stack, ready);
        syncStack(key, stack);
    }

    private void syncStack(EntityDataAccessor<ItemStack> key, ItemStack stack) {
        if (!ItemStack.matches(entityData.get(key), stack)) entityData.set(key, stack.copy());
    }

    public ItemStack installedThruster() { return entityData.get(THRUSTER); }
    public ItemStack installedPlating() { return entityData.get(ARMOR); }

    // The server mirrors the single plate slot to clients. No attribute modifiers to stack or persist.
    private MakoModule.Armor plating() {
        ItemStack stack = installedPlating();
        return bay.canPlaceItem(MakoBay.ARMOR, stack) ? (MakoModule.Armor)stack.getItem() : null;
    }

    public float armor() {
        var plate = plating();
        return BASE_ARMOR + (plate == null ? 0 : plate.armor(installedPlating()));
    }

    public float toughness() {
        var plate = plating();
        return plate == null ? 0 : plate.toughness(installedPlating());
    }

    public boolean fireproof() {
        var plate = plating();
        return plate != null && plate.fireproof(installedPlating());
    }

    private void syncPlating() {
        ItemStack next = bay.getItem(MakoBay.ARMOR);
        if (ItemStack.matches(installedPlating(), next)) return;
        boolean insulated = fireproof();
        entityData.set(ARMOR, next.copy());
        if (fireproof()) {
            damage.resetHeat();
            extinguish(this);
            if (pilot() != null) extinguish(pilot());
        } else if (insulated && (motion() & MakoDrive.LAVA) != 0) {
            drive.leaveLava();
            setDeltaMovement(Vec3.ZERO);
            entityData.set(MOTION, 0);
        }
    }

    private static void extinguish(Entity entity) {
        entity.clearFire();
        entity.setSharedFlagOnFire(false);
    }

    // Do not use fireImmune(): that would also make the hull invulnerable to fireball impacts.
    @Override public void setRemainingFireTicks(int ticks) {
        if (ticks <= 0 || !fireproof()) super.setRemainingFireTicks(ticks);
    }

    public static int damageStage(float hp) {
        return hp > 90 ? 0 : hp > 60 ? 1 : hp > 30 ? 2 : 3;
    }
    public float hp() { return entityData.get(HP); }
    public int fuel() { return entityData.get(FUEL); }
    public int oxygen() { return entityData.get(AIR); }
    public int motion() { return entityData.get(MOTION); }
    public int status() { return entityData.get(STATUS); }
    public float hatch(float partial) { return Mth.lerp(partial, oldHatch, hatch); }
    public Player pilot() { return getFirstPassenger() instanceof Player p ? p : null; }
    public boolean underwater() { return MakoDrive.waterAt(this, EYES); }
    public boolean canManage(Player p) {
        return !settled && isAlive() && p.isAlive() && !p.isSpectator() && p.level() == level()
                && (pilot() == p || (!isVehicle() && !p.isPassenger() && distanceToSqr(p) <= 64));
    }

    public boolean searchlights() { return entityData.get(LAMPS) >= 0; }
    public float lampYaw() { return (entityData.get(LAMPS) & 0x3fff) / 32F; }
    public float lampPitch() { return (entityData.get(LAMPS) >> 14) / 32F - 90; }

    void setSearchlights(boolean on) {
        if (level().isClientSide) return;
        var driver = pilot();
        if (!on || driver == null || !driver.isAlive() || bay.fuel() <= 0) {
            entityData.set(LAMPS, -1);
            return;
        }
        int yaw = Math.round(Mth.positiveModulo(driver.getYRot(), 360F) * 32);
        int pitch = Math.round((Mth.clamp(driver.getXRot(), -90, 90) + 90) * 32);
        entityData.set(LAMPS, pitch << 14 | yaw);
    }

    private void sync() {
        if (level().isClientSide || settled) return;
        if (searchlights()) setSearchlights(true);
        if ((motion() & MakoDrive.TURBINE) != 0 && (bay.turbine(this) == null || pilot() == null
                || pilot().containerMenu != pilot().inventoryMenu)) stopTurbine();
        entityData.set(FUEL, bay.fuel());
        entityData.set(AIR, bay.oxygen());
        entityData.set(STATUS, bay.recoveryTicks() > 0 ? 3 : bay.repairing() ? 2 : isVehicle() ? 1 : 0);
    }

    @Override
    public InteractionResult interact(Player p, InteractionHand hand) {
        if (!canManage(p)) return InteractionResult.FAIL;
        if (p.isShiftKeyDown()) {
            if (!level().isClientSide) p.openMenu(this);
        } else if (!p.getItemInHand(hand).isEmpty() || hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        } else if (hp() < START_HP) {
            p.displayClientMessage(Component.translatable("mako.low_hp"), true);
            return InteractionResult.FAIL;
        } else if (!level().isClientSide) {
            if (!p.startRiding(this)) return InteractionResult.FAIL;
            if (p instanceof ServerPlayer driver && pilot() == driver) OceanAdvancements.makoActivated(driver);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    protected boolean canAddPassenger(Entity rider) {
        return rider instanceof Player player && !isVehicle() && hp() >= START_HP && canManage(player);
    }

    @Override
    protected void addPassenger(Entity rider) {
        super.addPassenger(rider);
        drive.clear();
        if (level() instanceof ServerLevel server && rider instanceof Player p) {
            p.stopUsingItem();
            if (fireproof()) extinguish(p);
            for (ServerPlayer viewer : server.players()) {
                if (viewer.containerMenu instanceof MakoMenu menu && menu.owns(this)) viewer.closeContainer();
            }
            positionRider(p);
            sync();
        }
    }

    @Override
    protected void removePassenger(Entity rider) {
        if (!level().isClientSide) arms.stop(this);
        super.removePassenger(rider);
        setSearchlights(false);
        drive.clear();
        if (!level().isClientSide) sync();
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction move) {
        if (hasPassenger(passenger)) {
            move.accept(passenger, getX(), getY() + EYES - passenger.getEyeHeight(), getZ());
            passenger.fallDistance = 0;
        }
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        var level = level();
        Vec3 fallback = null;
        for (double radius : new double[]{1.85, 2.6, 3.4}) {
            for (int dy : new int[]{0, 1, -1, 2, -2, 3, 4}) {
                for (int i = 0; i < 8; i++) {
                    double angle = Math.toRadians(getYRot() + 45 * i);
                    Vec3 pos = position().add(Math.cos(angle) * radius, dy, Math.sin(angle) * radius);
                    AABB box = rider.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(pos);
                    BlockPos feet = BlockPos.containing(pos);
                    if (box.intersects(getBoundingBox()) || !level.hasChunkAt(feet)
                            || !level.getWorldBorder().isWithinBounds(box) || !level.noCollision(rider, box)
                            || level.getFluidState(feet).is(net.minecraft.tags.FluidTags.LAVA)
                            || level.getBlockState(feet).is(net.minecraft.tags.BlockTags.FIRE)) continue;
                    if (!level.noCollision(rider, box.move(0, -.1, 0)) ||
                            level.getFluidState(feet).is(net.minecraft.tags.FluidTags.WATER)) return pos;
                    if (fallback == null) fallback = pos;
                }
            }
        }
        return fallback != null ? fallback : super.getDismountLocationForPassenger(rider);
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        if (!canManage(player)) return null;
        if (pilot() == player) { drive.clear(); stopTurbine(); arms.stop(this); }
        return new MakoMenu(id, inventory, this);
    }

    private void stopTurbine() { entityData.set(MOTION, motion() & ~MakoDrive.TURBINE); }

    void command(Player player, int keys) {
        if (keys >= ArmControl.KEYS && keys <= ArmControl.PAUSE) arms.receive(this, player, keys);
        else drive.receive(this, player, keys);
    }

    boolean supplyAir() {
        if (!(level() instanceof ServerLevel server)) return oxygen() > 0 && underwater();
        if (airTick != server.getGameTime()) {
            airTick = server.getGameTime();
            supplied = pilot() != null && pilot().isAlive() && underwater() && bay.breathe(server);
        }
        return supplied;
    }

    // Keep vanilla movement game events, without an extra set of block steps over the metal feet.
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.EVENTS; }

    // Once per client entity tick, independent of frame rate, camera, cockpit motion and render passes.
    private void playFootfall() {
        int flags = motion();
        if ((flags & MakoDrive.GROUNDED_STRIDE) == 0 || isSilent()) return;
        boolean wet = (flags & MakoDrive.WET) != 0;
        if (!gait.contact() || tickCount - lastFootfall < 7) return;
        lastFootfall = tickCount;
        boolean left = gait.left();
        double side = left ? .55 : -.55;
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        float pitch = (left ? .98F : 1.02F) + (random.nextFloat() - .5F) * .045F;
        level().playLocalSound(getX() + side * Mth.cos(yaw), getY() + .15, getZ() + side * Mth.sin(yaw),
                (wet ? ModSoundEvents.MAKO_SEABED_STEP : ModSoundEvents.MAKO_STEP).get(),
                SoundSource.NEUTRAL, wet ? .78F : .88F, pitch, false);
    }

    @Override
    public void tick() {
        super.tick();
        if (isRemoved()) return;
        if (level() instanceof ServerLevel server) {
            Player rider = pilot();
            if (rider != null && (!rider.isAlive() || rider.isRemoved() || rider.level() != level())) rider.stopRiding();
            entityData.set(MOTION, drive.move(server, this, pilot()));
            if (isRemoved()) return;
            arms.tick(this);
            bay.tick(this);
            sync();
        } else {
            if (lerpSteps > 0) {
                double f = 1.0 / lerpSteps--;
                setPos(Mth.lerp(f, getX(), nextX), Mth.lerp(f, getY(), nextY), Mth.lerp(f, getZ(), nextZ));
                setYRot(getYRot() + (float)f * Mth.wrapDegrees(nextYaw - getYRot()));
            }
            oldHatch = hatch;
            hatch = Mth.clamp(hatch + (isVehicle() ? -1 : 1), 0, 28);
            gait.advance(this);
            playFootfall();
        }
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        nextX = x;
        nextY = y;
        nextZ = z;
        nextYaw = yaw;
        lerpSteps = 3;
    }

    @Override public boolean isPickable() { return isAlive(); }
    @Override public boolean canBeCollidedWith() { return isAlive(); }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean canChangeDimensions(Level from, Level to) { return false; }
    @Override public boolean canUsePortal(boolean allowPassengers) { return false; }
    @Override public boolean canTriggerNavalMine() { return isAlive(); }
    @Override public float maxUpStep() { return drive.allowStep() ? 1.5F : 0; }
    @Override public void push(Entity other) {}
    @Override public void push(double x, double y, double z) {}
    @Override public ItemStack getPickResult() { return new ItemStack(ModItems.MAKO_CHASSIS.get()); }

    @Override
    public boolean causeFallDamage(float height, float multiplier, DamageSource source) {
        return height > 12 && hurt(source, Mth.ceil((height - 12) * multiplier));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || settled || !isAlive() || isInvulnerableTo(source)) return false;
        float loss = damage.apply(this, source, amount);
        if (loss <= 0) return false;
        entityData.set(HP, Math.max(0, hp() - loss));
        if (hp() <= 0) {
            finish(true, source);
        } else {
            playHullImpact(loss);
        }
        return true;
    }

    private void playHullImpact(float loss) {
        boolean heavy = loss > HEAVY_HIT_THRESHOLD;
        // A heavy blow can break through the normal hit sound cooldown, never the reverse.
        if (isSilent() || (tickCount - lastHurtSound < HURT_SOUND_INTERVAL && (!heavy || lastHurtWasHeavy))) return;
        lastHurtSound = tickCount;
        lastHurtWasHeavy = heavy;
        var sound = heavy ? ModSoundEvents.MAKO_HEAVY_HIT : ModSoundEvents.MAKO_HURT;
        level().playSound(null, getX(), getY(0.6), getZ(), sound.get(),
                SoundSource.NEUTRAL, .92F, isInWater() ? .86F : 1F);
    }

    void healHull(int amount) { entityData.set(HP, Math.min(MAX_HP, hp() + amount)); }

    public boolean emergency() { return hp() > 0 && hp() < START_HP; }

    void recoverHull() { finish(false, null); }

    private void finish(boolean wrecked, DamageSource cause) {
        if (!(level() instanceof ServerLevel server) || settled || isRemoved()) return;
        settled = true;
        Player driver = pilot();
        arms.stop(this);
        drive.clear();
        stopTurbine();
        bay.stopRepair();
        bay.recover(false);
        for (ServerPlayer viewer : server.players()) {
            if (viewer.containerMenu instanceof MakoMenu menu && menu.owns(this)) viewer.closeContainer();
        }
        ejectPassengers();
        if (wrecked) MakoBlast.enqueue(this, driver, cause);
        else dropAndRemove(false);
    }

    void dropAndRemove(boolean wrecked) {
        spawnAtLocation(ChassisItem.pack(this, wrecked));
        bay.eject(this, wrecked);
        discard();
    }

    void unpack(CompoundTag tag) {
        entityData.set(HP, ChassisItem.hp(tag));
        bay.readMeters(tag);
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("HP", hp());
        bay.save(tag, this);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(HP, ChassisItem.hp(tag));
        setSearchlights(false);
        bay.load(tag, this);
        drive.clear();
        sync();
    }
}
