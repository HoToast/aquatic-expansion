package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.HumpheadWrasseModel;
import aquaticexpansion.entity.fish.HumpheadWrasse;
import aquaticexpansion.registry.ModEntityTypes;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HumpheadWrasseRenderer extends MobRenderer<HumpheadWrasse, HumpheadWrasseModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
            "textures/entity/" + HumpheadWrasse.ID + "/default.png");

    private HumpheadWrasseRenderer(EntityRendererProvider.Context context) {
        super(context, new HumpheadWrasseModel(), 0.45F);
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.HUMPHEAD_WRASSE.get(), HumpheadWrasseRenderer::new);
    }

    @Override
    public ResourceLocation getTextureLocation(HumpheadWrasse fish) {
        return TEXTURE;
    }
}
