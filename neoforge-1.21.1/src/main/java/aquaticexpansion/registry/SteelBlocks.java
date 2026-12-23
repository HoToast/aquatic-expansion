package aquaticexpansion.registry;

import aquaticexpansion.AquaticExpansion;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class SteelBlocks {
    private static final float BASE_CORROSION_CHANCE = 0.05688889F;
    private static final Map<Variant, DeferredHolder<Block, Block>> BLOCKS = new HashMap<>();
    private static final Map<Block, Variant> VARIANTS = new IdentityHashMap<>();
    private static final Direction[] FACES = Direction.values();

    private SteelBlocks() {}

    public enum Stage {
        FRESH(""), EXPOSED("exposed_"), WEATHERED("weathered_"), OXIDIZED("oxidized_");

        private final String prefix;

        Stage(String prefix) { this.prefix = prefix; }

        private Stage next() {
            return switch (this) {
                case FRESH -> EXPOSED;
                case EXPOSED -> WEATHERED;
                case WEATHERED, OXIDIZED -> OXIDIZED;
            };
        }

        private Stage previous() {
            return switch (this) {
                case FRESH, EXPOSED -> FRESH;
                case WEATHERED -> EXPOSED;
                case OXIDIZED -> WEATHERED;
            };
        }
    }

    public enum Shape {
        BLOCK, STAIRS, SLAB, GRATING
    }

    public enum Family {
        STEEL("steel"), RIVETED("riveted_steel"), PLATE("steel_plate"), GRATING("steel_grating");

        private final String name;

        Family(String name) { this.name = name; }
    }

    private record Variant(Family family, Shape shape, Stage stage, boolean waxed) {
        String id() {
            String prefix = (waxed ? "waxed_" : "") + stage.prefix;
            return prefix + family.name + switch (shape) {
                case STAIRS -> "_stairs";
                case SLAB -> "_slab";
                case BLOCK, GRATING -> stage == Stage.FRESH ? "_block" : "";
            };
        }

        Variant withStage(Stage next) { return new Variant(family, shape, next, waxed); }
        Variant withWax(boolean wax) { return new Variant(family, shape, stage, wax); }
    }

    static List<DeferredHolder<Block, Block>> register(DeferredRegister<Block> registry) {
        List<DeferredHolder<Block, Block>> ordered = new ArrayList<>();
        for (Family family : Family.values()) {
            Shape[] shapes = family == Family.GRATING
                    ? new Shape[]{Shape.GRATING} : new Shape[]{Shape.BLOCK, Shape.STAIRS, Shape.SLAB};
            for (Shape shape : shapes) {
                for (boolean waxed : new boolean[]{false, true}) {
                    for (Stage stage : Stage.values()) {
                        Variant variant = new Variant(family, shape, stage, waxed);
                        var holder = registry.register(variant.id(), () -> create(variant));
                        BLOCKS.put(variant, holder);
                        ordered.add(holder);
                    }
                }
            }
        }
        return List.copyOf(ordered);
    }

    private static Block create(Variant variant) {
        var properties = BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                .strength(5.0F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops();
        if (!variant.waxed && variant.stage != Stage.OXIDIZED) properties.randomTicks();

        Block block = switch (variant.shape) {
            case BLOCK -> new SteelBlock(properties);
            case SLAB -> new SteelSlab(properties);
            case STAIRS -> new SteelStairs(BLOCKS.get(new Variant(variant.family, Shape.BLOCK, variant.stage, variant.waxed)), properties);
            case GRATING -> new SteelGrating(properties.noOcclusion());
        };
        VARIANTS.put(block, variant);
        return block;
    }

    private static BlockState transform(BlockState state, Variant variant) {
        return BLOCKS.get(variant).get().withPropertiesOf(state);
    }

    private static void corrode(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        Variant variant = VARIANTS.get(state.getBlock());
        if (variant == null || variant.waxed || variant.stage == Stage.OXIDIZED) return;
        float chance = BASE_CORROSION_CHANCE * (variant.stage == Stage.FRESH ? 0.75F : 1.0F);
        if (random.nextFloat() < chance && touchesWater(state, level, pos)) {
            level.setBlock(pos, transform(state, variant.withStage(variant.stage.next())), Block.UPDATE_ALL);
        }
    }

    private static boolean touchesWater(BlockState state, ServerLevel level, BlockPos pos) {
        if (state.getFluidState().is(FluidTags.WATER)) return true;
        BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
        for (Direction direction : FACES) {
            neighbor.setWithOffset(pos, direction);
            if (level.hasChunkAt(neighbor) && level.getFluidState(neighbor).is(FluidTags.WATER)) return true;
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void axe(BlockEvent.BlockToolModificationEvent event) {
        BlockState state = event.getState();
        Variant variant = VARIANTS.get(state.getBlock());
        if (variant == null || event.getFinalState() != state) return;
        var action = event.getItemAbility();
        if (!event.getContext().getItemInHand().canPerformAction(action)) return;
        if (action == ItemAbilities.AXE_WAX_OFF && variant.waxed) {
            event.setFinalState(transform(state, variant.withWax(false)));
        } else if (action == ItemAbilities.AXE_SCRAPE && !variant.waxed && variant.stage != Stage.FRESH) {
            event.setFinalState(transform(state, variant.withStage(variant.stage.previous())));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void wax(PlayerInteractEvent.RightClickBlock event) {
        var stack = event.getItemStack();
        if (!stack.is(Items.HONEYCOMB) || event.getUseItem() == TriState.FALSE) return;
        var player = event.getEntity();
        var level = event.getLevel();
        var pos = event.getPos();
        if (player.isSpectator() || !level.mayInteract(player, pos)
                || !player.mayUseItemAt(pos, event.getHitVec().getDirection(), stack)) return;
        var state = level.getBlockState(pos);
        Variant variant = VARIANTS.get(state.getBlock());
        if (variant == null || variant.waxed) return;

        if (!level.isClientSide) {
            BlockState waxed = transform(state, variant.withWax(true));
            if (!level.setBlock(pos, waxed, Block.UPDATE_ALL_IMMEDIATE)) return;
            if (player instanceof ServerPlayer serverPlayer) {
                CriteriaTriggers.ITEM_USED_ON_BLOCK.trigger(serverPlayer, pos, stack);
            }
            if (!player.getAbilities().instabuild) stack.shrink(1);
            level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, waxed));
            level.levelEvent(null, 3003, pos, 0);
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        event.setCanceled(true);
    }

    private static class SteelBlock extends Block {
        SteelBlock(Properties properties) { super(properties); }

        @Override
        public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            corrode(state, level, pos, random);
        }
    }

    private static final class SteelStairs extends StairBlock {
        SteelStairs(DeferredHolder<Block, Block> base, Properties properties) {
            super(base.get().defaultBlockState(), properties);
        }

        @Override
        public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            corrode(state, level, pos, random);
        }
    }

    private static final class SteelSlab extends SlabBlock {
        SteelSlab(Properties properties) { super(properties); }

        @Override
        public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            corrode(state, level, pos, random);
        }
    }

    private static final class SteelGrating extends SteelBlock implements SimpleWaterloggedBlock {
        SteelGrating(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.WATERLOGGED, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(BlockStateProperties.WATERLOGGED);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            boolean water = context.getLevel().getFluidState(context.getClickedPos()).is(Fluids.WATER);
            return defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, water);
        }

        @Override
        public FluidState getFluidState(BlockState state) {
            return state.getValue(BlockStateProperties.WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
        }

        @Override
        public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
                                      BlockPos pos, BlockPos neighborPos) {
            if (state.getValue(BlockStateProperties.WATERLOGGED)) {
                level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
            }
            return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
        }

        @Override
        protected boolean skipRendering(BlockState state, BlockState adjacent, Direction direction) {
            return (direction.getAxis().isHorizontal() && adjacent.getBlock() instanceof SteelGrating)
                    || super.skipRendering(state, adjacent, direction);
        }

        @Override
        public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
            return Shapes.empty();
        }

        @Override
        public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
            return state.getFluidState().isEmpty();
        }
    }
}
