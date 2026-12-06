package aquaticexpansion.client.renderer;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.GlydeModel;
import aquaticexpansion.client.model.ReefFishArt;
import aquaticexpansion.entity.monster.Glyde;
import aquaticexpansion.entity.projectile.GlydeJellyfish;
import aquaticexpansion.registry.ModEntityTypes;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class GlydeRenderer extends MobRenderer<Glyde, GlydeModel<Glyde>> {
    private static final ResourceLocation TEXTURE = texture(Glyde.ID);

    private GlydeRenderer(EntityRendererProvider.Context context) {
        super(context, new GlydeModel<>(context.bakeLayer(layer(Glyde.ID)), Glyde.ID), 0.45F);
    }

    static ModelLayerLocation layer(String species) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, species + "/default"), "main");
    }

    static ResourceLocation texture(String species) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "textures/entity/" + species + "/default.png");
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (String species : new String[]{Glyde.ID, GlydeJellyfish.ID}) {
            event.registerLayerDefinition(layer(species), () -> ReefFishArt.loadLayers(species).get("default"));
        }
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.GLYDE.get(), GlydeRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.GLYDE_JELLYFISH.get(), GlydeJellyfishRenderer::new);
    }

    @Override
    public ResourceLocation getTextureLocation(Glyde entity) {
        return TEXTURE;
    }

    @Override
    protected float getFlipDegrees(Glyde entity) {
        return 0.0F;
    }
}
