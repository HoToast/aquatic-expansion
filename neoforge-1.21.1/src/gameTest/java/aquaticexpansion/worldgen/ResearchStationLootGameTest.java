package aquaticexpansion.worldgen;

import aquaticexpansion.gametest.TestSupport;

import aquaticexpansion.AquaticExpansion;
import com.mojang.authlib.GameProfile;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public class ResearchStationLootGameTest {
    private static final List<String> LAYOUTS = List.of("intact", "abandoned", "abandoned_crown", "abandoned_gallery",
            "abandoned_windows", "abandoned_shear", "abandoned_ribcage");

    private record Drop(String key, double probability, int min, int max) {}
    private record Chest(String role, BlockPos local, List<Drop> drops) {}
    private static final List<Chest> CHESTS = List.of(
            new Chest("equipment", new BlockPos(35, 2, 7), List.of(
                    new Drop("iron_ingot", 1, 4, 12), new Drop("iron_harpoon", 1, 8, 16),
                    new Drop("harpoon_crossbow", .25, 1, 1), new Drop("water_breathing", 1, 1, 3),
                    new Drop("long_water_breathing", .5, 1, 1), new Drop("mako_01_blueprint", .6, 1, 1))),
            new Chest("research", new BlockPos(24, 2, 6), List.of(
                    new Drop("flashlight_fish", .8, 2, 6), new Drop("sailfish_fin", .4, 1, 3),
                    new Drop("fish_maw", .4, 1, 2), new Drop("pufferfish", 1, 2, 4),
                    new Drop("shark_tooth", 1, 8, 14), new Drop("cuttlebone", .4, 1, 3),
                    new Drop("raw_sea_platinum", .4, 2, 6))),
            new Chest("food", new BlockPos(32, 2, 21), List.of(
                    new Drop("sweet_berries", 1, 4, 12), new Drop("cooked_cod", 1, 4, 8),
                    new Drop("cooked_salmon", .8, 2, 6), new Drop("cooked_mackerel", .8, 6, 10),
                    new Drop("cooked_grouper_fillet", .6, 4, 8), new Drop("cooked_skipjack_tuna", .6, 2, 6))));

    @GameTest(template = "sea_platinum_test")
    public static void researchStationChests(GameTestHelper test) {
        var level = test.getLevel();
        var target = test.absolutePos(new BlockPos(1, 2, 1));
        var rng = RandomSource.create(20261201);
        for (String layout : LAYOUTS) {
            var id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "research_station/" + layout);
            var template = level.getServer().getStructureManager().get(id).orElseThrow();
            for (var chest : CHESTS) {
                var rotation = Rotation.getRandom(rng);
                var origin = target.subtract(chest.local().rotate(rotation));
                var settings = ResearchStationPiece.settings(rotation).setBoundingBox(new BoundingBox(target));
                template.placeInWorld(level, origin, origin, settings, rng, 2);
                var box = (ChestBlockEntity) level.getBlockEntity(target);
                var table = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "chests/research_station/" + chest.role());
                test.assertTrue(box != null && table.toString().equals(box.saveWithoutMetadata(level.registryAccess()).getString("LootTable")),
                        "Missing unopened " + chest.role() + " chest in " + layout);
                test.assertTrue(!box.isEmpty(), "Generated chest rolled no guaranteed loot");
                if (layout.equals("intact")) checkRolls(test, box, table, chest.drops(), rng);
            }
        }
        test.succeed();
    }

    @GameTest(template = "sea_platinum_test")
    public static void researchStationMachines(GameTestHelper test) {
        var level = test.getLevel();
        var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "StationTester"));
        var target = test.absolutePos(new BlockPos(2, 2, 2));
        var refinery = new BlockPos(35, 2, 12);
        var machines = List.of("oil_refinery", "air_compressor");
        for (String layout : LAYOUTS) {
            var id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "research_station/" + layout);
            var template = level.getServer().getStructureManager().get(id).orElseThrow();
            for (String name : machines) {
                var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, name));
                test.assertTrue(template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), block).size() == 1,
                        "Expected exactly one " + name + " in " + layout);
            }
            for (var rotation : Rotation.values()) {
                var origin = target.subtract(refinery.rotate(rotation));
                var front = rotation.rotate(Direction.WEST);
                var last = target.relative(rotation.rotate(Direction.SOUTH));
                var clip = BoundingBox.fromCorners(target.below(), last.relative(front).above());
                var settings = ResearchStationPiece.settings(rotation).setBoundingBox(clip);
                template.placeInWorld(level, origin, origin, settings, level.random, 18);
                for (int i = 0; i < machines.size(); i++) {
                    var pos = i == 0 ? target : last;
                    var state = level.getBlockState(pos);
                    var name = machines.get(i);
                    var context = layout + " " + rotation + " " + name;
                    test.assertTrue(BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(
                            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, name))
                            && state.getValue(BlockStateProperties.HORIZONTAL_FACING) == front
                            && !state.getValue(BlockStateProperties.LIT), "Wrong device state " + context);
                    var access = pos.relative(front);
                    var space = layout.equals("intact") ? Blocks.AIR : Blocks.WATER;
                    test.assertTrue(level.getBlockState(pos.below()).is(Blocks.WHITE_CONCRETE)
                            && level.getBlockState(access).is(space) && level.getBlockState(access.above()).is(space)
                            && level.getBlockState(pos.above()).is(space), "Blocked device " + context);
                    var entity = level.getBlockEntity(pos);
                    test.assertTrue(entity instanceof Container inventory && inventory.isEmpty(), "Loaded inventory " + context);
                    var tag = entity.saveWithFullMetadata(level.registryAccess());
                    var copy = BlockEntity.loadStatic(pos, state, tag, level.registryAccess());
                    test.assertTrue(tag.getString("id").equals(AquaticExpansion.MOD_ID + ":supply_machine")
                            && tag.getInt("Kerosene") == 0 && tag.getInt("Progress") == 0 && tag.getInt("Batch") == 0
                            && copy instanceof Container restored && restored.isEmpty()
                            && restored.getContainerSize() == (i == 0 ? 2 : 3), "Bad machine data " + context);
                    player.setPos(access.getX() + .5, access.getY(), access.getZ() + .5);
                    test.assertTrue(entity instanceof MenuProvider provider
                            && provider.createMenu(1, player.getInventory(), player).stillValid(player), "Unusable " + context);
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
                    test.assertTrue(player.gameMode.destroyBlock(pos), "Cannot mine " + context);
                    var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(.5));
                    test.assertTrue(drops.size() == 1 && drops.get(0).getItem().is(state.getBlock().asItem())
                            && drops.get(0).getItem().getCount() == 1, "Wrong machine drop " + context);
                    drops.get(0).discard();
                }
            }
        }
        test.succeed();
    }

    private static void checkRolls(GameTestHelper test, ChestBlockEntity box, ResourceLocation table,
            List<Drop> drops, RandomSource rng) {
        Map<String, Integer> hits = new HashMap<>();
        Set<Integer> layouts = new HashSet<>();
        boolean equipment = table.getPath().endsWith("/equipment");
        int trials = equipment ? 4096 : 512;
        int both = 0;
        for (int i = 0; i < trials; i++) {
            box.clearContent();
            box.setLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, table), rng.nextLong());
            Map<String, Integer> counts = new HashMap<>();
            int occupied = 0;
            for (int slot = 0; slot < box.getContainerSize(); slot++) {
                var stack = box.getItem(slot);
                if (stack.isEmpty()) continue;
                var key = stack.is(Items.POTION) ? BuiltInRegistries.POTION.getKey(TestSupport.potion(stack).value())
                        : BuiltInRegistries.ITEM.getKey(stack.getItem());
                counts.merge(key.getPath(), stack.getCount(), Integer::sum);
                occupied |= 1 << slot;
            }
            if (counts.containsKey("mako_01_blueprint") && counts.containsKey("harpoon_crossbow")) both++;
            layouts.add(occupied);
            for (var drop : drops) {
                var count = counts.remove(drop.key());
                if (count == null) {
                    test.assertTrue(drop.probability() < 1, "Missing guaranteed " + drop.key());
                } else {
                    test.assertTrue(count >= drop.min() && count <= drop.max(), "Wrong amount of " + drop.key());
                    hits.merge(drop.key(), 1, Integer::sum);
                }
            }
            test.assertTrue(counts.isEmpty(), "Unexpected loot in " + table + ": " + counts);
        }
        for (var drop : drops) {
            double rate = hits.getOrDefault(drop.key(), 0) / (double) trials;
            test.assertTrue(Math.abs(rate - drop.probability()) < .08, "Unexpected rate for " + drop.key() + ": " + rate);
        }
        if (equipment) {
            int blueprints = hits.getOrDefault("mako_01_blueprint", 0);
            test.assertTrue(Math.abs(blueprints / (double) trials - .60) < .035
                    && Math.abs(both / (double) trials - .60 * .25) < .03, "Blueprint and crossbow rolls");
            System.out.println("STATION_LOOT trials=" + trials + " hits=" + hits + " blueprint_and_crossbow=" + both);
        }
        test.assertTrue(layouts.size() > 1, "Chest slots never changed");
    }
}
