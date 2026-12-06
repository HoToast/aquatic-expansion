package aquaticexpansion.mixin;

import aquaticexpansion.recipe.OrderedShapedRecipe;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Optional;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CraftingMenu.class)
abstract class CraftingMenuMixin {
    @ModifyExpressionValue(method = "slotChangedCraftingGrid", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/crafting/RecipeManager;getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/crafting/RecipeHolder;)Ljava/util/Optional;"))
    private static Optional<RecipeHolder<CraftingRecipe>> aquaticExpansion$checkGridSize(
            Optional<RecipeHolder<CraftingRecipe>> match, @Local(argsOnly = true) CraftingContainer grid) {
        // Recipe inputs in 1.21.1 omit empty rows and columns, while the menu still knows the full grid.
        return match.filter(entry -> !(entry.value() instanceof OrderedShapedRecipe recipe)
                || recipe.canCraftInDimensions(grid.getWidth(), grid.getHeight()));
    }
}
