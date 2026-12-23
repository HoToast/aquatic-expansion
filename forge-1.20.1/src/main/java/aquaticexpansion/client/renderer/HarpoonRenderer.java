package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.ReefFishArt;
import aquaticexpansion.client.model.SteelHarpoonModel;
import aquaticexpansion.entity.projectile.HarpoonProjectile;
import aquaticexpansion.item.HarpoonVariant;
import aquaticexpansion.mako.SteelHarpoon;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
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
public final class HarpoonRenderer extends EntityRenderer<HarpoonProjectile> {
    private final Map<HarpoonVariant, ModelPart> models = new EnumMap<>(HarpoonVariant.class);
    private final Map<HarpoonVariant, ResourceLocation> textures = new EnumMap<>(HarpoonVariant.class);

    public HarpoonRenderer(EntityRendererProvider.Context context) {
        super(context);
        for (HarpoonVariant variant : HarpoonVariant.values()) {
            models.put(variant, context.bakeLayer(layer(variant)));
            textures.put(variant, texture(variant));
        }
    }

    @Override
    public void render(HarpoonProjectile harpoon, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180.0F + Mth.rotLerp(partialTick, harpoon.yRotO, harpoon.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.rotLerp(partialTick, harpoon.xRotO, harpoon.getXRot())));
        pose.scale(-1.0F, -1.0F, 1.0F);
        // Local -Z points forward. Offset the centered model so its tip leads the collision point by 2 px.
        double tipLength = harpoon.variant() == HarpoonVariant.BAMBOO ? 12.5 : 13.5;
        pose.translate(0.0, 0.0, (tipLength - 2.0) / 16.0);
        models.get(harpoon.variant()).render(pose, buffers.getBuffer(RenderType.entityCutout(getTextureLocation(harpoon))),
                light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(harpoon, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(HarpoonProjectile harpoon) {
        return textures.get(harpoon.variant());
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        var layers = ReefFishArt.hasResource("models/entity/harpoon/model-parts.json")
                ? ReefFishArt.loadLayers(HarpoonProjectile.ID) : Map.<String, LayerDefinition>of();
        LayerDefinition empty = LayerDefinition.create(new MeshDefinition(), 1, 1);
        for (HarpoonVariant variant : HarpoonVariant.values()) {
            event.registerLayerDefinition(layer(variant), () -> layers.getOrDefault(variant.id(), empty));
        }
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.HARPOON.get(), HarpoonRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.STEEL_HARPOON.get(), SteelRenderer::new);
    }

    static ResourceLocation texture(HarpoonVariant variant) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
                "textures/entity/harpoon/" + variant.id() + ".png");
    }

    static ModelLayerLocation layer(HarpoonVariant variant) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
                "harpoon/" + variant.id()), "main");
    }

    private static final class SteelRenderer extends EntityRenderer<SteelHarpoon> {
        private final SteelHarpoonModel shaft = new SteelHarpoonModel();

        SteelRenderer(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override public ResourceLocation getTextureLocation(SteelHarpoon bolt) {
            return SteelHarpoonModel.TEXTURE;
        }

        @Override public void render(SteelHarpoon bolt, float yaw, float partial, PoseStack pose,
                                     MultiBufferSource buffers, int light) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180 + Mth.rotLerp(partial, bolt.yRotO, bolt.getYRot())));
            pose.mulPose(Axis.XP.rotationDegrees(Mth.rotLerp(partial, bolt.xRotO, bolt.getXRot())));
            pose.scale(-1, -1, 1);
            // Align the steel point with the projectile position, tail trailing behind.
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.mulPose(Axis.YP.rotationDegrees(68));
            shaft.render(pose, buffers.getBuffer(RenderType.entityCutout(getTextureLocation(bolt))), light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
            super.render(bolt, yaw, partial, pose, buffers, light);
        }
    }
}
