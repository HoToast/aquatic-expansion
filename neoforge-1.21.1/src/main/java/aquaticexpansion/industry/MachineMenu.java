package aquaticexpansion.industry;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModBlockEntities;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class MachineMenu extends AbstractContainerMenu {
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, AquaticExpansion.MOD_ID);
    public static final Supplier<MenuType<MachineMenu>> REFINERY = registerType("oil_refinery", true);
    public static final Supplier<MenuType<MachineMenu>> COMPRESSOR = registerType("air_compressor", false);
    static final int DATA_COUNT = 4;
    public static Consumer<MachineEntity> clientSound = machine -> {};

    public final boolean refinery;
    private final Container machine;
    private final ContainerData data;

    private static Supplier<MenuType<MachineMenu>> registerType(String name, boolean refinery) {
        return MENUS.register(name, () -> new MenuType<>((id, inventory) ->
                new MachineMenu(id, inventory, refinery, new SimpleContainer(refinery ? 2 : 3),
                        new SimpleContainerData(DATA_COUNT)), FeatureFlags.DEFAULT_FLAGS));
    }

    public static void register(IEventBus bus) {
        MENUS.register(bus);
        bus.addListener(MachineMenu::capabilities);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.SUPPLY_MACHINE.get(),
                (machine, side) -> side == null || machine.getSlotsForFace(side).length == 0
                        ? null : new MachinePort(machine, side));
    }

    MachineMenu(int id, Inventory inventory, boolean refinery, Container machine, ContainerData data) {
        super((refinery ? REFINERY : COMPRESSOR).get(), id);
        this.machine = machine;
        this.refinery = refinery;
        this.data = data;
        checkContainerSize(machine, refinery ? 2 : 3);
        checkContainerDataCount(data, DATA_COUNT);
        addDataSlots(data);
        for (int i = 0; i < machine.getContainerSize(); i++) {
            final int index = i;
            int x = refinery ? (i == 0 ? 19 : 128) : 26 + i * 52;
            addSlot(new Slot(machine, i, x, 45) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return MachineEntity.accepts(refinery, index, stack);
                }

                @Override
                public int getMaxStackSize() {
                    return refinery && index == 0 ? 64 : 1;
                }
            });
        }
        for (int i = 0; i < 27; i++) addSlot(new Slot(inventory, 9 + i, 8 + i % 9 * 18, 101 + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inventory, i, 8 + i * 18, 159));
    }

    public int oil() { return data.get(0); }
    public int progress() { return data.get(1); }
    public boolean powered() { return data.get(2) != 0; }
    public boolean intake() { return data.get(3) != 0; }

    @Override
    public boolean stillValid(Player player) { return machine.stillValid(player); }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size() || !stillValid(player)) return ItemStack.EMPTY;
        Slot slot = getSlot(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack original = slot.getItem();
        ItemStack result = original.copy();
        int count = machine.getContainerSize();
        if (index < count) {
            if (!moveItemStackTo(original, count, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(original, 0, count, false)) {
            if (index < count + 27) {
                if (!moveItemStackTo(original, count + 27, slots.size(), false)) return ItemStack.EMPTY;
            } else if (!moveItemStackTo(original, count, count + 27, false)) return ItemStack.EMPTY;
        }
        if (original.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, original);
        return result;
    }
}
