package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.LionfishModel;
import aquaticexpansion.client.model.LionfishModel.Clip;
import aquaticexpansion.client.model.ReefFishArt;
import aquaticexpansion.entity.fish.Lionfish;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LionfishRenderer extends MobRenderer<Lionfish, LionfishModel> {
    private static final String VARIANT = "default";
    private static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, Lionfish.ID + "/" + VARIANT), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            AquaticExpansion.MOD_ID, "textures/entity/lionfish/default.png");

    private LionfishRenderer(EntityRendererProvider.Context context) {
        super(context, new LionfishModel(context.bakeLayer(LAYER),
                ReefFishArt.loadAnimations(Lionfish.ID, VARIANT, Clip.class)), 0.3F);
    }

    @SubscribeEvent
    public static void registerLayer(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, () -> ReefFishArt.loadLayers(Lionfish.ID).get(VARIANT));
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.LIONFISH.get(), LionfishRenderer::new);
    }

    @Override
    protected void scale(Lionfish fish, PoseStack stack, float partialTick) {
        float scale = 0.93F * fish.getScale();
        stack.scale(scale, scale, scale);
    }

    @Override
    public ResourceLocation getTextureLocation(Lionfish fish) {
        return TEXTURE;
    }
}
