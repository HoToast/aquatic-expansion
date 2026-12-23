package aquaticexpansion.industry;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/** Sided capability backed by the same inventory as the menu and vanilla hoppers. */
final class MachinePort implements IItemHandler {
    private final MachineEntity machine;
    private final Direction face;
    private final int[] slots;

    MachinePort(MachineEntity machine, Direction face) {
        this.machine = machine;
        this.face = face;
        this.slots = machine.getSlotsForFace(face);
    }

    private boolean available(int slot) {
        return slot >= 0 && slot < slots.length && !machine.isRemoved()
                && machine.getLevel() instanceof ServerLevel server && server.getServer().isSameThread();
    }

    @Override
    public int getSlots() { return slots.length; }

    @Override
    public int getSlotLimit(int slot) { return face == Direction.UP ? 64 : 1; }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return available(slot) ? machine.getItem(slots[slot]).copy() : ItemStack.EMPTY;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return available(slot) && machine.canPlaceItemThroughFace(slots[slot], stack, face);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (!isItemValid(slot, stack)) return stack;
        ItemStack stored = machine.getItem(slots[slot]);
        if (!stored.isEmpty() && !ItemStack.isSameItemSameComponents(stored, stack)) return stack;
        int space = Math.min(getSlotLimit(slot), stack.getMaxStackSize()) - stored.getCount();
        int moved = Math.min(space, stack.getCount());
        if (moved <= 0) return stack;
        if (!simulate) machine.setItem(slots[slot], stack.copyWithCount(stored.getCount() + moved));
        return stack.copyWithCount(stack.getCount() - moved);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (!available(slot) || amount <= 0) return ItemStack.EMPTY;
        int index = slots[slot];
        ItemStack stored = machine.getItem(index);
        if (!machine.canTakeItemThroughFace(index, stored, face)) return ItemStack.EMPTY;
        return simulate ? stored.copy() : machine.removeItem(index, 1);
    }
}
