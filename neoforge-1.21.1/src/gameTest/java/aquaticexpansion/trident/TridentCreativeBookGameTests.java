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
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TridentCreativeBookGameTests {
    @GameTest(template = "sea_platinum_test")
    public static void creativeTabsListAllFiveBooksInOrderAndTheyEnchantTridents(GameTestHelper test) {
        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, test.getLevel().registryAccess());
        var wave = aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), ModEnchantments.WAVEBREAKER);
        var spirit = aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), ModEnchantments.SPIRIT_CONJURATION);
        var expected = List.of(Map.of(wave, 1), Map.of(wave, 2), Map.of(spirit, 1), Map.of(spirit, 2), Map.of(spirit, 3));
        var ingredients = BuiltInRegistries.CREATIVE_MODE_TAB.get(CreativeModeTabs.INGREDIENTS);
        var displayed = ingredients.getDisplayItems().stream().filter(TridentCreativeBookGameTests::isTridentBook).toList();
        var searchable = CreativeModeTabs.searchTab().getDisplayItems().stream()
                .filter(TridentCreativeBookGameTests::isTridentBook).toList();
        test.assertTrue(displayed.stream().map(TridentCreativeBookGameTests::enchantments).toList().equals(expected),
                "Missing, duplicated or out-of-order books in Ingredients");
        test.assertTrue(searchable.stream().map(TridentCreativeBookGameTests::enchantments).toList().equals(expected),
                "Missing, duplicated or out-of-order books in Search");

        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        for (var book : displayed) {
            test.assertTrue(book.hasFoil() && book.getCount() == 1, "Expected a single enchanted book with glint");
            var anvil = new AnvilMenu(0, player.getInventory());
            anvil.getSlot(0).set(Items.TRIDENT.getDefaultInstance());
            anvil.getSlot(1).set(book.copy());
            test.assertTrue(anvil.getSlot(2).getItem().is(Items.TRIDENT)
                    && enchantments(anvil.getSlot(2).getItem()).equals(enchantments(book)),
                    "Book does not apply its displayed level to a trident in the anvil");
        }
        test.succeed();
    }

    private static Map<net.minecraft.core.Holder<Enchantment>, Integer> enchantments(ItemStack stack) {
        return EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet().stream().collect(java.util.stream.Collectors.toMap(e -> e.getKey(), e -> e.getIntValue()));
    }

    private static boolean isTridentBook(ItemStack stack) {
        return stack.is(Items.ENCHANTED_BOOK) && enchantments(stack).keySet().stream().anyMatch(e -> e.is(ModEnchantments.WAVEBREAKER) || e.is(ModEnchantments.SPIRIT_CONJURATION));
    }
}
