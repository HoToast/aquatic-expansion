package aquaticexpansion.mixin;

import aquaticexpansion.trident.RiptideWave;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Entity.class)
abstract class TridentRiptideMovementMixin {
    @Shadow
    private Vec3 collide(Vec3 requested) {
        throw new AssertionError();
    }

    @Redirect(method = "move", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 aquaticExpansion$afterCollisionSolve(Entity mover, Vec3 requested, MoverType moverType, Vec3 movement) {
        Vec3 actual = collide(requested);
        if (moverType == MoverType.SELF && mover instanceof Player player && player.level() instanceof ServerLevel) {
            RiptideWave.check(player, requested, actual);
        }
        return actual;
    }
}
