package aquaticexpansion.industry;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public final class TankItem extends Item {
    private final Supply supply;

    public TankItem(Supply supply) {
        super(new Properties().stacksTo(1));
        this.supply = supply;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return 13 * supply.amount(stack) / supply.capacity;
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return supply.color;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(supply.label, supply.amount(stack), supply.capacity));
    }
}
