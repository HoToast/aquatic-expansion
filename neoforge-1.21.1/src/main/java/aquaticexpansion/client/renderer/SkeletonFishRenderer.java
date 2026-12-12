package aquaticexpansion.client.renderer;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.SkeletonFishModel;
import aquaticexpansion.entity.monster.SkeletonFish;
import aquaticexpansion.registry.ModEntityTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
public final class SkeletonFishRenderer extends MobRenderer<SkeletonFish, SkeletonFishModel> {
    private static final ResourceLocation TEXTURE = texture("default");
    private static final RenderType EYES = RenderType.eyes(texture("eyes"));

    private SkeletonFishRenderer(EntityRendererProvider.Context context) {
        super(context, new SkeletonFishModel(), 0.3F);
        addLayer(new EyesLayer<>(this) {
            @Override public RenderType renderType() { return EYES; }
        });
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "textures/entity/" + SkeletonFish.ID + "/" + name + ".png");
    }

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.SKELETON_FISH.get(), SkeletonFishRenderer::new);
    }

    @Override protected float getFlipDegrees(SkeletonFish fish) { return 0; }
    @Override public ResourceLocation getTextureLocation(SkeletonFish fish) { return TEXTURE; }
}
