package aquaticexpansion.client.renderer;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.MackerelModel;
import aquaticexpansion.entity.fish.Mackerel;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
public final class MackerelRenderer extends MobRenderer<Mackerel, MackerelModel> {
    private static final float MODEL_SCALE = 0.65F;
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "textures/entity/mackerel.png");

    private MackerelRenderer(EntityRendererProvider.Context context) {
        super(context, new MackerelModel(context.bakeLayer(MackerelModel.LAYER)), 0.3F);
    }

    @SubscribeEvent
    public static void registerLayer(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(MackerelModel.LAYER, MackerelModel::createBodyLayer);
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.MACKEREL.get(), MackerelRenderer::new);
    }

    @Override
    protected void setupRotations(Mackerel fish, PoseStack stack, float age, float yaw, float partialTick, float scale) {
        super.setupRotations(fish, stack, age, yaw, partialTick, scale);
        MarineSwimRenderPose.applyPitch(fish, stack, partialTick);
    }

    @Override
    protected void scale(Mackerel fish, PoseStack stack, float partialTick) {
        float size = MODEL_SCALE * fish.getAgeScale();
        stack.scale(size, size, size);
    }

    @Override
    public ResourceLocation getTextureLocation(Mackerel fish) {
        return TEXTURE;
    }
}
