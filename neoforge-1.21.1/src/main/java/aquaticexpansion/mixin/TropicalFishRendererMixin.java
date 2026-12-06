package aquaticexpansion.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.TropicalFishRenderer;
import net.minecraft.world.entity.animal.TropicalFish;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TropicalFishRenderer.class)
abstract class TropicalFishRendererMixin {
    @Inject(method = "setupRotations(Lnet/minecraft/world/entity/animal/TropicalFish;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At("HEAD"))
    private void aquaticexpansion$scaleModel(TropicalFish fish, PoseStack poseStack, float ageInTicks, float yaw,
                                            float partialTick, float renderScale, CallbackInfo callback) {
        // Scale both base models, their patterns, and the vanilla out-of-water pose offsets.
        poseStack.scale(0.75F, 0.75F, 0.75F);
    }
}

