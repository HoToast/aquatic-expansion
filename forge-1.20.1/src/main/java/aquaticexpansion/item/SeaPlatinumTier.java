package aquaticexpansion.item;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.TierSortingRegistry;

public final class SeaPlatinumTier implements Tier {
    // Satisfy diamond harvest tags without satisfying netherite harvest tags.
    public static final Tier INSTANCE = TierSortingRegistry.registerTier(new SeaPlatinumTier(),
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "sea_platinum"),
            List.of(Tiers.DIAMOND), List.of(Tiers.NETHERITE));

    private SeaPlatinumTier() {
    }

    @Override
    public int getUses() {
        return 1327;
    }

    @Override
    public float getSpeed() {
        return 9.0F;
    }

    @Override
    public float getAttackDamageBonus() {
        return 4.0F;
    }

    @Override
    public int getLevel() {
        return Tiers.DIAMOND.getLevel();
    }

    @Override
    public int getEnchantmentValue() {
        return 12;
    }

    @Override
    public Ingredient getRepairIngredient() {
        return Ingredient.of(ModItems.SEA_PLATINUM_INGOT.get());
    }
}
