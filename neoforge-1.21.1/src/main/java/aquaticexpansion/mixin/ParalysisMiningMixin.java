package aquaticexpansion.mixin;

import aquaticexpansion.effect.Paralysis;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayerGameMode.class)
public abstract class ParalysisMiningMixin implements Paralysis.Mining {
    @Shadow @Final protected ServerPlayer player;
    @Shadow protected ServerLevel level;
    @Shadow private boolean isDestroyingBlock;
    @Shadow private BlockPos destroyPos;
    @Shadow private boolean hasDelayedDestroy;
    @Shadow private BlockPos delayedDestroyPos;
    @Shadow private int lastSentState;

    @Override
    public void aquaticExpansion$stopMining() {
        if (isDestroyingBlock) {
            level.destroyBlockProgress(player.getId(), destroyPos, -1);
            isDestroyingBlock = false;
        }
        if (hasDelayedDestroy) {
            level.destroyBlockProgress(player.getId(), delayedDestroyPos, -1);
            hasDelayedDestroy = false;
        }
        lastSentState = -1;
    }

    @Inject(method = "handleBlockBreakAction", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$blockMining(BlockPos pos, ServerboundPlayerActionPacket.Action action,
                                             Direction direction, int height, int sequence, CallbackInfo ci) {
        if (Paralysis.isActive(player)) {
            if (player.connection != null && level.hasChunkAt(pos) && player.distanceToSqr(pos.getCenter()) < 64.0D) {
                player.connection.send(new ClientboundBlockUpdatePacket(level, pos));
            }
            ci.cancel();
        }
    }
}
