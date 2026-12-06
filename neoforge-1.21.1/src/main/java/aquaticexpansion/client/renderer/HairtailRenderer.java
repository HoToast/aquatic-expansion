package aquaticexpansion.client.renderer;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.HairtailModel;
import aquaticexpansion.entity.fish.Hairtail;
import aquaticexpansion.registry.ModEntityTypes;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
public final class HairtailRenderer extends MobRenderer<Hairtail, HairtailModel> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "textures/entity/hairtail.png");

    private HairtailRenderer(EntityRendererProvider.Context context) {
        super(context, new HairtailModel(context.bakeLayer(HairtailModel.LAYER)), 0.2F);
    }

    @SubscribeEvent
    public static void registerLayer(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(HairtailModel.LAYER, HairtailModel::createBodyLayer);
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.HAIRTAIL.get(), HairtailRenderer::new);
    }

    @Override
    public ResourceLocation getTextureLocation(Hairtail fish) {
        return TEXTURE;
    }
}
