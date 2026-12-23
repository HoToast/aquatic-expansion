package aquaticexpansion.industry;

import aquaticexpansion.registry.ModItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;

/** Contents and server-side transfers for portable tanks. Quantities are always whole FU or OU. */
public enum Supply {
    FUEL(10_000, 0xffad32, "fuel"),
    OXYGEN(12_000, 0x44d5eb, "oxygen");

    private static final String TANK_KEY = "AquaticSupply";
    private static final String OIL_KEY = "AquaticKerosene";
    public final int capacity;
    public final int color;
    public final String label;

    Supply(int capacity, int color, String label) {
        this.capacity = capacity;
        this.color = color;
        this.label = "gui.aquatic_expansion." + label;
    }

    public ItemStack createFullTank() {
        ItemStack stack = tankItem().getDefaultInstance();
        write(stack, TANK_KEY, capacity);
        return stack;
    }

    public boolean accepts(ItemStack stack) {
        return stack.getCount() == 1 && stack.is(tankItem());
    }

    private Item tankItem() {
        return this == FUEL ? ModItems.FUEL_TANK.get() : ModItems.OXYGEN_TANK.get();
    }

    public int amount(ItemStack stack) {
        return accepts(stack) ? read(stack, TANK_KEY, capacity) : 0;
    }

    public boolean full(ItemStack stack) {
        return amount(stack) == capacity;
    }

    public boolean has(ItemStack stack, int units) {
        return units >= 0 && accepts(stack) && amount(stack) >= units;
    }

    /** Returns the exact quantity accepted. */
    public int fill(ServerLevel level, ItemStack stack, int offered) {
        if (offered <= 0 || !accepts(stack) || !level.getServer().isSameThread()) return 0;
        int current = amount(stack);
        int transferred = Math.min(capacity - current, offered);
        if (transferred > 0) write(stack, TANK_KEY, current + transferred);
        return transferred;
    }

    /** All or nothing. A failed request never drains a partial amount. */
    public boolean consume(ServerLevel level, ItemStack stack, int units) {
        if (units <= 0 || !level.getServer().isSameThread() || !has(stack, units)) return false;
        write(stack, TANK_KEY, amount(stack) - units);
        return true;
    }

    static int recoveredOil(ItemStack stack) {
        return stack.is(ModItems.OIL_REFINERY.get()) && stack.getCount() == 1
                ? read(stack, OIL_KEY, MachineEntity.CAPACITY) : 0;
    }

    static void storeOil(ItemStack drop, int oil) {
        if (oil > 0) write(drop, OIL_KEY, Math.min(oil, MachineEntity.CAPACITY));
    }

    private static int read(ItemStack stack, String key, int limit) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : Mth.clamp(data.copyTag().getInt(key), 0, limit);
    }

    private static void write(ItemStack stack, String key, int amount) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            if (amount == 0) tag.remove(key);
            else tag.putInt(key, amount);
        });
    }
}
