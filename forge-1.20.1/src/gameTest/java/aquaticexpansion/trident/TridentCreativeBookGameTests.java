package aquaticexpansion.trident;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEnchantments;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TridentCreativeBookGameTests {
    @GameTest(template = "sea_platinum_test")
    public static void creativeTabsListAllFiveBooksInOrderAndTheyEnchantTridents(GameTestHelper test) {
        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, test.getLevel().registryAccess());
        var wave = ModEnchantments.WAVEBREAKER.get();
        var spirit = ModEnchantments.SPIRIT_CONJURATION.get();
        var expected = List.of(Map.of(wave, 1), Map.of(wave, 2), Map.of(spirit, 1), Map.of(spirit, 2), Map.of(spirit, 3));
        var ingredients = BuiltInRegistries.CREATIVE_MODE_TAB.get(CreativeModeTabs.INGREDIENTS);
        var displayed = ingredients.getDisplayItems().stream().filter(TridentCreativeBookGameTests::isTridentBook).toList();
        var searchable = CreativeModeTabs.searchTab().getDisplayItems().stream()
                .filter(TridentCreativeBookGameTests::isTridentBook).toList();
        test.assertTrue(displayed.stream().map(EnchantmentHelper::getEnchantments).toList().equals(expected),
                "Missing, duplicated or out-of-order books in Ingredients");
        test.assertTrue(searchable.stream().map(EnchantmentHelper::getEnchantments).toList().equals(expected),
                "Missing, duplicated or out-of-order books in Search");

        var player = test.makeMockSurvivalPlayer();
        for (var book : displayed) {
            test.assertTrue(book.hasFoil() && book.getCount() == 1, "Expected a single enchanted book with glint");
            var anvil = new AnvilMenu(0, player.getInventory());
            anvil.getSlot(0).set(Items.TRIDENT.getDefaultInstance());
            anvil.getSlot(1).set(book.copy());
            test.assertTrue(anvil.getSlot(2).getItem().is(Items.TRIDENT)
                    && EnchantmentHelper.getEnchantments(anvil.getSlot(2).getItem()).equals(EnchantmentHelper.getEnchantments(book)),
                    "Book does not apply its displayed level to a trident in the anvil");
        }
        test.succeed();
    }

    private static boolean isTridentBook(ItemStack stack) {
        if (!stack.is(Items.ENCHANTED_BOOK)) return false;
        Map<Enchantment, Integer> enchantments = EnchantmentHelper.getEnchantments(stack);
        return enchantments.containsKey(ModEnchantments.WAVEBREAKER.get()) || enchantments.containsKey(ModEnchantments.SPIRIT_CONJURATION.get());
    }
}
