package aquaticexpansion.block;

import net.minecraft.world.entity.player.Player;

import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class SeaFanBlock extends Block implements SimpleWaterloggedBlock {
    private static final VoxelShape LOWER_SHAPE = box(5, 0, 5, 11, 16, 11);
    private static final VoxelShape UPPER_SHAPE = box(2, 0, 5, 14, 16, 11);

    @Nullable
    private final Supplier<? extends Block> deadVariant;

    public SeaFanBlock(Properties properties, @Nullable Supplier<? extends Block> deadVariant) {
        super(properties);
        this.deadVariant = deadVariant;
        registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER)
                .setValue(BlockStateProperties.WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.DOUBLE_BLOCK_HALF, BlockStateProperties.WATERLOGGED);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return isLower(state) ? LOWER_SHAPE : UPPER_SHAPE;
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return waterlogged(state) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockPos above = pos.above();
        boolean lowerWet = level.getFluidState(pos).is(Fluids.WATER);
        if (level.isOutsideBuildHeight(above) || !level.getBlockState(above).canBeReplaced(context)
                || (deadVariant != null && (!lowerWet || !level.getFluidState(above).is(Fluids.WATER)))) {
            return null;
        }
        return defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, lowerWet);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        BlockPos above = pos.above();
        level.setBlockAndUpdate(above, state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER)
                .setValue(BlockStateProperties.WATERLOGGED, level.getFluidState(above).is(Fluids.WATER)));
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return isLower(state) ? level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                : matchesPartner(state, level.getBlockState(pos.below()));
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
            BlockPos pos, BlockPos neighborPos) {
        if (waterlogged(state)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        if (direction == partnerDirection(state) && !matchesPartner(state, neighbor)
                || direction == Direction.DOWN && isLower(state) && !canSurvive(state, level, pos)) {
            return state.getFluidState().createLegacyBlock();
        }
        return state;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        if (deadVariant != null && !waterlogged(state)) {
            wither(level, pos, state);
        }
    }

    @Override
    public ItemStack pickupBlock(@javax.annotation.Nullable Player player, LevelAccessor level, BlockPos pos, BlockState state) {
        if (deadVariant == null || !waterlogged(state)) {
            return SimpleWaterloggedBlock.super.pickupBlock(player, level, pos, state);
        }
        if (!level.isClientSide()) {
            wither(level, pos, state.setValue(BlockStateProperties.WATERLOGGED, false));
        }
        return new ItemStack(Items.WATER_BUCKET);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        super.onRemove(state, level, pos, replacement, moving);
        if (replacement.is(this) || (deadVariant != null && replacement.is(deadVariant.get()))) {
            return;
        }
        BlockPos otherPos = pos.relative(partnerDirection(state));
        BlockState other = level.getBlockState(otherPos);
        if (matchesPartner(state, other)) {
            // The half the player actually broke supplies the entire plant's loot.
            level.setBlock(otherPos, other.getFluidState().createLegacyBlock(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
        }
    }

    private void wither(LevelAccessor level, BlockPos pos, BlockState drained) {
        BlockPos otherPos = pos.relative(partnerDirection(drained));
        BlockState other = level.getBlockState(otherPos);
        if (!matchesPartner(drained, other)) {
            return;
        }
        BlockState dead = deadVariant.get().defaultBlockState();
        BlockState drainedDead = dead.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,
                        drained.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF))
                .setValue(BlockStateProperties.WATERLOGGED, waterlogged(drained));
        BlockState otherDead = dead.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,
                        other.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF))
                .setValue(BlockStateProperties.WATERLOGGED, waterlogged(other));
        // Switch both halves before notifying neighbors so they never validate a mixed pair.
        level.setBlock(pos, drainedDead, UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
        level.setBlock(otherPos, otherDead, UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
        drainedDead.updateNeighbourShapes(level, pos, UPDATE_CLIENTS);
        otherDead.updateNeighbourShapes(level, otherPos, UPDATE_CLIENTS);
    }

    private boolean matchesPartner(BlockState state, BlockState other) {
        return other.is(this) && isLower(state) != isLower(other);
    }

    private static Direction partnerDirection(BlockState state) {
        return isLower(state) ? Direction.UP : Direction.DOWN;
    }

    private static boolean isLower(BlockState state) {
        return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER;
    }

    private static boolean waterlogged(BlockState state) {
        return state.getValue(BlockStateProperties.WATERLOGGED);
    }
}

