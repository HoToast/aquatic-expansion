package aquaticexpansion.registry;

import aquaticexpansion.AquaticExpansion;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentCategory;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEnchantments {
    private static final TagKey<Item> TRIDENT_ENCHANTABLE = TagKey.create(Registries.ITEM,
            ResourceLocation.withDefaultNamespace("enchantable/trident"));
    private static final DeferredRegister<Enchantment> ENCHANTMENTS =
            DeferredRegister.create(ForgeRegistries.ENCHANTMENTS, AquaticExpansion.MOD_ID);
    private static final ThreadLocal<Boolean> AT_TABLE = new ThreadLocal<>();
    public static final RegistryObject<Enchantment> WAVEBREAKER =
            ENCHANTMENTS.register("wavebreaker", () -> new TridentEnchantment(2, 3, 15, 10));
    public static final RegistryObject<Enchantment> SPIRIT_CONJURATION =
            ENCHANTMENTS.register("spirit_conjuration", () -> new TridentEnchantment(3, 2, 16, 7));

    private ModEnchantments() {}

    public static void register(IEventBus bus) {
        ENCHANTMENTS.register(bus);
        bus.addListener(ModEnchantments::showTridentBooks);
    }

    public static boolean supportsTridentEnchantments(ItemStack stack) {
        return stack.is(Tags.Items.TOOLS_TRIDENTS) || stack.is(TRIDENT_ENCHANTABLE);
    }

    private static void showTridentBooks(BuildCreativeModeTabContentsEvent event) {
        if (!event.getTabKey().equals(CreativeModeTabs.INGREDIENTS)) return;

        var entries = event.getEntries();
        var previous = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(Enchantments.CHANNELING, 1));
        for (var enchantment : List.of(WAVEBREAKER.get(), SPIRIT_CONJURATION.get())) {
            for (int level = enchantment.getMinLevel(); level <= enchantment.getMaxLevel(); level++) {
                var book = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(enchantment, level));
                // Forge merges by item and tag, promoting the existing search-only entries and moving them into order.
                entries.putAfter(previous, book, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
                previous = book;
            }
        }
    }

    public static int selectionWeight(Enchantment enchantment, int original) {
        if (enchantment instanceof TridentEnchantment trident) return trident.weight;
        if (Boolean.TRUE.equals(AT_TABLE.get())) {
            if (enchantment == Enchantments.LOYALTY) return 7;
            if (enchantment == Enchantments.RIPTIDE) return 3;
        }
        return original;
    }

    public static List<EnchantmentInstance> selectForTable(RandomSource random, ItemStack stack,
                                                           int cost, boolean allowTreasure) {
        Boolean previous = AT_TABLE.get();
        AT_TABLE.set(true);
        try {
            return EnchantmentHelper.selectEnchantment(random, stack, cost, allowTreasure);
        } finally {
            if (previous == null) AT_TABLE.remove();
            else AT_TABLE.set(previous);
        }
    }

    private static final class TridentEnchantment extends Enchantment {
        private final int maxLevel;
        private final int weight;
        private final int firstCost;
        private final int costStep;

        private TridentEnchantment(int maxLevel, int weight, int firstCost, int costStep) {
            // RARE supplies vanilla's anvil multiplier of 4. Selection weights are assigned separately.
            super(Rarity.RARE, EnchantmentCategory.TRIDENT, new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND});
            this.maxLevel = maxLevel;
            this.weight = weight;
            this.firstCost = firstCost;
            this.costStep = costStep;
        }

        @Override
        public int getMaxLevel() {
            return maxLevel;
        }

        @Override
        public int getMinCost(int level) {
            return firstCost + (level - 1) * costStep;
        }

        @Override
        public int getMaxCost(int level) {
            return getMinCost(level) + 25;
        }

        @Override
        public boolean canEnchant(ItemStack stack) {
            return supportsTridentEnchantments(stack);
        }

        @Override
        public boolean canApplyAtEnchantingTable(ItemStack stack) {
            return canEnchant(stack);
        }
    }
}
