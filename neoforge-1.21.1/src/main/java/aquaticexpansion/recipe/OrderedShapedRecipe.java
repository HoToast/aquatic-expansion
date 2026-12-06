package aquaticexpansion.recipe;

import net.minecraft.core.registries.Registries;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import net.minecraft.world.item.ItemStack;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class OrderedShapedRecipe extends ShapedRecipe {
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, AquaticExpansion.MOD_ID);
    private static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<?>> SERIALIZER =
            SERIALIZERS.register("crafting_shaped_ordered", () -> new Serializer(false));
    private static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<?>> RIFLE_UPGRADE =
            SERIALIZERS.register("rifle_upgrade", () -> new Serializer(true));
    private final boolean rifleUpgrade;

    private OrderedShapedRecipe(ShapedRecipe recipe, boolean rifleUpgrade) {
        super(recipe.getGroup(), recipe.category(), recipe.pattern,
                recipe.getResultItem(RegistryAccess.EMPTY), recipe.showNotification());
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
    public boolean matches(CraftingInput grid, Level level) {
        if (grid.width() != getWidth() || grid.height() != getHeight()) {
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

    @Override
    public ItemStack assemble(CraftingInput grid, net.minecraft.core.HolderLookup.Provider registries) {
        ItemStack result = super.assemble(grid, registries);
        if (rifleUpgrade) {
            for (var stack : grid.items()) {
                if (stack.is(ModItems.FLINTLOCK_RIFLE.get())) {
                    result.applyComponents(stack.getComponentsPatch());
                    break;
                }
            }
        }
        return result;
    }

    private static final class Serializer implements RecipeSerializer<OrderedShapedRecipe> {
        private final boolean rifleUpgrade;

        private Serializer(boolean rifleUpgrade) {
            this.rifleUpgrade = rifleUpgrade;
        }

        @Override
        public MapCodec<OrderedShapedRecipe> codec() {
            return ShapedRecipe.Serializer.CODEC.xmap(recipe -> new OrderedShapedRecipe(recipe, rifleUpgrade), recipe -> recipe);
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, OrderedShapedRecipe> streamCodec() {
            return ShapedRecipe.Serializer.STREAM_CODEC.map(recipe -> new OrderedShapedRecipe(recipe, rifleUpgrade), recipe -> recipe);
        }
    }
}
