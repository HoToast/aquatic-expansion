package aquaticexpansion.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import javax.annotation.Nullable;

public final class CombustibleIceOreBlock extends Block {
    private static final UniformInt MINING_EXPERIENCE = UniformInt.of(1, 3);

    public CombustibleIceOreBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
            @Nullable BlockEntity blockEntity, ItemStack tool) {
        super.playerDestroy(level, player, pos, state, blockEntity, tool);
        // Forge 47 calculates BreakEvent XP for tools that fail its harvest check.
        // This callback only runs after a successful harvest with the correct tool.
        if (level instanceof ServerLevel server && tool.getEnchantmentLevel(Enchantments.SILK_TOUCH) == 0) {
            popExperience(server, pos, MINING_EXPERIENCE.sample(server.getRandom()));
        }
    }
}
