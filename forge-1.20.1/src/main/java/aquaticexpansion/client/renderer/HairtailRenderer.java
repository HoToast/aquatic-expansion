package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.HairtailModel;
import aquaticexpansion.entity.fish.Hairtail;
import aquaticexpansion.registry.ModEntityTypes;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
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
