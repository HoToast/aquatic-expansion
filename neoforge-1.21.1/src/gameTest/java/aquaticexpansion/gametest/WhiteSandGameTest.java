package aquaticexpansion.gametest;

import net.minecraft.core.registries.BuiltInRegistries;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModBlocks;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WhiteSandGameTest {
    private static final String TEMPLATE = "sea_urchin_contact";

    private static Block block(String name) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, name));
    }

    private static void craft(GameTestHelper t, int width, int height, ItemLike expected, int count, ItemLike... inputs) {
        var grid = new TransientCraftingContainer(new CraftingMenu(0, t.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL).getInventory()), width, height);
        for (int i = 0; i < inputs.length; i++)
            if (inputs[i] != null) grid.setItem(i, new ItemStack(inputs[i]));
        var matches = t.getLevel().getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grid.asCraftInput(), t.getLevel());
        t.assertTrue(matches.size() == 1, "Expected one matching recipe for " + expected + ", got " + matches);
        var result = matches.get(0).value().assemble(grid.asCraftInput(), t.getLevel().registryAccess());
        t.assertTrue(result.is(expected.asItem()) && result.getCount() == count, "Incorrect crafting result " + result);
    }

    @GameTest(template = TEMPLATE)
    public static void recipes(GameTestHelper t) {
        var sand = ModBlocks.WHITE_SAND.get();
        var drops = ModItems.PARROTFISH_DROPPINGS.get();
        var stone = ModBlocks.WHITE_SANDSTONE.get();
        craft(t, 2, 2, sand, 1, drops, drops, drops, drops);
        craft(t, 2, 2, stone, 1, sand, sand, sand, sand);
        craft(t, 2, 2, ModBlocks.CUT_WHITE_SANDSTONE.get(), 4, stone, stone, stone, stone);
        for (int mask = 1; mask < 16; mask++) {
            ItemLike[] input = {Items.GUNPOWDER, Items.RED_SAND, Items.GUNPOWDER, Items.SAND, Items.GUNPOWDER,
                    Items.RED_SAND, Items.GUNPOWDER, Items.SAND, Items.GUNPOWDER};
            for (int i = 0; i < 4; i++) if ((mask & (1 << i)) != 0) input[2*i+1] = sand;
            craft(t, 3, 3, Items.TNT, 1, input);
        }
        for (var dye : DyeColor.values()) {
            var powder = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("minecraft", dye.getName()+"_concrete_powder"));
            craft(t, 3, 3, powder, 8, DyeItem.byColor(dye), sand, Items.SAND, sand, sand,
                    Items.GRAVEL, Items.GRAVEL, Items.GRAVEL, Items.GRAVEL);
        }
        for (String base : List.of("white_sandstone", "cut_white_sandstone", "smooth_white_sandstone")) {
            var b = block(base);
            craft(t, 3, 1, block(base+"_slab"), 6, b,b,b);
            if (!base.startsWith("cut")) craft(t, 3, 3, block(base+"_stairs"), 4, b,null,null,b,b,null,b,b,b);
            if (base.equals("white_sandstone")) craft(t, 3, 2, block(base+"_wall"), 6, b,b,b,b,b,b);
            var list = t.getLevel().getRecipeManager().getRecipesFor(RecipeType.STONECUTTING, new net.minecraft.world.item.crafting.SingleRecipeInput(new ItemStack(b)), t.getLevel());
            t.assertTrue(list.size() == (b == stone ? 8 : base.startsWith("cut") ? 1 : 2), "Unexpected cuts for " + base);
            for (var recipe : list) {
                var stack = recipe.value().getResultItem(t.getLevel().registryAccess());
                t.assertTrue(stack.getCount() == (stack.getItem() instanceof BlockItem bi && bi.getBlock() instanceof SlabBlock ? 2 : 1),
                        "Bad cutting yield for " + stack);
            }
        }
        for (var b : List.of(sand,stone)) {
            var recipe = t.getLevel().getRecipeManager().getRecipeFor(RecipeType.SMELTING, new net.minecraft.world.item.crafting.SingleRecipeInput(new ItemStack(b)), t.getLevel()).orElseThrow();
            t.assertTrue(recipe.value().getResultItem(t.getLevel().registryAccess()).is(b == sand ? Items.GLASS : ModBlocks.SMOOTH_WHITE_SANDSTONE.get().asItem())
                    && recipe.value().getCookingTime()==200 && recipe.value().getExperience()==0.1F, "Wrong smelting data");
        }
        for (var carving : List.of("trident","meander","wave")) {
            var target = block(carving+"_carved_white_sandstone").asItem();
            var matches=t.getLevel().getRecipeManager().getRecipes().stream().filter(r -> r.value().getResultItem(t.getLevel().registryAccess()).is(target)).toList();
            t.assertTrue(matches.size()==1 && matches.get(0).value().getType()==RecipeType.STONECUTTING, "Carving must be stonecutter-exclusive");
        }
        t.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void sandPlantsAndGravity(GameTestHelper t) {
        var level=t.getLevel();
        var bed=t.absolutePos(new BlockPos(3,2,3));
        var sand=ModBlocks.WHITE_SAND.get();
        level.setBlockAndUpdate(bed.below(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(bed,sand.defaultBlockState());
        for (var d : Direction.Plane.HORIZONTAL) level.setBlockAndUpdate(bed.above().relative(d),Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(bed.above(2),Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(bed.east(),Blocks.WATER.defaultBlockState());
        for(var plant : List.of(Blocks.CACTUS,Blocks.SUGAR_CANE,Blocks.KELP,Blocks.SEAGRASS))
            t.assertTrue(plant.defaultBlockState().canSurvive(level,bed.above()), "Invalid substrate for "+plant);
        t.assertTrue(sand.defaultBlockState().is(BlockTags.MINEABLE_WITH_SHOVEL),"Missing shovel preference");
        level.setBlockAndUpdate(bed.above(),Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(bed.above(2),sand.defaultBlockState());
        t.succeedWhen(()->t.assertTrue(level.getBlockState(bed.above()).is(sand)&&level.getBlockState(bed.above(2)).isAir(),"Sand did not fall"));
    }

    @GameTest(template = TEMPLATE)
    public static void stairsAndWallNeighbours(GameTestHelper t) {
        var level = t.getLevel();
        var center = t.absolutePos(new BlockPos(4, 3, 4));
        for (var b : List.of(ModBlocks.WHITE_SANDSTONE_STAIRS.get(), ModBlocks.SMOOTH_WHITE_SANDSTONE_STAIRS.get())) {
            for (var facing : Direction.Plane.HORIZONTAL) for (var half : Half.values()) {
                for (boolean inner : List.of(false, true)) for (boolean left : List.of(false, true)) {
                    for (var d : Direction.Plane.HORIZONTAL) level.removeBlock(center.relative(d), false);
                    var state = b.defaultBlockState().setValue(StairBlock.FACING, facing)
                            .setValue(StairBlock.HALF, half).setValue(StairBlock.WATERLOGGED, true);
                    level.setBlockAndUpdate(center, state);
                    var adjacent = center.relative(inner ? facing.getOpposite() : facing);
                    level.setBlockAndUpdate(adjacent, state.setValue(StairBlock.FACING, left ? facing.getCounterClockWise() : facing.getClockWise()));
                    var corner = level.getBlockState(center);
                    var expected = inner ? (left ? StairsShape.INNER_LEFT : StairsShape.INNER_RIGHT)
                            : (left ? StairsShape.OUTER_LEFT : StairsShape.OUTER_RIGHT);
                    t.assertTrue(corner.getValue(StairBlock.SHAPE) == expected && !corner.getFluidState().isEmpty()
                            && !corner.getCollisionShape(level, center).isEmpty(), "Incorrect waterlogged stair corner " + expected);
                }
            }
        }
        for (var d : Direction.Plane.HORIZONTAL) level.removeBlock(center.relative(d), false);
        level.setBlockAndUpdate(center, ModBlocks.WHITE_SANDSTONE_WALL.get().defaultBlockState());
        level.setBlockAndUpdate(center.east(), Blocks.COBBLESTONE_WALL.defaultBlockState());
        level.setBlockAndUpdate(center.west(), Blocks.SANDSTONE_WALL.defaultBlockState());
        level.removeBlock(center.above(), false);
        var straight = level.getBlockState(center);
        t.assertTrue(!straight.getValue(WallBlock.UP) && straight.getValue(WallBlock.EAST_WALL) == WallSide.LOW, "Wrong straight wall");
        level.setBlockAndUpdate(center.above(), Blocks.STONE.defaultBlockState());
        t.assertTrue(level.getBlockState(center).getValue(WallBlock.EAST_WALL) == WallSide.TALL, "Wall arm did not become tall");
        t.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void shapesWaterAndDrops(GameTestHelper t) {
        var level=t.getLevel();
        var p=t.absolutePos(new BlockPos(4,3,4));
        var player=t.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        for(var id: List.of("white_sand","white_sandstone","cut_white_sandstone","smooth_white_sandstone","trident_carved_white_sandstone",
                "meander_carved_white_sandstone","wave_carved_white_sandstone","white_sandstone_stairs","smooth_white_sandstone_stairs",
                "white_sandstone_slab","cut_white_sandstone_slab","smooth_white_sandstone_slab","white_sandstone_wall")) {
            var b=block(id);
            t.assertTrue(b.asItem() instanceof BlockItem bi && bi.getBlock()==b,"Missing item for "+id);
            var state=b.defaultBlockState();
            String vanillaName = id.contains("_carved_") ? "chiseled_sandstone" : id.replace("white_sand", "sand");
            var vanilla = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("minecraft", vanillaName));
            t.assertTrue(b.getExplosionResistance() == vanilla.getExplosionResistance()
                    && state.getDestroySpeed(level,p) == vanilla.defaultBlockState().getDestroySpeed(level,p)
                    && state.getSoundType() == vanilla.defaultBlockState().getSoundType(), "Wrong material for "+id);
            for (var variant : b.getStateDefinition().getPossibleStates()) {
                var reference = vanilla.withPropertiesOf(variant);
                t.assertTrue(!Shapes.joinIsNotEmpty(variant.getCollisionShape(level,p), reference.getCollisionShape(level,p), BooleanOp.NOT_SAME)
                        && variant.getFluidState().equals(reference.getFluidState()), "Shape or fluid differs for "+variant);
            }
            if(b instanceof SlabBlock) {
                level.setBlockAndUpdate(p,state.setValue(SlabBlock.WATERLOGGED,true));
                var single = Block.getDrops(level.getBlockState(p),level,p,null,player,new ItemStack(Items.IRON_PICKAXE));
                t.assertTrue(single.size()==1 && single.get(0).is(b.asItem()) && single.get(0).getCount()==1, "Single slab drops");
                player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(b));
                player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(p),Direction.UP,p,false)));
                state=level.getBlockState(p);
                t.assertTrue(state.getValue(SlabBlock.TYPE)==SlabType.DOUBLE && state.getFluidState().isEmpty(),"Slab merge failed");
            }
            var drops=Block.getDrops(state,level,p,null,player,new ItemStack(Items.IRON_PICKAXE));
            t.assertTrue(drops.size()==1 && drops.get(0).is(b.asItem()) && drops.get(0).getCount()==(b instanceof SlabBlock?2:1),"Wrong drops for "+id);
            boolean survived = false, lost = false;
            int maximum = b instanceof SlabBlock ? 2 : 1;
            for (int i=0; i<128 && !(survived && lost); i++) {
                var explosion = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN,Vec3.atCenterOf(p))
                        .withParameter(LootContextParams.TOOL,ItemStack.EMPTY).withParameter(LootContextParams.EXPLOSION_RADIUS,2F);
                var loot = state.getDrops(explosion);
                int count = loot.stream().mapToInt(ItemStack::getCount).sum();
                t.assertTrue(count<=maximum && loot.stream().allMatch(s -> s.isEmpty() || s.is(b.asItem())),
                        "Wrong explosion loot for " + id + ": " + loot);
                survived |= count>0;
                lost |= count<maximum;
            }
            t.assertTrue(survived && lost, "Explosion decay missing for "+id);
            if(b!=ModBlocks.WHITE_SAND.get()) t.assertTrue(state.requiresCorrectToolForDrops() && new ItemStack(Items.WOODEN_PICKAXE).isCorrectToolForDrops(state),"Incorrect mining properties for "+id);
            if(b instanceof WallBlock) {
                level.setBlockAndUpdate(p,state.setValue(WallBlock.WATERLOGGED,true));
                level.setBlockAndUpdate(p.east(),Blocks.COBBLESTONE_WALL.defaultBlockState());
                t.assertTrue(level.getBlockState(p).getValue(WallBlock.EAST_WALL)!=WallSide.NONE && !level.getFluidState(p).isEmpty(),"Wall failed to connect");
            }
        }
        t.succeed();
    }
}
