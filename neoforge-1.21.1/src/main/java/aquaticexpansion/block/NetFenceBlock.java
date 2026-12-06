package aquaticexpansion.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.ItemAbilities;

public final class NetFenceBlock extends FenceBlock {
    private static final float PREFERRED_TOOL_MULTIPLIER = 6.0F;
    private static final VoxelShape ISOLATED_OUTLINE = Shapes.or(
            box(2, 0, 6.5, 5, 16, 9.5), box(11, 0, 6.5, 14, 16, 9.5), box(5, 1, 7.5, 11, 15, 8.5));
    private static final VoxelShape ISOLATED_COLLISION = box(2, 0, 6, 14, 24, 10);
    private static final VoxelShape EAST_WEST_OUTLINE = box(0, 1, 7.5, 16, 15, 8.5);
    private static final VoxelShape NORTH_SOUTH_OUTLINE = box(7.5, 1, 0, 8.5, 15, 16);

    public NetFenceBlock(Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        boolean north = state.getValue(NORTH);
        boolean east = state.getValue(EAST);
        boolean south = state.getValue(SOUTH);
        boolean west = state.getValue(WEST);
        if (!north && !south && east && west) {
            return EAST_WEST_OUTLINE;
        }
        if (!east && !west && north && south) {
            return NORTH_SOUTH_OUTLINE;
        }
        return isIsolated(state) ? ISOLATED_OUTLINE : super.getShape(state, level, pos, context);
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return isIsolated(state) ? ISOLATED_COLLISION : super.getCollisionShape(state, level, pos, context);
    }

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        float progress = super.getDestroyProgress(state, player, level, pos);
        ItemStack tool = player.getMainHandItem();
        return tool.canPerformAction(ItemAbilities.SWORD_DIG) || tool.canPerformAction(ItemAbilities.SHEARS_DIG)
                ? progress * PREFERRED_TOOL_MULTIPLIER : progress;
    }

    private static boolean isIsolated(BlockState state) {
        return !state.getValue(NORTH) && !state.getValue(EAST) && !state.getValue(SOUTH) && !state.getValue(WEST);
    }
}
