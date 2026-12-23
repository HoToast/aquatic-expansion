package aquaticexpansion.gametest;

import net.minecraft.world.level.GameType;

import net.minecraft.core.registries.BuiltInRegistries;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModBlocks;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModMobCategories;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SeaPlatinumGameTests {
    static final String TEMPLATE = "sea_platinum_test";

    @GameTest(template = TEMPLATE)
    public static void registeredMaterialsAndNativeMobs(GameTestHelper helper) {
        var blocks = Map.of("sea_platinum_ore", ModBlocks.SEA_PLATINUM_ORE.get(),
                "deepslate_sea_platinum_ore", ModBlocks.DEEPSLATE_SEA_PLATINUM_ORE.get(),
                "sea_platinum_block", ModBlocks.SEA_PLATINUM_BLOCK.get());
        blocks.forEach((name, block) -> {
            helper.assertTrue(BuiltInRegistries.BLOCK.get(id(name)) == block, "Missing block " + name);
            helper.assertTrue(BuiltInRegistries.ITEM.get(id(name)) instanceof BlockItem item
                    && item.getBlock() == block, "Missing BlockItem for " + name);
        });
        helper.assertTrue(BuiltInRegistries.ITEM.get(id("raw_sea_platinum")) == ModItems.RAW_SEA_PLATINUM.get()
                && BuiltInRegistries.ITEM.get(id("sea_platinum_ingot")) == ModItems.SEA_PLATINUM_INGOT.get()
                && BuiltInRegistries.ITEM.get(id("sea_platinum_nugget")) == ModItems.SEA_PLATINUM_NUGGET.get(),
                "All three material items must be registered");
        helper.assertTrue(blocks.get("sea_platinum_ore").defaultBlockState().getSoundType() == SoundType.STONE
                && blocks.get("deepslate_sea_platinum_ore").defaultBlockState().getSoundType() == SoundType.DEEPSLATE
                && blocks.get("sea_platinum_block").defaultBlockState().getSoundType() == SoundType.METAL,
                "Use the three vanilla block sound types");

        Set<String> nativeMobs = BuiltInRegistries.ENTITY_TYPE.entrySet().stream()
                .filter(entry -> (entry.getValue().getCategory() == MobCategory.WATER_AMBIENT
                        || entry.getValue().getCategory() == MobCategory.WATER_CREATURE
                        || entry.getValue().getCategory() == ModMobCategories.WATER_BENTHIC)
                        && entry.getKey().location().getNamespace().equals(AquaticExpansion.MOD_ID))
                .map(entry -> entry.getKey().location().getPath()).collect(Collectors.toSet());
        Set<String> expectedMobs = Set.of("mackerel", "hairtail", "marine_angelfish", "grouper",
                "blacktip_reef_shark", "leopard_shark",
                "spotted_jellyfish", "immortal_jellyfish", "lions_mane_jellyfish", "giant_phantom_jellyfish",
                "tiger_shark", "barracuda", "cuttlefish", "anglerfish", "lionfish",
                "king_crab", "sea_urchin", "skipjack_tuna", "sailfish", "antarctic_toothfish",
                "shortfin_mako_shark", "humphead_wrasse", "flashlight_fish", "giant_grouper", "coelacanth", "sleeper_shark", "swimming_crab", "brown_crab",
                "parrotfish", "catfish", "sturgeon", "sea_bream", "tuna", "chimaera");
        var missing = new TreeSet<>(expectedMobs);
        missing.removeAll(nativeMobs);
        var unexpected = new TreeSet<>(nativeMobs);
        unexpected.removeAll(expectedMobs);
        helper.assertTrue(nativeMobs.equals(expectedMobs),
                "Unexpected native mob registry: missing=" + missing + ", unexpected=" + unexpected);
        for (String name : nativeMobs) {
            var type = BuiltInRegistries.ENTITY_TYPE.get(id(name));
            helper.assertTrue(BuiltInRegistries.ITEM.get(id(name + "_spawn_egg")) instanceof SpawnEggItem egg
                    && egg.getType(new ItemStack(egg)) == type, "Incorrect spawn egg for " + name);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void placingAndHarvesting(GameTestHelper helper) {
        BlockPos support = new BlockPos(2, 1, 2);
        BlockPos target = support.above();
        helper.setBlock(support, Blocks.STONE);
        var player = FakePlayerFactory.getMinecraft(helper.getLevel());
        var level = helper.getLevel();
        BlockPos absoluteSupport = helper.absolutePos(support);
        BlockPos absoluteTarget = helper.absolutePos(target);
        BlockDrops drops = new BlockDrops(helper, target);
        var insufficient = List.of(Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.NETHERITE_SHOVEL);
        var sufficient = List.of(Items.IRON_PICKAXE, Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE,
                ModItems.SEA_PLATINUM_PICKAXE.get());
        var ores = List.of(ModBlocks.SEA_PLATINUM_ORE.get(), ModBlocks.DEEPSLATE_SEA_PLATINUM_ORE.get());
        Block storage = ModBlocks.SEA_PLATINUM_BLOCK.get();
        for (Block block : List.of(ores.get(0), ores.get(1), storage)) {
            BlockState state = block.defaultBlockState();
            helper.assertTrue(state.is(BlockTags.MINEABLE_WITH_PICKAXE) && state.is(BlockTags.NEEDS_IRON_TOOL)
                    && !state.is(BlockTags.NEEDS_DIAMOND_TOOL) && !state.is(BlockTags.NEEDS_STONE_TOOL),
                    "Expected only the iron pickaxe requirement on " + block);
            for (Item tool : insufficient) {
                placeFromItem(helper, player, block, absoluteSupport, target);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
                helper.assertTrue(!state.canHarvestBlock(level, absoluteTarget, player),
                        tool + " should not harvest " + block);
                helper.assertTrue(player.gameMode.destroyBlock(absoluteTarget), "Block should still break");
                drops.expectEmpty();
            }
            for (Item tool : sufficient) {
                placeFromItem(helper, player, block, absoluteSupport, target);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
                helper.assertTrue(state.canHarvestBlock(level, absoluteTarget, player),
                        tool + " should harvest " + block);
                helper.assertTrue(player.gameMode.destroyBlock(absoluteTarget), "Block should break and drop loot");
                drops.expect(block == storage ? storage.asItem() : ModItems.RAW_SEA_PLATINUM.get(), 1);
            }
        }

        for (Block ore : ores) {
            placeFromItem(helper, player, ore, absoluteSupport, target);
            ItemStack enchanted = new ItemStack(ModItems.SEA_PLATINUM_PICKAXE.get());
            enchanted.enchant(TestSupport.enchantment(helper.getLevel(), Enchantments.FORTUNE), 3);
            boolean increased = false;
            for (int roll = 0; roll < 48; roll++) {
                List<ItemStack> rolled = Block.getDrops(ore.defaultBlockState(), level, absoluteTarget, null,
                        player, enchanted);
                helper.assertTrue(rolled.size() == 1 && rolled.get(0).is(ModItems.RAW_SEA_PLATINUM.get())
                        && rolled.get(0).getCount() >= 1 && rolled.get(0).getCount() <= 4,
                        "Fortune III must yield 1–4 raw ore");
                increased |= rolled.get(0).getCount() > 1;
            }
            helper.assertTrue(increased, "Fortune must sometimes increase yield");
            player.setItemInHand(InteractionHand.MAIN_HAND, enchanted.copy());
            helper.assertTrue(player.gameMode.destroyBlock(absoluteTarget), "Fortune should break the ore");
            drops.expectInRange(ModItems.RAW_SEA_PLATINUM.get(), 1, 4);

            placeFromItem(helper, player, ore, absoluteSupport, target);
            enchanted.enchant(TestSupport.enchantment(helper.getLevel(), Enchantments.SILK_TOUCH), 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, enchanted);
            helper.assertTrue(player.gameMode.destroyBlock(absoluteTarget), "Silk Touch should break the ore");
            drops.expect(ore.asItem(), 1);
        }

        helper.succeed();
    }

    private static void placeFromItem(GameTestHelper helper, Player player,
            Block block, BlockPos support, BlockPos target) {
        var item = new ItemStack(block);
        player.setItemInHand(InteractionHand.MAIN_HAND, item);
        var hit = new BlockHitResult(Vec3.atCenterOf(support).add(0, 0.5, 0), Direction.UP, support, false);
        helper.assertTrue(item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "BlockItem must place " + block);
        helper.assertBlockPresent(block, target);
    }

    private record BlockDrops(GameTestHelper helper, BlockPos pos) {
        private List<ItemEntity> drops() {
            return helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                    new AABB(helper.absolutePos(pos)).inflate(1));
        }

        void expect(Item item, int count) {
            expectInRange(item, count, count);
        }

        void expectInRange(Item item, int minimum, int maximum) {
            var drops = drops();
            helper.assertTrue(drops.size() == 1 && drops.get(0).getItem().is(item)
                    && drops.get(0).getItem().getCount() >= minimum && drops.get(0).getItem().getCount() <= maximum,
                    "Expected " + minimum + "–" + maximum + " of " + item);
            drops.forEach(Entity::discard);
        }

        void expectEmpty() {
            helper.assertTrue(drops().isEmpty(), "An insufficient tool must not drop items");
        }
    }

    @GameTest(template = TEMPLATE)
    public static void blastingTimeAndExperience(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        BlockPos absolute = helper.absolutePos(pos);
        var level = helper.getLevel();
        for (Block machine : List.of(Blocks.FURNACE, Blocks.SMOKER, Blocks.BLAST_FURNACE)) {
            helper.setBlock(pos, machine);
            var furnace = (AbstractFurnaceBlockEntity) helper.getBlockEntity(pos);
            furnace.setItem(0, new ItemStack(ModItems.RAW_SEA_PLATINUM.get(), 2));
            furnace.setItem(1, new ItemStack(Items.COAL));

            tickFurnace(helper, pos, furnace, 199);
            helper.assertTrue(furnace.getItem(2).isEmpty(), "No output before tick 200");
            tickFurnace(helper, pos, furnace, 1);
            if (machine == Blocks.BLAST_FURNACE) {
                var first = furnace.removeItem(2, 1);
                helper.assertTrue(first.is(ModItems.SEA_PLATINUM_INGOT.get()) && first.getCount() == 1
                        && furnace.getItem(0).getCount() == 1, "First ingot must finish on tick 200");
                tickFurnace(helper, pos, furnace, 199);
                helper.assertTrue(furnace.getItem(2).isEmpty(), "Subsequent ingot also requires 200 ticks");
                tickFurnace(helper, pos, furnace, 1);
                helper.assertTrue(furnace.getItem(2).is(ModItems.SEA_PLATINUM_INGOT.get())
                        && furnace.getItem(2).getCount() == 1 && furnace.getItem(0).isEmpty(),
                        "Second ingot must finish on tick 400");
                var xpPosition = Vec3.atCenterOf(absolute.above());
                furnace.getRecipesToAwardAndPopExperience(level, xpPosition);
                int xp = level.getEntitiesOfClass(ExperienceOrb.class, new AABB(xpPosition, xpPosition).inflate(1))
                        .stream().mapToInt(ExperienceOrb::getValue).sum();
                helper.assertTrue(xp == 8, "Two ingots must award 8 experience, got " + xp);
            } else {
                helper.assertTrue(furnace.getItem(0).getCount() == 2 && furnace.getItem(1).is(Items.COAL)
                        && furnace.getItem(2).isEmpty(), "Only the blast furnace may accept the raw ore");
                furnace.clearContent();
            }
        }
        helper.succeed();
    }

    private static void tickFurnace(GameTestHelper helper, BlockPos pos, AbstractFurnaceBlockEntity furnace, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            AbstractFurnaceBlockEntity.serverTick(helper.getLevel(), helper.absolutePos(pos), helper.getBlockState(pos),
                    furnace);
        }
    }

    @GameTest(template = TEMPLATE)
    public static void craftingRoundTrips(GameTestHelper helper) {
        Item nugget = ModItems.SEA_PLATINUM_NUGGET.get();
        Item ingot = ModItems.SEA_PLATINUM_INGOT.get();
        Item block = ModItems.SEA_PLATINUM_BLOCK.get();
        assertCrafting(helper, nugget, 9, ingot, 1);
        assertCrafting(helper, ingot, 1, nugget, 9);
        assertCrafting(helper, ingot, 9, block, 1);
        assertCrafting(helper, block, 1, ingot, 9);
        helper.succeed();
    }

    private static void assertCrafting(GameTestHelper helper, Item input, int slots, Item output, int count) {
        var level = helper.getLevel();
        var menu = new CraftingMenu(0, helper.makeMockPlayer(GameType.SURVIVAL).getInventory());
        var grid = new TransientCraftingContainer(menu, 3, 3);
        for (int slot = 0; slot < slots; slot++) {
            grid.setItem(slot, new ItemStack(input));
        }
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), level);
        helper.assertTrue(recipe.isPresent(), "Missing recipe from " + input + " to " + output);
        ItemStack result = recipe.orElseThrow().value().assemble(grid.asCraftInput(), level.registryAccess());
        helper.assertTrue(result.is(output) && result.getCount() == count, "Incorrect crafting result " + result);
    }

    @GameTest(template = TEMPLATE)
    public static void chestPoolsAndRolls(GameTestHelper helper) {
        assertChest(helper, BuiltInLootTables.BURIED_TREASURE, 2, 5, 6);
        assertChest(helper, BuiltInLootTables.SHIPWRECK_TREASURE, 1, 4, 3);
        for (var id : List.of(BuiltInLootTables.SHIPWRECK_MAP, BuiltInLootTables.SHIPWRECK_SUPPLY)) {
            var table = helper.getLevel().getServer().reloadableRegistries().getLootTable(id);
            helper.assertTrue(!TestSupport.lootJson(helper.getLevel(), table).toString().contains("sea_platinum_nugget"),
                    "Unexpected nugget in " + id);
        }
        helper.succeed();
    }

    private static void assertChest(GameTestHelper helper, ResourceKey<LootTable> id, int min, int max, int poolCount) {
        var level = helper.getLevel();
        var table = level.getServer().reloadableRegistries().getLootTable(id);
        var pools = TestSupport.lootJson(helper.getLevel(), table).getAsJsonObject().getAsJsonArray("pools");
        helper.assertTrue(pools.size() == poolCount, "Preserve the vanilla pool count for " + id);
        int matchingPools = 0;
        for (JsonElement pool : pools) {
            JsonObject diamond = null;
            JsonObject nugget = null;
            for (JsonElement element : pool.getAsJsonObject().getAsJsonArray("entries")) {
                var entry = element.getAsJsonObject();
                if (entry.has("name") && entry.get("name").getAsString().equals("minecraft:diamond")) {
                    diamond = entry;
                } else if (entry.has("name") && entry.get("name").getAsString().equals(id("sea_platinum_nugget").toString())) {
                    helper.assertTrue(nugget == null, "A pool must not contain duplicate nugget entries");
                    nugget = entry;
                }
            }
            if (nugget != null) {
                matchingPools++;
                helper.assertTrue(diamond != null && diamond.get("weight").getAsInt() == 5
                        && nugget.get("weight").getAsInt() == 5, "Diamond and nugget must share one pool at weight 5");
            }
        }
        helper.assertTrue(matchingPools == 1, "Expected one modified pool in " + id);
        LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .create(LootContextParamSets.CHEST);
        boolean foundDiamond = false;
        boolean foundNuggets = false;
        for (int seed = 1; seed <= 128; seed++) {
            for (ItemStack stack : table.getRandomItems(params, seed)) {
                foundDiamond |= stack.is(Items.DIAMOND);
                if (stack.is(ModItems.SEA_PLATINUM_NUGGET.get())) {
                    foundNuggets = true;
                    helper.assertTrue(stack.getCount() >= min && stack.getCount() <= max, "Nugget count out of range");
                }
            }
        }
        helper.assertTrue(foundDiamond && foundNuggets, "Both diamond and nuggets must drop in " + id);
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path);
    }
}



