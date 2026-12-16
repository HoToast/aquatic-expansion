package aquaticexpansion.registry;

import aquaticexpansion.AquaticExpansion;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

public final class ModEnchantments {
    private static final TagKey<Item> TRIDENTS = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "tridents"));

    public static boolean supportsTridentEnchantments(ItemStack stack) {
        return stack.is(TRIDENTS);
    }

    private static final ThreadLocal<Boolean> AT_TABLE = new ThreadLocal<>();
    public static final ResourceKey<Enchantment> WAVEBREAKER = key("wavebreaker");
    public static final ResourceKey<Enchantment> SPIRIT_CONJURATION = key("spirit_conjuration");

    private static ResourceKey<Enchantment> key(String path) {
        return ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path));
    }

    public static int level(ItemStack stack, ResourceKey<Enchantment> key) {
        var enchantments = stack.getEnchantments();
        for (var entry : enchantments.entrySet()) {
            if (entry.getKey().is(key)) return entry.getIntValue();
        }
        return 0;
    }

    private ModEnchantments() {}

    public static void register(IEventBus bus) {
        bus.addListener(ModEnchantments::showTridentBooks);
    }

    private static void showTridentBooks(BuildCreativeModeTabContentsEvent event) {
        if (!event.getTabKey().equals(CreativeModeTabs.INGREDIENTS)) return;

        var registry = event.getParameters().holders().lookupOrThrow(Registries.ENCHANTMENT);
        var previous = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(registry.getOrThrow(Enchantments.CHANNELING), 1));
        for (var key : List.of(WAVEBREAKER, SPIRIT_CONJURATION)) {
            var enchantment = registry.getOrThrow(key);
            for (int level = enchantment.value().getMinLevel(); level <= enchantment.value().getMaxLevel(); level++) {
                var book = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(enchantment, level));
                event.remove(book, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
                event.insertAfter(previous, book, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
                previous = book;
            }
        }
    }

    public static int selectionWeight(Holder<Enchantment> enchantment, int original) {
        if (Boolean.TRUE.equals(AT_TABLE.get())) {
            if (enchantment.is(Enchantments.LOYALTY)) return 7;
            if (enchantment.is(Enchantments.RIPTIDE)) return 3;
        }
        return original;
    }

    public static List<EnchantmentInstance> selectForTable(RandomSource random, ItemStack stack,
                                                           int cost, Stream<Holder<Enchantment>> candidates) {
        Boolean previous = AT_TABLE.get();
        AT_TABLE.set(true);
        try {
            return EnchantmentHelper.selectEnchantment(random, stack, cost, candidates);
        } finally {
            if (previous == null) AT_TABLE.remove();
            else AT_TABLE.set(previous);
        }
    }

}
