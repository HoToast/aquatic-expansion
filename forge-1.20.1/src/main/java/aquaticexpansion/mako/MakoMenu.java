package aquaticexpansion.mako;

import aquaticexpansion.AquaticExpansion;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;

public final class MakoMenu extends AbstractContainerMenu {
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, AquaticExpansion.MOD_ID);
    public static final Supplier<MenuType<MakoMenu>> TYPE = MENUS.register("mako_01",
            () -> new MenuType<>((id, inv) -> new MakoMenu(id, inv, null), FeatureFlags.DEFAULT_FLAGS));
    public static final int START = 0, PAUSE = 1, RECOVER = 2, CANCEL = 3;
    private static final int[][] SLOTS = {{110, 43}, {110, 65}, {110, 87}, {11, 44}, {82, 44},
            {11, 77}, {82, 77}, {15, 106}, {36, 106}, {57, 106}, {78, 106}};
    private final MakoEntity chassis;
    private final ContainerData data;
    private final Container bay;

    public static void register(IEventBus bus) {
        MENUS.register(bus);
        DriveInput.register(bus);
    }

    MakoMenu(int id, Inventory inventory, MakoEntity chassis) {
        super(TYPE.get(), id);
        this.chassis = chassis;
        bay = chassis == null ? new MakoBay() : chassis.bay();
        data = chassis == null ? new SimpleContainerData(6) : new ContainerData() {
            public int get(int key) {
                return switch (key) {
                    case 0 -> chassis.getId() & 65535;
                    case 1 -> chassis.getId() >>> 16;
                    case 2 -> Math.round(chassis.hp() * 100);
                    case 3 -> chassis.bay().repairTicks();
                    case 4 -> chassis.bay().repairing() ? 1 : 0;
                    case 5 -> chassis.bay().recoveryTicks();
                    default -> 0;
                };
            }
            public void set(int key, int value) {}
            public int getCount() { return 6; }
        };
        addDataSlots(data);
        for (int i = 0; i < MakoBay.SIZE; i++) {
            int index = i;
            addSlot(new Slot(bay, i, SLOTS[i][0], SLOTS[i][1]) {
                @Override public boolean mayPlace(ItemStack stack) { return bay.canPlaceItem(index, stack); }
                @Override public int getMaxStackSize(ItemStack stack) {
                    return index >= MakoBay.LEFT && index <= MakoBay.ARMOR ? 1 : super.getMaxStackSize(stack);
                }
                @Override public boolean mayPickup(Player p) { return stillValid(p); }
            });
        }
        for (int i = 0; i < 27; i++) addSlot(new Slot(inventory, i + 9, 44 + i % 9 * 18, 140 + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inventory, i, 44 + i * 18, 198));
    }

    public int entityId() { return (data.get(0) & 65535) | (data.get(1) << 16); }
    public float hp() { return data.get(2) / 100F; }
    public int progress() { return data.get(3); }
    public boolean repairing() { return data.get(4) != 0; }
    public int remaining() { return data.get(5); }
    boolean owns(MakoEntity vehicle) { return chassis == vehicle; }

    @Override public boolean stillValid(Player p) {
        return chassis == null ? p.level().isClientSide : chassis.canManage(p);
    }

    @Override public void clicked(int slot, int button, ClickType type, Player p) {
        if (stillValid(p)) super.clicked(slot, button, type, p);
    }

    @Override public boolean clickMenuButton(Player p, int action) {
        if (chassis == null || !stillValid(p) || p.containerMenu != this) return false;
        MakoBay inventory = chassis.bay();
        return switch (action) {
            case START -> inventory.startRepair(chassis.hp());
            case PAUSE -> {
                if (!inventory.repairing()) yield false;
                inventory.stopRepair();
                yield true;
            }
            case RECOVER, CANCEL -> inventory.recover(action == RECOVER);
            default -> false;
        };
    }

    private boolean moveFromPlayer(ItemStack stack) {
        // Vanilla merges into occupied stacks without checking mayPlace. Old ammo is removal-only.
        for (int i = 0; i < MakoBay.SIZE; i++) {
            if (!getSlot(i).mayPlace(stack)) continue;
            if (i >= MakoBay.AMMO) return moveItemStackTo(stack, MakoBay.AMMO, MakoBay.SIZE, false);
            if (moveItemStackTo(stack, i, i + 1, false)) return true;
        }
        return false;
    }

    @Override public ItemStack quickMoveStack(Player p, int index) {
        if (!stillValid(p) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(p)) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), original = stack.copy();
        boolean moved = index < MakoBay.SIZE ? moveItemStackTo(stack, MakoBay.SIZE, slots.size(), true)
                : moveFromPlayer(stack);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(p, stack);
        return original;
    }
}
