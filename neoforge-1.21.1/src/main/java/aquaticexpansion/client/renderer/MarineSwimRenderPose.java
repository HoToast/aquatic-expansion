package aquaticexpansion.client.renderer;

import aquaticexpansion.entity.fish.AbstractMarineFish;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

final class MarineSwimRenderPose {
    private static final float MAX_SWIM_PITCH = 45.0F;

    private MarineSwimRenderPose() {}

    static void applyPitch(AbstractMarineFish fish, PoseStack stack, float partialTick) {
        applyPitch(fish, stack, partialTick, MAX_SWIM_PITCH);
    }

    static void applyPitch(AbstractMarineFish fish, PoseStack stack, float partialTick, float maxPitch) {
        if (fish.isAlive() && fish.isInWater() && !fish.isStranded() && !fish.isNoAi()) {
            float pitch = Mth.lerp(partialTick, fish.xRotO, fish.getXRot());
            stack.mulPose(Axis.XP.rotationDegrees(-Mth.clamp(pitch, -maxPitch, maxPitch)));
        }
    }
}
