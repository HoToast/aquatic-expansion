package aquaticexpansion.industry;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;

public final class CombustibleIceItem extends Item {
    public CombustibleIceItem() {
        super(new Properties());
    }

    @Override
    public int getBurnTime(ItemStack stack, RecipeType<?> type) {
        // Blasting and smoking halve the base duration in their own block entities.
        return type == null || type == RecipeType.SMELTING || type == RecipeType.BLASTING
                || type == RecipeType.SMOKING ? 6400 : 0;
    }
}
