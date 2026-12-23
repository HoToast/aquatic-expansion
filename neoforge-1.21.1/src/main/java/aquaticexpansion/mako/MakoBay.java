package aquaticexpansion.mako;

import aquaticexpansion.industry.Supply;
import aquaticexpansion.mako.MakoModule.Mount;
import aquaticexpansion.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Slot order is persistent. The old single magazine remains at index 7; only append new slots. */
public final class MakoBay extends SimpleContainer {
    public static final int FUEL = 0, OXYGEN = 1, MATERIAL = 2, LEFT = 3, RIGHT = 4,
            THRUSTER = 5, ARMOR = 6, AMMO = 7, AMMO_SLOTS = 4, SIZE = AMMO + AMMO_SLOTS;
    public static final int DURATION = 100;
    private final long[] nextUse = new long[2];
    private final int[] rotation = new int[2];

    long ready(Mount side) { return nextUse[side.ordinal()]; }
    void ready(Mount side, long time) { nextUse[side.ordinal()] = time; }
    boolean advanceDrill(Mount side) {
        int i = side.ordinal();
        rotation[i] = (rotation[i] + 1) % 5;
        return rotation[i] == 0;
    }

    boolean spend(MakoEntity m) {
        if (!(m.level() instanceof ServerLevel level) || !Supply.FUEL.consume(level, getItem(FUEL), 1)) return false;
        setChanged();
        return true;
    }

    private int walkTicks, liftTicks, airTicks;
    private int repair, batch, recovery;
    private boolean rebuilding;

    MakoBay() { super(SIZE); }

    public ItemStack arm(Mount mount) {
        return switch (mount) {
            case LEFT -> getItem(LEFT);
            case RIGHT -> getItem(RIGHT);
            default -> ItemStack.EMPTY;
        };
    }

