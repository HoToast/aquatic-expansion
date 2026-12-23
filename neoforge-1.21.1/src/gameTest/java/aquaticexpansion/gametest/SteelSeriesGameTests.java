package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SteelSeriesGameTests {
    private static final String TEMPLATE = "naval_mine_test";
    private static final String BATCH = "steel_series";
    private static final List<String> STAGES = List.of("", "exposed_", "weathered_", "oxidized_");
    private static final List<String> FAMILIES = List.of("steel", "riveted_steel", "steel_plate", "steel_grating");
    private static final BlockPos AT = new BlockPos(5, 3, 5);

    private record Series(String family, String suffix) {
        String id(String stage, boolean waxed) {
            return (waxed ? "waxed_" : "") + stage + family + (suffix.isEmpty() && stage.isEmpty() ? "_block" : suffix);
        }
    }

    private static List<Series> series() {
        List<Series> shapes = new ArrayList<>();
        for (String family : FAMILIES) {
            shapes.add(new Series(family, ""));
            if (!family.equals("steel_grating")) {
                shapes.add(new Series(family, "_stairs"));
                shapes.add(new Series(family, "_slab"));
            }
        }
        return shapes;
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path);
    }

    private static Block block(String path) { return BuiltInRegistries.BLOCK.get(id(path)); }

    private static BlockState shape(Block block, boolean wet) {
        var state = block.defaultBlockState();
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST)
                    .setValue(BlockStateProperties.HALF, Half.TOP)
                    .setValue(BlockStateProperties.STAIRS_SHAPE, StairsShape.INNER_RIGHT);
        }
        if (state.hasProperty(BlockStateProperties.SLAB_TYPE)) {
            state = state.setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP);
        }
        return state.hasProperty(BlockStateProperties.WATERLOGGED)
                ? state.setValue(BlockStateProperties.WATERLOGGED, wet) : state;
    }

    private static void sameProperties(GameTestHelper test, BlockState previous, BlockState current) {
        test.assertTrue(previous.getValues().equals(current.getValues()), previous + " -> " + current);
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void steelRegistryToolsAndDrops(GameTestHelper test) {
        var level = test.getLevel();
        BlockPos pos = test.absolutePos(AT);
        var iron = new ItemStack(Items.IRON_PICKAXE);
        for (var series : series()) {
            for (String stage : STAGES) {
                for (boolean waxed : new boolean[]{false, true}) {
                    String name = series.id(stage, waxed);
                    Block block = block(name);
                    var state = block.defaultBlockState();
                    test.assertTrue(!state.isAir() && block.asItem() instanceof BlockItem item && item.getBlock() == block
                            && id(name).equals(BuiltInRegistries.ITEM.getKey(item)), "Block or item missing " + name);
                    test.assertTrue(state.getDestroySpeed(level, pos) == 5 && block.getExplosionResistance() == 6
                            && state.getLightEmission() == 0, "Properties " + name);
                    test.assertTrue(state.requiresCorrectToolForDrops() && iron.isCorrectToolForDrops(state)
                            && !new ItemStack(Items.WOODEN_PICKAXE).isCorrectToolForDrops(state)
                            && !new ItemStack(Items.GOLDEN_PICKAXE).isCorrectToolForDrops(state)
                            && !new ItemStack(Items.STONE_PICKAXE).isCorrectToolForDrops(state)
                            && !new ItemStack(Items.IRON_AXE).isCorrectToolForDrops(state), "Tool tier " + name);
                    test.assertTrue(state.isRandomlyTicking() == (!waxed && !stage.equals("oxidized_")), "Tick " + name);
                    int expected = 1;
                    if (state.hasProperty(BlockStateProperties.SLAB_TYPE)) {
                        state = state.setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE);
                        expected = 2;
                    }
                    var drops = Block.getDrops(state, level, pos, null, null, iron);
                    test.assertTrue(drops.size() == 1 && drops.get(0).is(block.asItem())
                            && drops.get(0).getCount() == expected, "Drops " + name + " " + drops);
                }
            }
        }
        var grating = block("steel_grating_block").defaultBlockState();
        test.assertTrue(!grating.canOcclude() && grating.getOcclusionShape(level, pos).isEmpty()
                && Block.isShapeFullBlock(grating.getCollisionShape(level, pos)), "Grating coverage or collision");
        var adjacent = block("waxed_oxidized_steel_grating").defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true);
        for (Direction direction : Direction.values()) {
            boolean sharedSide = direction.getAxis().isHorizontal();
            test.assertTrue(grating.skipRendering(adjacent, direction) == sharedSide
                    && adjacent.skipRendering(grating, direction) == sharedSide
                    && !grating.skipRendering(Blocks.AIR.defaultBlockState(), direction), "Grating faces " + direction);
        }
        test.succeed();
    }

    private static void tick(GameTestHelper test, BlockPos pos, RandomSource random, int attempts) {
        var level = test.getLevel();
        for (int i = 0; i < attempts; i++) {
            var state = level.getBlockState(pos);
            if (state.isRandomlyTicking()) state.randomTick(level, pos, random);
        }
    }

    private static void nextStage(GameTestHelper test, Series series, BlockPos pos, boolean wax,
                                  boolean wet, RandomSource random) {
        var level = test.getLevel();
        for (int stage = 0; stage < 4; stage++) {
            Block from = block(series.id(STAGES.get(stage), wax));
            var initial = shape(from, wet);
            level.setBlock(pos, initial, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            for (int i = 0; i < 1024 && level.getBlockState(pos).is(from); i++) tick(test, pos, random, 1);
            BlockState actual = level.getBlockState(pos);
            String expected = series.id(STAGES.get(wax ? stage : Math.min(stage + 1, 3)), wax);
            test.assertTrue(actual.is(block(expected)), "Expected " + expected + ", got " + actual);
            sameProperties(test, initial, actual);
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void steelCorrosionRequiresWater(GameTestHelper test) {
        var level = test.getLevel();
        RandomSource random = RandomSource.create(42);
        BlockPos pos = test.absolutePos(AT);
        // The fixture is completely dry. Rain is toggled only during this synchronous section.
        for (Direction direction : Direction.values()) level.setBlockAndUpdate(pos.relative(direction), Blocks.AIR.defaultBlockState());
        var initial = level.getBlockState(pos);
        boolean rain = level.isRaining(), thunder = level.isThundering();
        float rainLevel = level.getRainLevel(1.0F);
        try {
            for (boolean raining : new boolean[]{false, true}) {
                level.setWeatherParameters(0, 100, raining, false);
                level.setRainLevel(raining ? 1.0F : 0.0F);
                test.assertTrue(level.isRaining() == raining, "Weather did not switch for this test");
                var steel = block("steel_block").defaultBlockState();
                level.setBlockAndUpdate(pos, steel);
                tick(test, pos, random, 1024);
                test.assertTrue(level.getBlockState(pos) == steel, "Dry corrosion, rain=" + raining);
            }
        } finally {
            level.setWeatherParameters(0, 0, rain, thunder);
            level.setRainLevel(rainLevel);
            level.setBlockAndUpdate(pos, initial);
        }

        for (String flow : List.of("source", "flowing")) {
            var fluid = flow.equals("source") ? Fluids.WATER.getSource(false) : Fluids.FLOWING_WATER.getFlowing(4, false);
            level.setBlockAndUpdate(pos.east(), fluid.createLegacyBlock());
            for (var shape : series()) {
                nextStage(test, shape, pos, false, false, random);
                nextStage(test, shape, pos, true, false, random);
            }
        }

        level.setBlockAndUpdate(pos.east(), Blocks.AIR.defaultBlockState());
        for (var shape : series()) {
            if (shape.suffix().isEmpty() && !shape.family().equals("steel_grating")) continue;
            nextStage(test, shape, pos, false, true, random);
            nextStage(test, shape, pos, true, true, random);
        }
        test.succeed();
    }

    private static Player player(GameTestHelper test) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.getAbilities().instabuild = false;
        player.setPos(test.absoluteVec(new Vec3(5, 3, 3)));
        return player;
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void steelWaxAndAxePreserveState(GameTestHelper test) {
        var level = test.getLevel();
        BlockPos pos = test.absolutePos(AT);
        var player = player(test);
        var hand = InteractionHand.MAIN_HAND;
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        for (var series : series()) {
            for (String stage : STAGES) {
                var steel = shape(block(series.id(stage, false)), true);
                level.setBlock(pos, steel, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                var honeycomb = new ItemStack(Items.HONEYCOMB, 2);
                player.setItemInHand(hand, honeycomb);
                var event = new PlayerInteractEvent.RightClickBlock(player, hand, pos, hit);
                NeoForge.EVENT_BUS.post(event);
                var waxed = level.getBlockState(pos);
                test.assertTrue(event.isCanceled() && honeycomb.getCount() == 1
                        && waxed.is(block(series.id(stage, true))), "Wax " + steel + " -> " + waxed);
                sameProperties(test, steel, waxed);
                var repeat = new PlayerInteractEvent.RightClickBlock(player, hand, pos, hit);
                NeoForge.EVENT_BUS.post(repeat);
                test.assertTrue(!repeat.isCanceled() && honeycomb.getCount() == 1, "Repeated wax");

                var axe = new ItemStack(Items.IRON_AXE);
                player.setItemInHand(hand, axe);
                var context = new UseOnContext(player, hand, hit);
                test.assertTrue(axe.useOn(context).consumesAction() && axe.getDamageValue() == 1
                        && level.getBlockState(pos).is(steel.getBlock()), "Wax removed and corrosion retained");
                sameProperties(test, steel, level.getBlockState(pos));
                int idx = STAGES.indexOf(stage);
                for (int n = idx; n > 0; n--) {
                    test.assertTrue(axe.useOn(context).consumesAction() && axe.getDamageValue() == idx - n + 2
                            && level.getBlockState(pos).is(block(series.id(STAGES.get(n - 1), false))), "Scrape " + stage);
                    sameProperties(test, steel, level.getBlockState(pos));
                }
                test.assertTrue(!axe.useOn(context).consumesAction() && axe.getDamageValue() == idx + 1, "Fresh scrape charged");
            }
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void steelCraftsKeepStageAndWax(GameTestHelper test) {
        var level = test.getLevel();
        var grid = new TransientCraftingContainer(new CraftingMenu(0, player(test).getInventory()), 3, 3);
        for (var series : series()) {
            for (String stage : STAGES) {
                for (boolean waxed : new boolean[]{false, true}) {
                    String name = series.id(stage, waxed);
                    if (!series.suffix().isEmpty()) {
                        grid.clearContent();
                        var material = new ItemStack(block(new Series(series.family(), "").id(stage, waxed)));
                        int[] slots = series.suffix().equals("_slab") ? new int[]{0, 1, 2} : new int[]{0, 3, 4, 6, 7, 8};
                        for (int slot : slots) grid.setItem(slot, material.copy());
                        craft(test, grid, name, name, slots.length == 3 ? 6 : 4);
                    }
                    if (waxed) {
                        grid.clearContent();
                        grid.setItem(1, new ItemStack(Items.HONEYCOMB));
                        grid.setItem(7, new ItemStack(block(series.id(stage, false))));
                        craft(test, grid, name + "_from_honeycomb", name, 1);
                    }
                }
            }
        }
        test.succeed();
    }

    private static void craft(GameTestHelper test, TransientCraftingContainer grid, String recipeId, String itemId, int count) {
        var level = test.getLevel();
        var input = grid.asCraftInput();
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
        var result = recipe.value().assemble(input, level.registryAccess());
        test.assertTrue(recipe.id().equals(id(recipeId)) && result.is(block(itemId).asItem())
                && result.getCount() == count, "Craft " + recipeId + ": " + result);
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void steelStructureKeepsShapesAfterNbtAndRotation(GameTestHelper test) {
        var level = test.getLevel();
        var base = test.absolutePos(AT);
        var stairs = shape(block("waxed_weathered_steel_stairs"), true)
                .setValue(BlockStateProperties.STAIRS_SHAPE, StairsShape.STRAIGHT);
        var slab = shape(block("oxidized_steel_plate_slab"), false)
                .setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE);
        var grating = shape(block("waxed_exposed_steel_grating"), true);
        var originals = List.of(stairs, slab, grating);
        for (int i = 0; i < originals.size(); i++) {
            level.setBlock(base.offset(i, 0, 0), originals.get(i), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        var template = new StructureTemplate();
        template.fillFromWorld(level, base, new Vec3i(3, 1, 1), false, null);
        var restored = new StructureTemplate();
        restored.load(level.registryAccess().lookupOrThrow(Registries.BLOCK), template.save(new CompoundTag()));
        var origin = base.offset(0, 0, 3);
        var rotation = Rotation.CLOCKWISE_90;
        test.assertTrue(restored.placeInWorld(level, origin, origin, new StructurePlaceSettings().setRotation(rotation),
                RandomSource.create(71), Block.UPDATE_CLIENTS), "Template placement failed");
        for (int i = 0; i < originals.size(); i++) {
            var state = level.getBlockState(origin.offset(0, 0, i));
            test.assertTrue(state == originals.get(i).rotate(rotation), "Rotated state " + state);
        }

        var below = test.absolutePos(new BlockPos(4, 3, 4));
        level.setBlockAndUpdate(below, block("steel_stairs").defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        level.setBlockAndUpdate(below.north(), block("waxed_oxidized_riveted_steel_stairs").defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
        test.assertTrue(level.getBlockState(below).getValue(BlockStateProperties.STAIRS_SHAPE) == StairsShape.OUTER_LEFT,
                "Mixed steel stair shapes did not join");
        test.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void steelWetMassRandomTickSample(GameTestHelper test) {
        var level = test.getLevel();
        var fresh = shape(block("steel_grating_block"), true);
        var sealed = shape(block("waxed_steel_grating_block"), true);
        var field = new ArrayList<BlockPos>();
        BlockPos start = test.absolutePos(new BlockPos(1, 2, 1));
        for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) for (int y = 0; y < 8; y++) {
            var pos = start.offset(x, y, z);
            field.add(pos);
            level.setBlock(pos, y == 0 ? sealed : fresh, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        RandomSource random = RandomSource.create(78);
        long began = System.nanoTime();
        int callbacks = 0;
        for (int round = 0; round < 32; round++) {
            for (BlockPos pos : field) {
                var state = level.getBlockState(pos);
                if (state.isRandomlyTicking()) {
                    callbacks++;
                    state.randomTick(level, pos, random);
                }
            }
        }
        double ms = (System.nanoTime() - began) / 1_000_000.0;
        long moved = field.stream().filter(pos -> !level.getBlockState(pos).is(fresh.getBlock()) && pos.getY() != start.getY()).count();
        test.assertTrue(moved > 250 && level.getBlockState(start).is(sealed.getBlock()), "Wet field " + moved);
        System.out.printf("STEEL PERF cells=%d randomTicks=%d progressed=%d elapsedMs=%.2f%n", field.size(), callbacks, moved, ms);
        test.succeed();
    }
}
