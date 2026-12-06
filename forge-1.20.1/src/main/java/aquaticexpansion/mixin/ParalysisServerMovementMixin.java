package aquaticexpansion.mixin;

import aquaticexpansion.effect.Paralysis;
import java.util.Set;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ParalysisServerMovementMixin {
    @Shadow public ServerPlayer player;
    @Shadow private int tickCount;
    @Shadow private Vec3 awaitingPositionFromClient;
    @Shadow private boolean clientIsFloating;
    @Shadow public abstract void resetPosition();
    @Shadow public abstract void teleport(double x, double y, double z, float yaw, float pitch,
                                          Set<RelativeMovement> relative);

    @Unique private boolean aquaticExpansion$passiveMovement;
    @Unique private int aquaticExpansion$lastCorrection = -20;

    @Inject(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;doTick()V"))
    private void aquaticExpansion$beforePlayerTick(CallbackInfo ci) {
        boolean active = Paralysis.isActive(player);
        aquaticExpansion$passiveMovement = active && !player.isPassenger() && !player.isSleeping()
                && awaitingPositionFromClient == null && !player.isChangingDimension();
        if (active) {
            clientIsFloating = false;
        }
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;absMoveTo(DDDFF)V"))
    private void aquaticExpansion$keepPassiveMovement(ServerPlayer actor, double x, double y, double z,
                                                     float yaw, float pitch) {
        if (!aquaticExpansion$passiveMovement || awaitingPositionFromClient != null || actor.isChangingDimension()) {
            actor.absMoveTo(x, y, z, yaw, pitch);
            return;
        }
        // Vanilla restores the position supplied by the client here. During a bout the
        // normal server travel tick supplies the position, with only active input removed.
        actor.doCheckFallDamage(actor.getX() - x, actor.getY() - y, actor.getZ() - z, actor.onGround());
        actor.serverLevel().getChunkSource().move(actor);
        resetPosition();
    }

    @Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$receiveRotationOnly(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        if (!aquaticExpansion$restrictPacket() || awaitingPositionFromClient != null) {
            return;
        }
        double x = packet.getX(player.getX());
        double y = packet.getY(player.getY());
        double z = packet.getZ(player.getZ());
        float yaw = packet.getYRot(player.getYRot());
        float pitch = packet.getXRot(player.getXRot());
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !Float.isFinite(yaw) || !Float.isFinite(pitch)) {
            return; // Preserve vanilla's invalid-packet handling.
        }
        if (packet.hasRotation()) {
            player.setYRot(Mth.wrapDegrees(yaw));
            player.setXRot(Mth.wrapDegrees(pitch));
        }
        if (!player.isPassenger() && packet.hasPosition() && player.distanceToSqr(x, y, z) > 0.49D
                && tickCount - aquaticExpansion$lastCorrection >= 8) {
            aquaticExpansion$lastCorrection = tickCount;
            // Vanilla takes absolute target angles and subtracts the current angles for relative fields.
            teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot(),
                    Set.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT));
        }
        ci.cancel();
    }

    @Inject(method = {"handlePlayerInput", "handleMoveVehicle", "handlePaddleBoat", "handlePlayerAbilities"},
            at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$blockMovementControl(CallbackInfo ci) {
        if (aquaticExpansion$restrictPacket()) {
            ci.cancel();
        }
    }

    @Inject(method = "handlePlayerCommand", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$blockActiveCommand(ServerboundPlayerCommandPacket packet, CallbackInfo ci) {
        if (aquaticExpansion$restrictPacket()) {
            switch (packet.getAction()) {
                case START_SPRINTING, PRESS_SHIFT_KEY, START_RIDING_JUMP, START_FALL_FLYING -> ci.cancel();
                default -> { }
            }
        }
    }

    @Inject(method = "handlePlayerAction", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$blockHandAction(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        if (aquaticExpansion$restrictPacket()) {
            switch (packet.getAction()) {
                case DROP_ITEM, DROP_ALL_ITEMS, SWAP_ITEM_WITH_OFFHAND, RELEASE_USE_ITEM -> ci.cancel();
                default -> { }
            }
        }
    }

    @Unique
    private boolean aquaticExpansion$restrictPacket() {
        // Let vanilla queue the original packet when first invoked on the network thread.
        return player.serverLevel().getServer().isSameThread() && Paralysis.isActive(player);
    }
}
