package aquaticexpansion.mixin;

import aquaticexpansion.entity.fish.PelagicDepth;
import javax.annotation.Nullable;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.world.entity.animal.Dolphin$DolphinSwimToTreasureGoal")
abstract class DolphinTreasureGoalMixin {
    // Treasure guidance is uninterruptible. Keep its horizontal route, destination and feeding state.
    @Nullable
    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/util/DefaultRandomPos;getPosTowards("
                    + "Lnet/minecraft/world/entity/PathfinderMob;IILnet/minecraft/world/phys/Vec3;D)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 aquaticExpansion$preferUpperWater(PathfinderMob dolphin, int horizontal, int vertical,
            Vec3 treasure, double angle) {
        return PelagicDepth.cruiseTarget(dolphin,
                DefaultRandomPos.getPosTowards(dolphin, horizontal, vertical, treasure, angle));
    }
}
