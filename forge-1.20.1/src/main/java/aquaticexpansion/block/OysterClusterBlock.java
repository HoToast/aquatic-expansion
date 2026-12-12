package aquaticexpansion.block;

import aquaticexpansion.AquaticExpansion;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class OysterClusterBlock extends Block implements SimpleWaterloggedBlock {
    public static final IntegerProperty OYSTERS = IntegerProperty.create("oysters", 1, 4);
    public static final DirectionProperty FACING = DirectionProperty.create("facing", d -> d != Direction.DOWN);
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    public static final TagKey<Block> ATTACHABLE = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "oyster_attachable"));
    private static final int GROWTH_CHANCE_DENOMINATOR = 8;
    private static final double SHELL_DEPTH = 8;
    private static final List<Map<Direction, VoxelShape>> OUTLINES = List.of(
            outlines(3, 2.5, 10, 8.5), outlines(3, 2.5, 15.25, 11.5),
            outlines(3, 2.5, 15.75, 16), outlines(1.5, 2.5, 15.75, 16));

    private static Map<Direction, VoxelShape> outlines(double x0, double z0, double x1, double z1) {
        // Rotate the top-face outline around the block centre for wall attachments.
        return Map.of(Direction.UP, box(x0, 0, z0, x1, SHELL_DEPTH, z1),
                Direction.NORTH, box(x0, z0, 16 - SHELL_DEPTH, x1, z1, 16),
                Direction.EAST, box(0, z0, x0, SHELL_DEPTH, z1, x1),
                Direction.SOUTH, box(16 - x1, z0, 0, 16 - x0, z1, SHELL_DEPTH),
                Direction.WEST, box(16 - SHELL_DEPTH, z0, 16 - x1, 16, z1, 16 - x0));
    }

    public OysterClusterBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(OYSTERS, 1).setValue(FACING, Direction.UP)
                .setValue(WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OYSTERS, FACING, WATERLOGGED);
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        var pos = context.getClickedPos();
        var fluid = context.getLevel().getFluidState(pos);
        if (face == Direction.DOWN || (!fluid.isEmpty() && !fluid.is(FluidTags.WATER))) return null;
        var state = defaultBlockState().setValue(FACING, face).setValue(WATERLOGGED, fluid.is(FluidTags.WATER));
        return state.canSurvive(context.getLevel(), pos) ? state : null;
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction face = state.getValue(FACING);
        var supportPos = pos.relative(face.getOpposite());
        var support = level.getBlockState(supportPos);
        return support.is(ATTACHABLE) && support.isFaceSturdy(level, supportPos, face);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
            BlockPos pos, BlockPos neighborPos) {
        if (direction == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)) {
            // The vanilla neighbour-update path drops the old state once and restores its fluid.
            return Blocks.AIR.defaultBlockState();
        }
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return state.getValue(WATERLOGGED) && state.getValue(OYSTERS) < 4;
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        // One check requested by worldgen once the surrounding terrain is complete.
        if (state.getValue(WATERLOGGED) && !state.canSurvive(level, pos)) {
            level.setBlock(pos, state.getFluidState().createLegacyBlock(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (isRandomlyTicking(state) && random.nextInt(GROWTH_CHANCE_DENOMINATOR) == 0 && state.canSurvive(level, pos)) {
            level.setBlock(pos, state.setValue(OYSTERS, state.getValue(OYSTERS) + 1), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return OUTLINES.get(state.getValue(OYSTERS) - 1).get(state.getValue(FACING));
    }
}
