package aquaticexpansion.industry;

import aquaticexpansion.registry.ModBlockEntities;
import aquaticexpansion.registry.ModBlocks;
import aquaticexpansion.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

public final class MachineEntity extends BlockEntity implements WorldlyContainer, MenuProvider {
    public static final int CAPACITY = 30_000;
    public static final int PROCESS_TICKS = 100;
    public static final int RATE = 20;
    private static final int[] NONE = {}, FEED = {0}, FUEL = {1}, AIR = {0, 1, 2};
    public final boolean refinery;
    private final NonNullList<ItemStack> items;
    private int oil;
    private int progress;
    // Each allowed input has a unique yield, also used to identify an interrupted batch.
    private int batch;
    private int lastSignal;

    public MachineEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SUPPLY_MACHINE.get(), pos, state);
        refinery = state.is(ModBlocks.OIL_REFINERY.get());
        items = NonNullList.withSize(refinery ? 2 : 3, ItemStack.EMPTY);
    }

    public static int yieldOf(ItemStack stack) {
        if (stack.is(Items.CHARCOAL)) return 100;
        if (stack.is(Items.COAL)) return 250;
        if (stack.is(ModItems.COMBUSTIBLE_ICE.get())) return 2500;
        return 0;
    }

    public static boolean accepts(boolean refinery, int slot, ItemStack stack) {
        if (!refinery) return slot >= 0 && slot < 3 && Supply.OXYGEN.accepts(stack);
        return slot == 0 ? yieldOf(stack) > 0 : slot == 1 && Supply.FUEL.accepts(stack);
    }

    public int oil() { return oil; }
    public int progress() { return progress; }

    void restoreOil(int amount) {
        if (refinery) {
            oil = Mth.clamp(amount, 0, CAPACITY);
            setChanged();
        }
    }

    private boolean powered() {
        return level != null && level.hasNeighborSignal(worldPosition);
    }

    private boolean intake() {
        return level != null && level.getBlockState(worldPosition.above()).isAir();
    }

    private void checkBatch() {
        if (progress > 0 && yieldOf(items.get(0)) != batch) {
            progress = 0;
            batch = 0;
        }
    }

    private boolean refine() {
        ItemStack input = items.get(0);
        int output = yieldOf(input);
        if (output == 0 || output > CAPACITY - oil) return false;
        batch = output;
        if (++progress == PROCESS_TICKS) {
            input.shrink(1);
            oil += output;
            progress = batch = 0;
        }
        return true;
    }

    void work(ServerLevel server) {
        if (isRemoved() || level != server) return;
        boolean active = false;
        if (!isEmpty() && powered()) {
            if (refinery) {
                checkBatch();
                active = refine();
                int moved = Supply.FUEL.fill(server, items.get(1), Math.min(oil, RATE));
                oil -= moved;
                active |= moved > 0;
            } else if (intake()) {
                for (ItemStack tank : items) active |= Supply.OXYGEN.fill(server, tank, RATE) > 0;
            }
        }
        if (active) setChanged();
        BlockState state = getBlockState();
        if (state.getValue(BlockStateProperties.LIT) != active) {
            server.setBlock(worldPosition, state.setValue(BlockStateProperties.LIT, active), Block.UPDATE_CLIENTS);
        }
    }

    public int signal() {
        int total = oil;
        if (!refinery) for (ItemStack stack : items) total += Supply.OXYGEN.amount(stack);
        int max = refinery ? CAPACITY : 3 * Supply.OXYGEN.capacity;
        return total == 0 ? 0 : 1 + 14 * total / max;
    }

    @Override
    public void setChanged() {
        checkBatch();
        if (level instanceof ServerLevel server && !isRemoved()) {
            server.blockEntityChanged(worldPosition);
            int signal = signal();
            if (signal != lastSignal) {
                lastSignal = signal;
                server.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
            }
        }
    }

    // Only the server writes these values. The client uses a separate SimpleContainerData.
    private final ContainerData data = new ContainerData() {
        public int get(int index) {
            return switch (index) {
                case 0 -> oil;
                case 1 -> progress;
                case 2 -> powered() ? 1 : 0;
                case 3 -> !refinery && intake() ? 1 : 0;
                default -> 0;
            };
        }
        public void set(int index, int value) {}
        public int getCount() { return MachineMenu.DATA_COUNT; }
    };

    @Override
    public Component getDisplayName() { return getBlockState().getBlock().getName(); }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new MachineMenu(id, inventory, refinery, this, data);
    }

    @Override
    public boolean stillValid(Player player) {
        return !isRemoved() && level == player.level() && Container.stillValidBlockEntity(this, player);
    }

    @Override
    public int getContainerSize() { return items.size(); }

    @Override
    public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }

    @Override
    public ItemStack getItem(int slot) { return items.get(slot); }

    @Override
    public ItemStack removeItem(int slot, int count) {
        ItemStack taken = ContainerHelper.removeItem(items, slot, count);
        if (!taken.isEmpty()) setChanged();
        return taken;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        ItemStack taken = ContainerHelper.takeItem(items, slot);
        checkBatch();
        return taken;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (!stack.isEmpty() && !canPlaceItem(slot, stack)) return;
        items.set(slot, stack);
        setChanged();
    }

    @Override
    public void clearContent() {
        items.clear();
        setChanged();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return accepts(refinery, slot, stack);
    }

    @Override
    public int[] getSlotsForFace(Direction face) {
        if (face == Direction.UP) return refinery ? FEED : NONE;
        return refinery ? FUEL : AIR;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction face) {
        if (face == null || face == Direction.DOWN || !canPlaceItem(slot, stack)) return false;
        return face == Direction.UP ? refinery && slot == 0 : !refinery || slot == 1;
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction face) {
        return face == Direction.DOWN && (refinery ? slot == 1 && Supply.FUEL.full(stack) : Supply.OXYGEN.full(stack));
    }

    private final java.util.EnumMap<Direction, LazyOptional<IItemHandler>> ports = new java.util.EnumMap<>(Direction.class);

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction face) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            if (isRemoved() || face == null || (!refinery && face == Direction.UP)) return LazyOptional.empty();
            return ports.computeIfAbsent(face, side -> LazyOptional.of(() -> new MachinePort(this, side))).cast();
        }
        return super.getCapability(cap, face);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        ports.values().forEach(LazyOptional::invalidate);
        ports.clear();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ContainerHelper.saveAllItems(tag, items);
        if (refinery) {
            tag.putInt("Kerosene", oil);
            tag.putInt("Progress", progress);
            tag.putInt("Batch", batch);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        items.clear();
        ContainerHelper.loadAllItems(tag, items);
        if (refinery) {
            oil = Mth.clamp(tag.getInt("Kerosene"), 0, CAPACITY);
            progress = Mth.clamp(tag.getInt("Progress"), 0, PROCESS_TICKS - 1);
            batch = tag.getInt("Batch");
            if (batch <= 0) progress = 0;
            checkBatch();
        }
        lastSignal = signal();
    }
}
