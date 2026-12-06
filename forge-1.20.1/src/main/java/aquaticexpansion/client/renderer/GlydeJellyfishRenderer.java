package aquaticexpansion.client.renderer;

import aquaticexpansion.client.model.GlydeModel;
import aquaticexpansion.entity.projectile.GlydeJellyfish;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class GlydeJellyfishRenderer extends EntityRenderer<GlydeJellyfish> {
    private static final ResourceLocation TEXTURE = GlydeRenderer.texture(GlydeJellyfish.ID);
    private final GlydeModel<GlydeJellyfish> model;

    GlydeJellyfishRenderer(EntityRendererProvider.Context context) {
        super(context);
        model = new GlydeModel<>(context.bakeLayer(GlydeRenderer.layer(GlydeJellyfish.ID)), GlydeJellyfish.ID);
    }

    @Override
    public void render(GlydeJellyfish projectile, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        var velocity = projectile.getDeltaMovement();
        float heading = yaw;
        float pitch = projectile.getXRot();
        if (velocity.lengthSqr() > 1.0E-6) {
            heading = (float) (Mth.atan2(velocity.x, velocity.z) * Mth.RAD_TO_DEG);
            pitch = (float) (Mth.atan2(velocity.y, velocity.horizontalDistance()) * Mth.RAD_TO_DEG);
        }
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180.0F + heading));
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.scale(-1.0F, -1.0F, 1.0F);
        model.setupAnim(projectile, 0, 0, projectile.tickCount + partialTick, 0, 0);
        model.renderToBuffer(pose, buffers.getBuffer(model.renderType(TEXTURE)), light, OverlayTexture.NO_OVERLAY,
                1.0F, 1.0F, 1.0F, 1.0F);
        pose.popPose();
        super.render(projectile, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(GlydeJellyfish projectile) {
        return TEXTURE;
    }
}
