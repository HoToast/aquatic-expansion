package aquaticexpansion.registry;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.block.NavalMineBlock;
import aquaticexpansion.industry.MachineBlock;
import aquaticexpansion.block.NetFenceBlock;
import aquaticexpansion.block.OysterClusterBlock;
import aquaticexpansion.block.SeaFanBlock;
import aquaticexpansion.block.WaterloggedDecorationBlock;
import java.util.List;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ColoredFallingBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.Shapes;




public final class ModBlocks {
    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(Registries.BLOCK, AquaticExpansion.MOD_ID);

    public static final DeferredHolder<Block, Block> SEA_PLATINUM_ORE = BLOCKS.register("sea_platinum_ore",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.STONE)
                    .strength(3.0F, 3.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final DeferredHolder<Block, Block> DEEPSLATE_SEA_PLATINUM_ORE =
            BLOCKS.register("deepslate_sea_platinum_ore",
                    () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE)
                            .strength(4.5F, 3.0F).requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE)));
    public static final DeferredHolder<Block, Block> COMBUSTIBLE_ICE_ORE = BLOCKS.register("combustible_ice_ore",
            () -> new DropExperienceBlock(UniformInt.of(1, 3), BlockBehaviour.Properties.of().mapColor(MapColor.STONE)
                    .strength(3.0F, 3.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final DeferredHolder<Block, Block> DEEPSLATE_COMBUSTIBLE_ICE_ORE = BLOCKS.register("deepslate_combustible_ice_ore",
            () -> new DropExperienceBlock(UniformInt.of(1, 3), BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE)
                    .strength(4.5F, 3.0F).requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE)));
    public static final DeferredHolder<Block, Block> SEA_PLATINUM_BLOCK = BLOCKS.register("sea_platinum_block",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(5.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.METAL)));
    public static final DeferredHolder<Block, Block> OIL_REFINERY = BLOCKS.register("oil_refinery", MachineBlock::new);
    public static final DeferredHolder<Block, Block> AIR_COMPRESSOR = BLOCKS.register("air_compressor", MachineBlock::new);
    public static final DeferredHolder<Block, Block> NAVAL_MINE = BLOCKS.register("naval_mine",
            () -> new NavalMineBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(2.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion().sound(SoundType.METAL)
                    .pushReaction(PushReaction.BLOCK)));
    public static final DeferredHolder<Block, Block> NET_FENCE = BLOCKS.register("net_fence",
            () -> new NetFenceBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT)
                    .strength(0.8F, 1.0F).sound(SoundType.WOOL).noOcclusion()));

    public static final DeferredHolder<Block, Block> WHITE_SAND = BLOCKS.register("white_sand",
            () -> new ColoredFallingBlock(new net.minecraft.util.ColorRGBA(0xEFE9DA), BlockBehaviour.Properties.ofFullCopy(Blocks.SAND).mapColor(MapColor.SNOW)));
    public static final DeferredHolder<Block, Block> WHITE_SANDSTONE = BLOCKS.register("white_sandstone",
            () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.SANDSTONE).mapColor(MapColor.SNOW)));
    public static final DeferredHolder<Block, Block> CUT_WHITE_SANDSTONE = BLOCKS.register("cut_white_sandstone",
            () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.CUT_SANDSTONE).mapColor(MapColor.SNOW)));
    public static final DeferredHolder<Block, Block> SMOOTH_WHITE_SANDSTONE = BLOCKS.register("smooth_white_sandstone",
            () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.SMOOTH_SANDSTONE).mapColor(MapColor.SNOW)));
    public static final DeferredHolder<Block, Block> TRIDENT_CARVED_WHITE_SANDSTONE = BLOCKS.register("trident_carved_white_sandstone",
            () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.CHISELED_SANDSTONE).mapColor(MapColor.SNOW)));
    public static final DeferredHolder<Block, Block> MEANDER_CARVED_WHITE_SANDSTONE = BLOCKS.register("meander_carved_white_sandstone",
            () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.CHISELED_SANDSTONE).mapColor(MapColor.SNOW)));
    public static final DeferredHolder<Block, Block> WAVE_CARVED_WHITE_SANDSTONE = BLOCKS.register("wave_carved_white_sandstone",
            () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.CHISELED_SANDSTONE).mapColor(MapColor.SNOW)));
    public static final DeferredHolder<Block, Block> WHITE_SANDSTONE_STAIRS = BLOCKS.register("white_sandstone_stairs",
            () -> new StairBlock(WHITE_SANDSTONE.get().defaultBlockState(), BlockBehaviour.Properties.ofFullCopy(Blocks.SANDSTONE_STAIRS).mapColor(MapColor.SNOW)));
    public static final DeferredHolder<Block, Block> SMOOTH_WHITE_SANDSTONE_STAIRS = BLOCKS.register("smooth_white_sandstone_stairs",
            () -> new StairBlock(SMOOTH_WHITE_SANDSTONE.get().defaultBlockState(), BlockBehaviour.Properties.ofFullCopy(Blocks.SMOOTH_SANDSTONE_STAIRS).mapColor(MapColor.SNOW)));
    public static final DeferredHolder<Block, Block> WHITE_SANDSTONE_SLAB = BLOCKS.register("white_sandstone_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.SANDSTONE_SLAB).mapColor(MapColor.SNOW)));
    public static final DeferredHolder<Block, Block> CUT_WHITE_SANDSTONE_SLAB = BLOCKS.register("cut_white_sandstone_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.CUT_SANDSTONE_SLAB).mapColor(MapColor.SNOW)));
    public static final DeferredHolder<Block, Block> SMOOTH_WHITE_SANDSTONE_SLAB = BLOCKS.register("smooth_white_sandstone_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.SMOOTH_SANDSTONE_SLAB).mapColor(MapColor.SNOW)));
    public static final DeferredHolder<Block, Block> WHITE_SANDSTONE_WALL = BLOCKS.register("white_sandstone_wall",
            () -> new WallBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.SANDSTONE_WALL).mapColor(MapColor.SNOW)));

    static final List<DeferredHolder<Block, Block>> WHITE_SAND_FAMILY = List.of(
            WHITE_SAND, WHITE_SANDSTONE, CUT_WHITE_SANDSTONE, SMOOTH_WHITE_SANDSTONE,
            TRIDENT_CARVED_WHITE_SANDSTONE, MEANDER_CARVED_WHITE_SANDSTONE, WAVE_CARVED_WHITE_SANDSTONE,
            WHITE_SANDSTONE_STAIRS, SMOOTH_WHITE_SANDSTONE_STAIRS, WHITE_SANDSTONE_SLAB,
            CUT_WHITE_SANDSTONE_SLAB, SMOOTH_WHITE_SANDSTONE_SLAB, WHITE_SANDSTONE_WALL);

    public static final DeferredHolder<Block, Block> DEAD_RED_DEEP_SEA_FAN = registerDeadFan("red");
    public static final DeferredHolder<Block, Block> DEAD_ORANGE_DEEP_SEA_FAN = registerDeadFan("orange");
    public static final DeferredHolder<Block, Block> DEAD_MAGENTA_DEEP_SEA_FAN = registerDeadFan("magenta");
    public static final DeferredHolder<Block, Block> DEAD_YELLOW_DEEP_SEA_FAN = registerDeadFan("yellow");
    public static final DeferredHolder<Block, Block> RED_DEEP_SEA_FAN = registerFan("red", DEAD_RED_DEEP_SEA_FAN, MapColor.COLOR_RED);
    public static final DeferredHolder<Block, Block> ORANGE_DEEP_SEA_FAN = registerFan("orange", DEAD_ORANGE_DEEP_SEA_FAN, MapColor.COLOR_ORANGE);
    public static final DeferredHolder<Block, Block> MAGENTA_DEEP_SEA_FAN = registerFan("magenta", DEAD_MAGENTA_DEEP_SEA_FAN, MapColor.COLOR_MAGENTA);
    public static final DeferredHolder<Block, Block> YELLOW_DEEP_SEA_FAN = registerFan("yellow", DEAD_YELLOW_DEEP_SEA_FAN, MapColor.COLOR_YELLOW);
    public static final DeferredHolder<Block, Block> DEEP_SEA_SPONGE_CLUSTER = BLOCKS.register("deep_sea_sponge_cluster",
            () -> new WaterloggedDecorationBlock(decoration(MapColor.SAND, SoundType.GRASS),
                    Shapes.or(Block.box(1, 0, 1, 15, 8.5, 15), Block.box(4, 8.5, 8, 14.5, 13, 14.5)), false));
    public static final DeferredHolder<Block, Block> OSEDAX_CLUSTER = BLOCKS.register("osedax_cluster",
            () -> new WaterloggedDecorationBlock(decoration(MapColor.COLOR_PINK, SoundType.WET_GRASS),
                    Block.box(2, 0, 2, 14, 8, 13), true));
    public static final DeferredHolder<Block, OysterClusterBlock> OYSTER_CLUSTER = BLOCKS.register("oyster_cluster",
            () -> new OysterClusterBlock(decoration(MapColor.COLOR_LIGHT_GRAY, SoundType.CORAL_BLOCK).randomTicks()));

    static final List<DeferredHolder<Block, Block>> DEEP_SEA_DECORATIONS = List.of(
            RED_DEEP_SEA_FAN, ORANGE_DEEP_SEA_FAN, MAGENTA_DEEP_SEA_FAN, YELLOW_DEEP_SEA_FAN,
            DEAD_RED_DEEP_SEA_FAN, DEAD_ORANGE_DEEP_SEA_FAN, DEAD_MAGENTA_DEEP_SEA_FAN, DEAD_YELLOW_DEEP_SEA_FAN,
            DEEP_SEA_SPONGE_CLUSTER, OSEDAX_CLUSTER);

    private static DeferredHolder<Block, Block> registerFan(String color, DeferredHolder<Block, Block> dead, MapColor mapColor) {
        return BLOCKS.register(color + "_deep_sea_fan", () -> new SeaFanBlock(decoration(mapColor, SoundType.CORAL_BLOCK), dead));
    }

    private static DeferredHolder<Block, Block> registerDeadFan(String color) {
        return BLOCKS.register("dead_" + color + "_deep_sea_fan",
                () -> new SeaFanBlock(decoration(MapColor.COLOR_GRAY, SoundType.CORAL_BLOCK), null));
    }

    private static BlockBehaviour.Properties decoration(MapColor color, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(color).sound(sound).strength(0.2F)
                .noCollission().noOcclusion().pushReaction(PushReaction.DESTROY);
    }

    private ModBlocks() {
    }

    static final List<DeferredHolder<Block, Block>> STEEL_FAMILY = SteelBlocks.register(BLOCKS);

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
    }
}

