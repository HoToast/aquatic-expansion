package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.BarracudaModel;
import aquaticexpansion.client.model.BarracudaModel.Clip;
import aquaticexpansion.client.model.ReefFishArt;
import aquaticexpansion.entity.fish.Barracuda;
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
public final class BarracudaRenderer extends MobRenderer<Barracuda, BarracudaModel> {
    private static final String VARIANT = "default";
    private static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, Barracuda.ID + "/" + VARIANT), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            AquaticExpansion.MOD_ID, "textures/entity/barracuda/default.png");

    private BarracudaRenderer(EntityRendererProvider.Context context) {
        super(context, new BarracudaModel(context.bakeLayer(LAYER),
                ReefFishArt.loadAnimations(Barracuda.ID, VARIANT, Clip.class)), 0.35F);
    }

    @SubscribeEvent
    public static void registerLayer(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, () -> ReefFishArt.loadLayers(Barracuda.ID).get(VARIANT));
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.BARRACUDA.get(), BarracudaRenderer::new);
    }

    @Override
    protected void setupRotations(Barracuda fish, PoseStack stack, float age, float yaw, float partialTick) {
        super.setupRotations(fish, stack, age, yaw, partialTick);
        MarineSwimRenderPose.applyPitch(fish, stack, partialTick);
    }

    @Override
    public ResourceLocation getTextureLocation(Barracuda fish) {
        return TEXTURE;
    }
}
