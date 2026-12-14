package aquaticexpansion.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.SalmonRenderer;
import net.minecraft.world.entity.animal.Salmon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SalmonRenderer.class)
abstract class SalmonRendererMixin {
    @Inject(method = "setupRotations(Lnet/minecraft/world/entity/animal/Salmon;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At("HEAD"))
    private void aquaticExpansion$scaleYoung(Salmon fish, PoseStack pose, float age, float yaw,
                                            float partialTick, float scale, CallbackInfo callback) {
        float size = fish.getAgeScale();
        pose.scale(size, size, size);
    }
}
