package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.ReefFishArt;
import aquaticexpansion.entity.projectile.DragonFangArrow;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DragonFangArrowRenderer extends EntityRenderer<DragonFangArrow> {
    private static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, DragonFangArrow.ID), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
            "textures/entity/dragon_fang_arrow/default.png");
    private final ModelPart model;

    private DragonFangArrowRenderer(EntityRendererProvider.Context context) {
        super(context);
        model = context.bakeLayer(LAYER);
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        var layer = ReefFishArt.loadLayers(DragonFangArrow.ID).get("default");
        event.registerLayerDefinition(LAYER, () -> layer);
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.DRAGON_FANG_ARROW.get(), DragonFangArrowRenderer::new);
    }

    @Override
    public void render(DragonFangArrow arrow, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180.0F + Mth.rotLerp(partialTick, arrow.yRotO, arrow.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.rotLerp(partialTick, arrow.xRotO, arrow.getXRot())));
        pose.scale(-1.0F, -1.0F, 1.0F);
        float shake = arrow.shakeTime - partialTick;
        if (shake > 0.0F) {
            pose.mulPose(Axis.YP.rotationDegrees(-Mth.sin(shake * 3.0F) * shake));
        }
        pose.translate(0.0, 0.0, 0.36);
        model.render(pose, buffers.getBuffer(RenderType.entityCutout(TEXTURE)), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(arrow, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(DragonFangArrow arrow) {
        return TEXTURE;
    }
}
