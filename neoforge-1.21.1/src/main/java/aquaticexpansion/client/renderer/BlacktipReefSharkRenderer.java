package aquaticexpansion.client.renderer;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.BlacktipReefSharkModel;
import aquaticexpansion.client.model.ReefFishArt;
import aquaticexpansion.entity.fish.AbstractMarinePredator.Motion;
import aquaticexpansion.entity.fish.BlacktipReefShark;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class BlacktipReefSharkRenderer extends MobRenderer<BlacktipReefShark, BlacktipReefSharkModel> {
    private static final String VARIANT = "default";
    private static final float MODEL_SCALE = 1.06F;
    private static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, BlacktipReefShark.ID + "/" + VARIANT), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
            "textures/entity/" + BlacktipReefShark.ID + "/" + VARIANT + ".png");

    public BlacktipReefSharkRenderer(EntityRendererProvider.Context context) {
        super(context, new BlacktipReefSharkModel(context.bakeLayer(LAYER), loadAnimations()), 0.55F);
    }

    private static Map<Motion, AnimationDefinition> loadAnimations() {
        var animations = ReefFishArt.loadAnimations(BlacktipReefShark.ID, VARIANT, Motion.class);
        animations.putAll(ReefFishArt.loadAnimations(BlacktipReefShark.ID, "bite", Motion.class));
        return animations;
    }

    @SubscribeEvent
    public static void registerLayer(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, () -> ReefFishArt.loadLayers(BlacktipReefShark.ID).get(VARIANT));
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.BLACKTIP_REEF_SHARK.get(), BlacktipReefSharkRenderer::new);
    }

    @Override
    protected void scale(BlacktipReefShark shark, PoseStack stack, float partialTick) {
        stack.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
    }

    @Override
    public ResourceLocation getTextureLocation(BlacktipReefShark shark) {
        return TEXTURE;
    }
}
