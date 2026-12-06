package aquaticexpansion.client.renderer;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.CuttlefishModel;
import aquaticexpansion.client.model.CuttlefishModel.Clip;
import aquaticexpansion.client.model.ReefFishArt;
import aquaticexpansion.entity.fish.Cuttlefish;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CuttlefishRenderer extends MobRenderer<Cuttlefish, CuttlefishModel> {
    private static final String VARIANT = "default";
    private static final float MODEL_SCALE = 1.06F * Cuttlefish.SIZE_SCALE;
    private static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, Cuttlefish.ID + "/" + VARIANT), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            AquaticExpansion.MOD_ID, "textures/entity/cuttlefish/default.png");

    private CuttlefishRenderer(EntityRendererProvider.Context context) {
        super(context, new CuttlefishModel(context.bakeLayer(LAYER),
                ReefFishArt.loadAnimations(Cuttlefish.ID, VARIANT, Clip.class)), 0.2F);
    }

    @SubscribeEvent
    public static void registerLayer(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, () -> ReefFishArt.loadLayers(Cuttlefish.ID).get(VARIANT));
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.CUTTLEFISH.get(), CuttlefishRenderer::new);
    }

    @Override
    protected void scale(Cuttlefish fish, PoseStack stack, float partialTick) {
        float scale = MODEL_SCALE * fish.getScale();
        stack.scale(scale, scale, scale);
    }

    @Override
    public ResourceLocation getTextureLocation(Cuttlefish fish) {
        return TEXTURE;
    }
}
