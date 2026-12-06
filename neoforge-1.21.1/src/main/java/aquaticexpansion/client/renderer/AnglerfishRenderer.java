package aquaticexpansion.client.renderer;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.AnglerfishModel;
import aquaticexpansion.entity.fish.Anglerfish;
import aquaticexpansion.registry.ModEntityTypes;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
public final class AnglerfishRenderer extends MobRenderer<Anglerfish, AnglerfishModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            AquaticExpansion.MOD_ID, "textures/entity/anglerfish/default.png");

    private AnglerfishRenderer(EntityRendererProvider.Context context) {
        super(context, new AnglerfishModel(), 0.3F);
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.ANGLERFISH.get(), AnglerfishRenderer::new);
    }

    @Override
    public ResourceLocation getTextureLocation(Anglerfish fish) {
        return TEXTURE;
    }
}
