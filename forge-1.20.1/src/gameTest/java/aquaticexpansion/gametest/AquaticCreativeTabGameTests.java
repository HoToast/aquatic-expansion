package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.industry.Supply;
import aquaticexpansion.item.HarpoonVariant;
import aquaticexpansion.item.SeaUrchinBucketItem;
import aquaticexpansion.registry.ModBlocks;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModPotions;
import com.mojang.logging.LogUtils;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AquaticCreativeTabGameTests {
    private static final Logger LOGGER = LogUtils.getLogger();

    @GameTest(template = "sea_platinum_test")
    public static void aquaticTabContainsEveryItemAndVariantOnce(GameTestHelper test) {
        var items = contents(test);
        var present = new HashSet<String>();
        for (int index = 0; index < items.size(); index++) {
            ItemStack stack = items.get(index);
            String id = ForgeRegistries.ITEMS.getKey(stack.getItem()).toString();
            String tag = String.valueOf(stack.getTag());
            if (Boolean.getBoolean("aquatic_expansion.qa.logCreativeItems")) {
                LOGGER.info("Aquatic creative slot {} | {} | {} | {}", index + 1, id, tag, stack.getDescriptionId());
            }
            test.assertTrue(stack.getCount() == 1 && present.add(id + "|" + tag),
                    "Unexpected count or duplicate display stack: " + id + " " + tag);
        }

        var registered = ForgeRegistries.ITEMS.getKeys().stream()
                .filter(id -> id.getNamespace().equals(AquaticExpansion.MOD_ID)).toList();
        for (var id : registered) {
            Item item = ForgeRegistries.ITEMS.getValue(id);
            long expected = switch (id.getPath()) {
                case "creative_tab_icon" -> 0;
                case "sea_urchin_bucket" -> SeaUrchinBucketItem.CAPACITY;
                case "fuel_tank", "oxygen_tank" -> 2;
                default -> 1;
            };
            test.assertTrue(items.stream().filter(stack -> stack.is(item)).count() == expected,
                    "Incorrect creative display count for " + id);
        }
        var forms = List.of(Items.TIPPED_ARROW, Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION);
        var potions = ForgeRegistries.POTIONS.getKeys().stream()
                .filter(id -> id.getNamespace().equals(AquaticExpansion.MOD_ID)).toList();
        for (var id : potions) {
            var potion = ForgeRegistries.POTIONS.getValue(id);
            for (Item form : forms) {
                test.assertTrue(items.stream().filter(stack -> stack.is(form) && PotionUtils.getPotion(stack) == potion)
                        .count() == 1, "Missing or duplicated potion form: " + id + " / " + form);
            }
        }
        int bucketVariants = SeaUrchinBucketItem.CAPACITY;
        int bucketStart = indexOf(items, ModItems.SEA_URCHIN_BUCKET.get());
        for (int count = 1; count <= bucketVariants; count++) {
            test.assertTrue(ItemStack.isSameItemSameTags(items.get(bucketStart + count - 1),
                    ModItems.SEA_URCHIN_BUCKET.get().filledWith(count)), "Sea urchin bucket order changed");
        }
        assertTankVariants(test, items, ModItems.FUEL_TANK.get(), Supply.FUEL);
        assertTankVariants(test, items, ModItems.OXYGEN_TANK.get(), Supply.OXYGEN);
        test.assertTrue(items.size() == registered.size() - 1 + bucketVariants - 1 + 2 + potions.size() * forms.size(),
                "Unexpected entries from outside the mod item and potion lists");
        var searchTab = BuiltInRegistries.CREATIVE_MODE_TAB.get(CreativeModeTabs.SEARCH);
        test.assertTrue(items.stream().allMatch(stack -> searchTab.contains(stack)),
                "Mod stacks must be indexed in the global creative search tab");
        test.succeed();
    }

    @GameTest(template = "sea_platinum_test")
    public static void aquaticTabKeepsCreativeCategoriesAndFamiliesTogether(GameTestHelper test) {
        var items = contents(test);
        assertRun(test, items, ModItems.NET_FENCE.get(), ModBlocks.WHITE_SAND.get().asItem(),
                ModBlocks.WHITE_SANDSTONE.get().asItem(), ModBlocks.CUT_WHITE_SANDSTONE.get().asItem(),
                ModBlocks.SMOOTH_WHITE_SANDSTONE.get().asItem(), ModBlocks.TRIDENT_CARVED_WHITE_SANDSTONE.get().asItem(),
                ModBlocks.MEANDER_CARVED_WHITE_SANDSTONE.get().asItem(), ModBlocks.WAVE_CARVED_WHITE_SANDSTONE.get().asItem(),
                ModBlocks.WHITE_SANDSTONE_STAIRS.get().asItem(), ModBlocks.SMOOTH_WHITE_SANDSTONE_STAIRS.get().asItem(),
                ModBlocks.WHITE_SANDSTONE_SLAB.get().asItem(), ModBlocks.CUT_WHITE_SANDSTONE_SLAB.get().asItem(),
                ModBlocks.SMOOTH_WHITE_SANDSTONE_SLAB.get().asItem(), ModBlocks.WHITE_SANDSTONE_WALL.get().asItem());
        assertSteelFamily(test, items);
        assertRun(test, items, ModItems.SEA_PLATINUM_BLOCK.get(),
                ModItems.SEA_PLATINUM_ORE.get(), ModItems.DEEPSLATE_SEA_PLATINUM_ORE.get(),
                ModItems.COMBUSTIBLE_ICE_ORE.get(), ModItems.DEEPSLATE_COMBUSTIBLE_ICE_ORE.get(),
                ModBlocks.RED_DEEP_SEA_FAN.get().asItem(), ModBlocks.ORANGE_DEEP_SEA_FAN.get().asItem(),
                ModBlocks.MAGENTA_DEEP_SEA_FAN.get().asItem(), ModBlocks.YELLOW_DEEP_SEA_FAN.get().asItem(),
                ModBlocks.DEAD_RED_DEEP_SEA_FAN.get().asItem(), ModBlocks.DEAD_ORANGE_DEEP_SEA_FAN.get().asItem(),
                ModBlocks.DEAD_MAGENTA_DEEP_SEA_FAN.get().asItem(), ModBlocks.DEAD_YELLOW_DEEP_SEA_FAN.get().asItem(),
                ModBlocks.DEEP_SEA_SPONGE_CLUSTER.get().asItem(), ModBlocks.OSEDAX_CLUSTER.get().asItem(),
                ModItems.SEA_PLATINUM_SHOVEL.get(), ModItems.SEA_PLATINUM_PICKAXE.get(),
                ModItems.SEA_PLATINUM_AXE.get(), ModItems.SEA_PLATINUM_HOE.get(),
                ModItems.MACKEREL_BUCKET.get(), ModItems.SKIPJACK_TUNA_BUCKET.get(), ModItems.HAIRTAIL_BUCKET.get(),
                ModItems.MARINE_ANGELFISH_BUCKET.get(),
                ModItems.GROUPER_BUCKET.get(), ModItems.BLACKTIP_REEF_SHARK_BUCKET.get(), ModItems.LEOPARD_SHARK_BUCKET.get(),
                ModItems.SPOTTED_JELLYFISH_BUCKET.get(), ModItems.IMMORTAL_JELLYFISH_BUCKET.get(),
                ModItems.LIONFISH_BUCKET.get(), ModItems.ANGLERFISH_BUCKET.get(),
                ModItems.CUTTLEFISH_BUCKET.get(), ModItems.SWIMMING_CRAB_BUCKET.get(),
                ModItems.BROWN_CRAB_BUCKET.get(), ModItems.KING_CRAB_BUCKET.get(), ModItems.SEA_URCHIN_BUCKET.get());
        assertRun(test, items, ModItems.SEA_PLATINUM_SWORD.get(),
                ModItems.WOODEN_CUTLASS.get(), ModItems.STONE_CUTLASS.get(), ModItems.IRON_CUTLASS.get(),
                ModItems.GOLDEN_CUTLASS.get(), ModItems.DIAMOND_CUTLASS.get(), ModItems.SEA_PLATINUM_CUTLASS.get(),
                ModItems.NETHERITE_CUTLASS.get(), ModItems.RUSTED_CUTLASS.get(),
                ModItems.CORAL_SWORD.get(), ModItems.CURSED_CORAL_SWORD.get(),
                ModItems.harpoon(HarpoonVariant.BAMBOO), ModItems.harpoon(HarpoonVariant.FLINT),
                ModItems.harpoon(HarpoonVariant.SHARK_TOOTH), ModItems.harpoon(HarpoonVariant.IRON),
                ModItems.harpoon(HarpoonVariant.SEA_PLATINUM), ModItems.HARPOON_CROSSBOW.get(),
                ModItems.SEA_PLATINUM_HELMET.get(), ModItems.SEA_PLATINUM_CHESTPLATE.get(),
                ModItems.SEA_PLATINUM_LEGGINGS.get(), ModItems.SEA_PLATINUM_BOOTS.get(), ModItems.PRESSURE_SUIT.get(),
                ModItems.DRAKESKIN_HELMET.get(), ModItems.DRAKESKIN_CHESTPLATE.get(), ModItems.DRAKESKIN_LEGGINGS.get(),
                ModItems.DRAKESKIN_BOOTS.get(), ModItems.DRAGON_FANG_ARROW.get(), ModItems.FLINTLOCK_PISTOL.get(),
                ModItems.BLUNDERBUSS.get(), ModItems.BARNACLE_FLINTLOCK.get(), ModItems.GRAPESHOT.get(),
                ModItems.FLINTLOCK_RIFLE.get(), ModItems.SPYGLASS_FLINTLOCK_RIFLE.get(),
                ModItems.BAYONET_FLINTLOCK_RIFLE.get(), ModItems.SLUG.get(), Items.TIPPED_ARROW);
        assertRun(test, items, ModItems.STURGEON_BUCKET.get(), ModItems.SEA_BREAM_BUCKET.get(),
                ModItems.PARROTFISH_BUCKET.get());
        assertRun(test, items, ModItems.RAW_SEA_BREAM.get(), ModItems.COOKED_SEA_BREAM.get(),
                ModItems.RAW_PARROTFISH.get(), ModItems.COOKED_PARROTFISH.get());
        assertRun(test, items, ModItems.RAW_GROUPER.get(), ModItems.COOKED_GROUPER.get(),
                ModItems.RAW_GROUPER_FILLET.get(), ModItems.COOKED_GROUPER_FILLET.get());
        assertRun(test, items, ModItems.RAW_KING_CRAB_LEG.get(), ModItems.COOKED_KING_CRAB_LEG.get());
        assertRun(test, items, ModItems.SEA_PLATINUM_NUGGET.get(), ModItems.SHARK_TOOTH.get(),
                ModItems.DRAGON_FANG.get(), ModItems.SEA_DRAKE_HIDE.get(), ModItems.SAILFISH_FIN.get(), ModItems.CUTTLEBONE.get(),
                ModItems.BOUNCING_JELLYFISH.get(), ModItems.FISH_MAW.get(), ModItems.FISH_FOOD.get(),
                ModItems.PARROTFISH_DROPPINGS.get(),
                ModItems.FLASHLIGHT_FISH.get(), ModItems.COELACANTH.get(),
                ModItems.MACKEREL_SPAWN_EGG.get(), ModItems.SKIPJACK_TUNA_SPAWN_EGG.get(),
                ModItems.FLASHLIGHT_FISH_SPAWN_EGG.get(), ModItems.COELACANTH_SPAWN_EGG.get(),
                ModItems.CATFISH_SPAWN_EGG.get(), ModItems.STURGEON_SPAWN_EGG.get(),
                ModItems.SEA_BREAM_SPAWN_EGG.get(), ModItems.PARROTFISH_SPAWN_EGG.get(), ModItems.SAILFISH_SPAWN_EGG.get());
        int firstEgg = indexOf(items, ModItems.MACKEREL_SPAWN_EGG.get());
        test.assertTrue(firstEgg >= 0 && items.subList(firstEgg, items.size()).stream()
                .allMatch(stack -> stack.getItem() instanceof SpawnEggItem), "Spawn eggs must be the trailing group");
        test.assertTrue(indexOf(items, ModItems.SLEEPER_SHARK_SPAWN_EGG.get()) >= firstEgg,
                "Sleeper shark spawn egg missing from the trailing group");
        int arrow = indexOf(items, Items.TIPPED_ARROW);
        int cookedTropicalFish = indexOf(items, ModItems.COOKED_TROPICAL_FISH.get());
        int regular = indexOf(items, Items.POTION);
        int splash = indexOf(items, Items.SPLASH_POTION);
        int lingering = indexOf(items, Items.LINGERING_POTION);
        int ingredients = indexOf(items, ModItems.RAW_SEA_PLATINUM.get());
        var forms = List.of(Items.TIPPED_ARROW, Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION);
        var variants = List.of(ModPotions.PARALYSIS.get(), ModPotions.LONG_PARALYSIS.get(),
                ModPotions.STRONG_PARALYSIS.get(), ModPotions.SWIFTNESS_III.get(), ModPotions.EXTENDED_NIGHT_VISION.get(),
                ModPotions.MERFOLK.get(), ModPotions.LONG_MERFOLK.get());
        int potionCount = 16;
        for (Item form : forms) {
            int start = indexOf(items, form);
            var formStacks = items.stream().filter(stack -> stack.is(form)).toList();
            test.assertTrue(start >= 0 && formStacks.size() == potionCount
                    && items.subList(start, start + formStacks.size()).equals(formStacks),
                    "Potion form entries must be contiguous: " + form);
            test.assertTrue(formStacks.subList(formStacks.size() - variants.size(), formStacks.size()).stream()
                    .map(PotionUtils::getPotion).toList().equals(variants), "Late potion variant order changed: " + form);
        }
        test.assertTrue(arrow + potionCount == cookedTropicalFish && cookedTropicalFish < regular
                && regular + potionCount == splash && splash + potionCount == lingering
                && lingering + potionCount == ingredients, "Combat, food or potion order changed");
        test.succeed();
    }

    private static void assertTankVariants(GameTestHelper test, List<ItemStack> items, Item tank, Supply supply) {
        int first = indexOf(items, tank);
        test.assertTrue(first >= 0 && first + 1 < items.size() && items.get(first + 1).is(tank),
                "Empty and full variants must be adjacent for " + tank);
        int emptyAmount = supply.amount(items.get(first));
        int fullAmount = supply.amount(items.get(first + 1));
        test.assertTrue(emptyAmount == 0 && fullAmount == supply.capacity,
                "Expected 0 and " + supply.capacity + " for " + tank + ", got " + emptyAmount + " and " + fullAmount);
    }

    private static List<ItemStack> contents(GameTestHelper test) {
        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, test.getLevel().registryAccess());
        var tabId = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, AquaticExpansion.MOD_ID);
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(tabId);
        return List.copyOf(tab.getDisplayItems());
    }

    // Check the documented order independently of the registry's insertion order.
    private static void assertSteelFamily(GameTestHelper test, List<ItemStack> items) {
        int cursor = indexOf(items, ModBlocks.WHITE_SANDSTONE_WALL.get().asItem()) + 1;
        int end = indexOf(items, ModItems.SEA_PLATINUM_BLOCK.get());
        test.assertTrue(end == cursor + 80, "Expected 80 steel variants between white sandstone and sea platinum");
        for (String family : List.of("steel", "riveted_steel", "steel_plate", "steel_grating")) {
            var shapes = family.equals("steel_grating") ? List.of("") : List.of("", "_stairs", "_slab");
            for (String shape : shapes) {
                for (String wax : List.of("", "waxed_")) {
                    for (String stage : List.of("", "exposed_", "weathered_", "oxidized_")) {
                        String suffix = shape.isEmpty() && stage.isEmpty() ? "_block" : shape;
                        String path = wax + stage + family + suffix;
                        var id = BuiltInRegistries.ITEM.getKey(items.get(cursor).getItem());
                        test.assertTrue(id.equals(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path)),
                                "Creative slot " + cursor + " expected " + path + " but got " + id);
                        cursor++;
                    }
                }
            }
        }
        test.assertTrue(cursor == end, "Steel family must be contiguous");
    }

    private static void assertRun(GameTestHelper test, List<ItemStack> stacks, Item... expected) {
        int start = indexOf(stacks, expected[0]);
        test.assertTrue(start >= 0 && start + expected.length <= stacks.size(), "Missing series: " + expected[0]);
        for (int offset = 0; offset < expected.length; offset++) {
            test.assertTrue(stacks.get(start + offset).is(expected[offset]), "Out of order: " + expected[offset]);
        }
    }

    private static int indexOf(List<ItemStack> stacks, Item item) {
        for (int index = 0; index < stacks.size(); index++) {
            if (stacks.get(index).is(item)) {
                return index;
            }
        }
        return -1;
    }
}
