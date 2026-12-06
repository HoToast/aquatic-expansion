package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.KingCrabModel;
import aquaticexpansion.client.model.ReefFishArt;
import aquaticexpansion.entity.fish.KingCrab;
import aquaticexpansion.entity.fish.KingCrab.Motion;
import aquaticexpansion.registry.ModEntityTypes;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class KingCrabRenderer extends MobRenderer<KingCrab, KingCrabModel> {
    private static final String VARIANT = "default";
    private static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, KingCrab.ID + "/" + VARIANT), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            AquaticExpansion.MOD_ID, "textures/entity/king_crab/default.png");

    private KingCrabRenderer(EntityRendererProvider.Context context) {
        super(context, new KingCrabModel(context.bakeLayer(LAYER),
                ReefFishArt.loadAnimations(KingCrab.ID, VARIANT, Motion.class)), 0.35F);
    }

    @SubscribeEvent
    public static void registerLayer(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, () -> ReefFishArt.loadLayers(KingCrab.ID).get(VARIANT));
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.KING_CRAB.get(), KingCrabRenderer::new);
    }

    @Override
    public ResourceLocation getTextureLocation(KingCrab crab) {
        return TEXTURE;
    }
}
