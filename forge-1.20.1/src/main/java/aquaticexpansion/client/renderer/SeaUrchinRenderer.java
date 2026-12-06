package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.ReefFishArt;
import aquaticexpansion.client.model.SeaUrchinModel;
import aquaticexpansion.entity.fish.SeaUrchin;
import aquaticexpansion.entity.fish.SeaUrchin.Motion;
import aquaticexpansion.item.SeaUrchinBucketItem;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SeaUrchinRenderer extends MobRenderer<SeaUrchin, SeaUrchinModel> {
    private static final String VARIANT = "default";
    private static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, SeaUrchin.ID + "/" + VARIANT), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            AquaticExpansion.MOD_ID, "textures/entity/sea_urchin/default.png");
    private static final ResourceLocation URCHIN_FILL = ResourceLocation.fromNamespaceAndPath(
            AquaticExpansion.MOD_ID, "urchin_fill");

    private SeaUrchinRenderer(EntityRendererProvider.Context context) {
        super(context, new SeaUrchinModel(context.bakeLayer(LAYER),
                ReefFishArt.loadAnimations(SeaUrchin.ID, VARIANT, Motion.class)), 0.20F);
    }

    @SubscribeEvent
    public static void registerLayer(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, () -> ReefFishArt.loadLayers(SeaUrchin.ID).get(VARIANT));
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.SEA_URCHIN.get(), SeaUrchinRenderer::new);
    }

    @SubscribeEvent
    public static void registerBucketProperty(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(ModItems.SEA_URCHIN_BUCKET.get(), URCHIN_FILL,
                (stack, level, holder, seed) -> SeaUrchinBucketItem.fillFraction(stack)));
    }

    @Override
    protected void scale(SeaUrchin urchin, PoseStack stack, float partialTick) {
        stack.scale(1.6F, 1.6F, 1.6F);
    }

    @Override
    public ResourceLocation getTextureLocation(SeaUrchin urchin) {
        return TEXTURE;
    }
}
