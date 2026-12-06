package aquaticexpansion.recipe;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import com.google.gson.JsonObject;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class OrderedShapedRecipe extends ShapedRecipe {
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, AquaticExpansion.MOD_ID);
    private static final RegistryObject<RecipeSerializer<?>> SERIALIZER =
            SERIALIZERS.register("crafting_shaped_ordered", () -> new Serializer(false));
    private static final RegistryObject<RecipeSerializer<?>> RIFLE_UPGRADE =
            SERIALIZERS.register("rifle_upgrade", () -> new Serializer(true));
    private final boolean rifleUpgrade;

    private OrderedShapedRecipe(ShapedRecipe recipe, boolean rifleUpgrade) {
        super(recipe.getId(), recipe.getGroup(), recipe.category(), recipe.getWidth(), recipe.getHeight(),
                recipe.getIngredients(), recipe.getResultItem(RegistryAccess.EMPTY), recipe.showNotification());
        this.rifleUpgrade = rifleUpgrade;
    }

    public static void register(IEventBus bus) {
        SERIALIZERS.register(bus);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return rifleUpgrade ? RIFLE_UPGRADE.get() : SERIALIZER.get();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return rifleUpgrade ? width == 3 && height == 3 : width == getWidth() && height == getHeight();
    }

    @Override
    public boolean matches(CraftingContainer grid, Level level) {
        if (!canCraftInDimensions(grid.getWidth(), grid.getHeight())) {
            return false;
        }
        if (rifleUpgrade) {
            for (int row = 0; row < grid.getHeight(); row++) {
                for (int col = 0; col <= grid.getWidth() - getWidth(); col++) {
                    if (matchesUpgradeAt(grid, row * grid.getWidth() + col)) return true;
                }
            }
            return false;
        }
        // Match each slot in order, including the empty slots.
        var ingredients = getIngredients();
        for (int slot = 0; slot < ingredients.size(); slot++) {
            if (!ingredients.get(slot).test(grid.getItem(slot))) {
                return false;
            }
        }
        return true;
    }

    private boolean matchesUpgradeAt(CraftingContainer grid, int firstSlot) {
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
            int ingredient = slot - firstSlot;
            if (ingredient >= 0 && ingredient < getWidth()) {
                if (!getIngredients().get(ingredient).test(grid.getItem(slot))) return false;
            } else if (!grid.getItem(slot).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack assemble(CraftingContainer grid, RegistryAccess registries) {
        ItemStack result = super.assemble(grid, registries);
        if (rifleUpgrade) {
            for (int slot = 0; slot < grid.getContainerSize(); slot++) {
                ItemStack input = grid.getItem(slot);
                if (input.is(ModItems.FLINTLOCK_RIFLE.get()) && input.hasTag()) {
                    result.setTag(input.getTag().copy());
                    break;
                }
            }
        }
        return result;
    }

    private static final class Serializer extends ShapedRecipe.Serializer {
        private final boolean rifleUpgrade;

        private Serializer(boolean rifleUpgrade) {
            this.rifleUpgrade = rifleUpgrade;
        }

        @Override
        public ShapedRecipe fromJson(ResourceLocation id, JsonObject json) {
            return new OrderedShapedRecipe(super.fromJson(id, json), rifleUpgrade);
        }

        @Override
        public ShapedRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
            return new OrderedShapedRecipe(super.fromNetwork(id, buffer), rifleUpgrade);
        }
    }
}
