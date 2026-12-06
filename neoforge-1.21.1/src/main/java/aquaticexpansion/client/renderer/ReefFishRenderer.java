package aquaticexpansion.client.renderer;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.ReefFishArt;
import aquaticexpansion.client.model.ReefFishModel;
import aquaticexpansion.entity.fish.AbstractBreedableMarineFish;
import aquaticexpansion.entity.fish.AbstractBreedableMarineFish.Motion;
import aquaticexpansion.entity.fish.Grouper;
import aquaticexpansion.entity.fish.MarineAngelfish;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ReefFishRenderer extends MobRenderer<AbstractBreedableMarineFish, ReefFishModel> {
    private static final List<String> ANGELFISH_APPEARANCES = Stream.concat(
            MarineAngelfish.VARIANTS.stream(), Stream.of(MarineAngelfish.PATCHOULI_APPEARANCE)).toList();
    private final Map<String, ReefFishModel> models;
    private final Map<String, ResourceLocation> textures;
    private final float modelScale;

    private ReefFishRenderer(EntityRendererProvider.Context context, String species, List<String> variants,
                             float shadow, float modelScale) {
        this(context, species, variants, bakeModels(context, species, variants), shadow, modelScale);
    }

    private ReefFishRenderer(EntityRendererProvider.Context context, String species, List<String> variants,
                             Map<String, ReefFishModel> models, float shadow, float modelScale) {
        super(context, models.get(variants.get(0)), shadow);
        this.models = models;
        this.modelScale = modelScale;
        textures = new HashMap<>();
        for (String variant : variants) {
            textures.put(variant, ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
                    "textures/entity/" + species + "/" + variant + ".png"));
        }
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        registerLayers(event, "marine_angelfish");
    }

    private static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event, String species) {
        ReefFishArt.loadLayers(species).forEach((variant, definition) ->
                event.registerLayerDefinition(layer(species, variant), () -> definition));
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.MARINE_ANGELFISH.get(), context ->
                new ReefFishRenderer(context, "marine_angelfish", ANGELFISH_APPEARANCES, 0.25F, 0.8075F));
        event.registerEntityRenderer(ModEntityTypes.GROUPER.get(), context ->
                new ReefFishRenderer(context, "grouper", Grouper.VARIANTS, 0.35F, 0.76F));
    }

    private static ModelLayerLocation layer(String species, String variant) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
                species + "/" + variant), "main");
    }

    private static Map<String, ReefFishModel> bakeModels(EntityRendererProvider.Context context,
                                                        String species, List<String> variants) {
        Map<String, ReefFishModel> models = new HashMap<>();
        for (String variant : variants) {
            var animations = ReefFishArt.loadAnimations(species, variant, Motion.class);
            models.put(variant, usesPerFaceMesh(species, variant)
                    ? ReefFishModel.perFace(species, variant, animations)
                    : new ReefFishModel(context.bakeLayer(layer(species, variant)), variant, animations));
        }
        return models;
    }

    private static boolean usesPerFaceMesh(String species, String variant) {
        return species.equals("grouper") || species.equals("marine_angelfish") && variant.equals("emperor");
    }

    @Override
    public void render(AbstractBreedableMarineFish fish, float yaw, float partialTick, PoseStack stack,
                       MultiBufferSource buffers, int light) {
        model = models.get(appearanceId(fish));
        super.render(fish, yaw, partialTick, stack, buffers, light);
    }

    @Override
    protected void scale(AbstractBreedableMarineFish fish, PoseStack stack, float partialTick) {
        float scale = modelScale * fish.getScale();
        stack.scale(scale, scale, scale);
    }

    @Override
    public ResourceLocation getTextureLocation(AbstractBreedableMarineFish fish) {
        return textures.get(appearanceId(fish));
    }

    private static String appearanceId(AbstractBreedableMarineFish fish) {
        return fish instanceof MarineAngelfish angelfish ? angelfish.appearanceId() : fish.variantId();
    }
}
