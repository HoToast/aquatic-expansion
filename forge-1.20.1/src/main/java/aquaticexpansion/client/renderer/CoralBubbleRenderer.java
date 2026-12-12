package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.CoralSwordClient;
import aquaticexpansion.entity.projectile.CoralBubbleProjectile;
import aquaticexpansion.entity.projectile.CoralWater;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CoralBubbleRenderer extends EntityRenderer<CoralBubbleProjectile> {
    private static final ResourceLocation BUBBLE = ResourceLocation.withDefaultNamespace("textures/particle/bubble.png");

    private CoralBubbleRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.CORAL_BUBBLE_COLUMN.get(), CoralBubbleRenderer::new);
    }

    @Override
    public ResourceLocation getTextureLocation(CoralBubbleProjectile projectile) {
        return BUBBLE;
    }

    @Override
    public void render(CoralBubbleProjectile projectile, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        var settings = CoralSwordClient.bubbles();
        if (settings == null || projectile.isRemoved()) return;
        Vec3 aim = projectile.getDeltaMovement().normalize();
        Vec3 right = (Math.abs(aim.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).cross(aim).normalize();
        Vec3 up = aim.cross(right);
        float age = Math.max(0, projectile.flightTicks() - 1 + partialTick);
        int count = settings.count();
        for (int burst = 0; burst < settings.bursts(); burst++) {
            double lag = burst * (double) settings.interval() * 0.32;
            if (lag > age) break;
            for (int i = 0; i < count; i++) {
                double angle = (i + burst * 0.61 + age * 0.15) * Math.PI * 2 / count;
                double radius = CoralBubbleProjectile.RADIUS * (0.18 + 0.76 * (i + 1.0) / count);
                Vec3 offset = aim.scale(-lag).add(right.scale(Math.cos(angle) * radius)).add(up.scale(Math.sin(angle) * radius));
                if (!CoralWater.isWet(projectile.level(), projectile.position().add(offset))) continue;
                pose.pushPose();
                pose.translate(offset.x, offset.y, offset.z);
                pose.mulPose(entityRenderDispatcher.cameraOrientation());
                quad(pose, buffers, 0.045F + 0.012F * (i % 3), light, 0.9F - 0.11F * burst);
                pose.popPose();
            }
        }
    }

    public static void quad(PoseStack stack, MultiBufferSource buffers, float size, int light, float opacity) {
        var vertices = buffers.getBuffer(RenderType.entityTranslucent(BUBBLE));
        var pose = stack.last();
        vertex(vertices, pose, -size, -size, 0, 1, light, opacity);
        vertex(vertices, pose, size, -size, 1, 1, light, opacity);
        vertex(vertices, pose, size, size, 1, 0, light, opacity);
        vertex(vertices, pose, -size, size, 0, 0, light, opacity);
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose pose, float x, float y, float u, float v,
                               int light, float alpha) {
        vertices.vertex(pose.pose(), x, y, 0).color(0.67F, 0.92F, 1.0F, alpha).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), 0, 0, 1).endVertex();
    }
}