    public static boolean isAmmo(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ModItems.STEEL_HARPOON.get());
    }

    public int ammoCount() {
        int total = 0;
        for (int i = AMMO; i < SIZE; i++) if (isAmmo(getItem(i))) total += getItem(i).getCount();
        return total;
    }

    public int findAmmo(java.util.function.Predicate<ItemStack> filter) {
        for (int i = AMMO; i < SIZE; i++) {
            ItemStack stack = getItem(i);
            if (isAmmo(stack) && filter.test(stack)) return i;
        }
        return -1;
    }

    /** Recheck the selected round on the server thread before taking a complete quantity. */
    public ItemStack consumeAmmo(MakoEntity owner, int slot, ItemStack expected, int amount) {
        if (owner.bay() != this || !(owner.level() instanceof ServerLevel level)
                || !level.getServer().isSameThread() || !owner.isAlive()
                || slot < AMMO || slot >= SIZE || amount <= 0) return ItemStack.EMPTY;
        ItemStack current = getItem(slot);
        if (!isAmmo(current) || current.getCount() < amount
                || !ItemStack.isSameItemSameComponents(current, expected)) return ItemStack.EMPTY;
        return removeItem(slot, amount);
    }

    public static int yieldOf(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        if (stack.is(Items.IRON_INGOT)) return 4;
        if (stack.is(ModItems.SEA_PLATINUM_INGOT.get())) return 12;
        return 0;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return switch (slot) {
            case FUEL -> Supply.FUEL.accepts(stack);
            case OXYGEN -> Supply.OXYGEN.accepts(stack);
            case MATERIAL -> yieldOf(stack) != 0;
            case LEFT -> MakoArmItem.installed(Mount.LEFT, stack) != null;
            case RIGHT -> MakoArmItem.installed(Mount.RIGHT, stack) != null;
            case THRUSTER -> stack.getItem() instanceof MakoModule.Thruster jet && jet.accepts(Mount.THRUSTER, stack);
            case ARMOR -> stack.getItem() instanceof MakoModule.Armor plate
                    && (plate.accepts(Mount.ARMOR, stack) || plate.accepts(Mount.FIRE_ARMOR, stack));
            default -> slot >= AMMO && slot < SIZE && isAmmo(stack);
        };
    }

    @Override
    public void setChanged() {
        if (rebuilding && batch != yieldOf(getItem(MATERIAL))) stopRepair();
        super.setChanged();
    }

    int fuel() { return Supply.FUEL.amount(getItem(FUEL)); }
    int oxygen() { return Supply.OXYGEN.amount(getItem(OXYGEN)); }
    public int repairTicks() { return repair; }
    public boolean repairing() { return rebuilding; }
    public int recoveryTicks() { return recovery; }

    // Reserve the entire due payment before moving, including both axes on a shared fifth tick.
    boolean canWalk() { return fuel() > 0; }
    boolean canLift(boolean walking) {
        return fuel() >= (liftTicks == 4 ? 2 : 1) + (walking && walkTicks == 4 ? 1 : 0);
    }

    MakoModule.Thruster turbine(MakoEntity m) {
        var stack = getItem(THRUSTER);
        return !stack.isEmpty() && stack.getItem() instanceof MakoModule.Thruster jet
                && jet.accepts(Mount.THRUSTER, stack) && jet.available(m) ? jet : null;
    }

    boolean canDrive(int fifths) { return fuel() * 5 - walkTicks >= fifths; }

    boolean pay(ServerLevel level, int units) {
        if (units <= 0 || !Supply.FUEL.consume(level, getItem(FUEL), units)) return false;
        setChanged();
        return true;
    }

    void drive(ServerLevel level, boolean walking, boolean lifting) {
        drive(level, walking ? 1 : 0, lifting);
    }

    // Keep fractional movement costs across mode changes, including boosts. The NBT key stays Walk.
    void drive(ServerLevel level, int fifths, boolean lifting) {
        walkTicks += fifths;
        int units = walkTicks / 5;
        walkTicks %= 5;
        if (lifting && ++liftTicks == 5) { liftTicks = 0; units += 2; }
        if (units > 0) pay(level, units);
    }

    boolean breathe(ServerLevel level) {
        if (oxygen() <= 0) return false;
        if (++airTicks == 2) {
            airTicks = 0;
            if (!Supply.OXYGEN.consume(level, getItem(OXYGEN), 1)) return false;
            setChanged();
        }
        return true;
    }

    boolean startRepair(float hp) {
        if (rebuilding || hp >= MakoEntity.MAX_HP) return false;
        batch = yieldOf(getItem(MATERIAL));
        rebuilding = batch != 0;
        return rebuilding;
    }

    void stopRepair() {
        rebuilding = false;
        repair = batch = 0;
    }

    boolean recover(boolean start) {
        if (start == (recovery > 0)) return false;
        recovery = start ? DURATION : 0;
        return true;
    }

    /** Called once per server tick. Inventory mutations are only committed at the end of a batch. */
    void tick(MakoEntity chassis) {
        if (rebuilding) {
            if (batch == 0 || batch != yieldOf(getItem(MATERIAL)) || chassis.hp() >= MakoEntity.MAX_HP) {
                stopRepair();
            } else if (++repair >= DURATION) {
                repair = 0;
                chassis.healHull(batch);
                removeItem(MATERIAL, 1);
                if (chassis.hp() >= MakoEntity.MAX_HP || getItem(MATERIAL).isEmpty()) stopRepair();
            }
        }
        if (recovery > 0 && --recovery == 0) chassis.recoverHull();
    }

    void eject(MakoEntity chassis, boolean wrecked) {
        for (int i = 0; i < SIZE; i++) {
            ItemStack stack = removeItemNoUpdate(i);
            boolean component = i >= LEFT && i <= ARMOR;
            if (!stack.isEmpty() && (!wrecked || !component || chassis.level().random.nextBoolean())) {
                chassis.spawnAtLocation(stack);
            }
        }
    }

    void writeMeters(CompoundTag tag) {
        for (int i = 0; i < 2; i++) {
            tag.putLong("ArmReady" + i, nextUse[i]);
            tag.putInt("DrillTicks" + i, rotation[i]);
        }
        tag.putInt("Walk", walkTicks);
        tag.putInt("Lift", liftTicks);
        tag.putInt("AirTicks", airTicks);
    }

    void readMeters(CompoundTag tag) {
        for (int i = 0; i < 2; i++) {
            nextUse[i] = tag.getLong("ArmReady" + i);
            rotation[i] = Math.floorMod(tag.getInt("DrillTicks" + i), 5);
        }
        walkTicks = Math.floorMod(tag.getInt("Walk"), 5);
        liftTicks = Math.floorMod(tag.getInt("Lift"), 5);
        airTicks = tag.getInt("AirTicks") & 1;
    }

    void save(CompoundTag tag, MakoEntity owner) {
        var contents = net.minecraft.core.NonNullList.withSize(SIZE, ItemStack.EMPTY);
        for (int i = 0; i < SIZE; i++) contents.set(i, getItem(i));
        ContainerHelper.saveAllItems(tag, contents, owner.registryAccess());
        writeMeters(tag);
        tag.putInt("Batch", batch);
        tag.putInt("Rebuild", repair);
        tag.putInt("Recovery", recovery);
    }

    void load(CompoundTag tag, MakoEntity owner) {
        stopRepair();
        var contents = net.minecraft.core.NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, contents, owner.registryAccess());
        readMeters(tag);
        MakoArmItem.resetTransient(contents.get(LEFT));
        MakoArmItem.resetTransient(contents.get(RIGHT));
        for (int i = 0; i < SIZE; i++) setItem(i, contents.get(i));
        batch = tag.getInt("Batch");
        rebuilding = batch != 0 && batch == yieldOf(getItem(MATERIAL));
        repair = rebuilding ? net.minecraft.util.Mth.clamp(tag.getInt("Rebuild"), 0, DURATION - 1) : 0;
        recovery = net.minecraft.util.Mth.clamp(tag.getInt("Recovery"), 0, DURATION);
    }
}
