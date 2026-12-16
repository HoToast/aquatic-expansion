package aquaticexpansion.client.renderer;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.ReefFishArt;
import aquaticexpansion.client.model.ReefFishModel;
import aquaticexpansion.entity.fish.AbstractBreedableMarineFish;
import aquaticexpansion.entity.fish.AbstractBreedableMarineFish.Motion;
import aquaticexpansion.entity.fish.Grouper;
import aquaticexpansion.entity.fish.MarineAngelfish;
import aquaticexpansion.entity.fish.Parrotfish;
import aquaticexpansion.entity.fish.SeaBream;
import aquaticexpansion.entity.fish.Sturgeon;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ReefFishRenderer extends MobRenderer<AbstractBreedableMarineFish, ReefFishModel> {
    private static final float STURGEON_HALF_FIN_SPAN = 0.2284F;
    private static final String JUVENILE = "_juvenile";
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
        for (String variant : models.keySet()) {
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
                new ReefFishRenderer(context, "grouper", Grouper.VARIANTS, 0.35F, 0.7F));
        event.registerEntityRenderer(ModEntityTypes.SEA_BREAM.get(), context ->
                new ReefFishRenderer(context, SeaBream.ID, SeaBream.VARIANTS, 0.24F, 1.0F));
        event.registerEntityRenderer(ModEntityTypes.PARROTFISH.get(), context ->
                new ReefFishRenderer(context, Parrotfish.ID, Parrotfish.VARIANTS, 0.23F, 1.0F));
        event.registerEntityRenderer(ModEntityTypes.STURGEON.get(), context ->
                new ReefFishRenderer(context, Sturgeon.ID, List.of("default"), 0.38F, 1.0F));
    }

    private static ModelLayerLocation layer(String species, String variant) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
                species + "/" + variant), "main");
    }

    private static Map<String, ReefFishModel> bakeModels(EntityRendererProvider.Context context,
                                                        String species, List<String> variants) {
        Map<String, ReefFishModel> models = new HashMap<>();
        if (species.equals(SeaBream.ID)) {
            var shared = ReefFishModel.perFace(species, "default", "mesh",
                    ReefFishArt.loadAnimations(species, "default", Motion.class));
            variants.forEach(variant -> models.put(variant, shared));
            return models;
        }
        for (String variant : variants) {
            var animations = ReefFishArt.loadAnimations(species, variant, Motion.class);
            String meshName = species.equals(Sturgeon.ID) ? "mesh" : variant;
            models.put(variant, usesPerFaceMesh(species, variant)
                    ? ReefFishModel.perFace(species, variant, meshName, animations)
                    : new ReefFishModel(context.bakeLayer(layer(species, variant)), variant, animations));
            if (species.equals("marine_angelfish") && MarineAngelfish.VARIANTS.contains(variant)) {
                // Juveniles share the adult animation and stranding keys. getAgeScale() handles age.
                String juvenile = variant + JUVENILE;
                models.put(juvenile, ReefFishModel.perFace(species, variant, juvenile, animations));
            }
        }
        return models;
    }

    private static boolean usesPerFaceMesh(String species, String variant) {
        return species.equals("grouper") || species.equals(Parrotfish.ID) || species.equals(Sturgeon.ID)
                || species.equals("marine_angelfish") && variant.equals("emperor");
    }

    @Override
    protected void setupRotations(AbstractBreedableMarineFish fish, PoseStack stack, float age, float yaw, float partialTick, float scale) {
        if (fish instanceof Parrotfish && fish.motion() == Motion.FORAGE) {
            super.setupRotations(fish, stack, age, Mth.rotLerp(partialTick, fish.yRotO, fish.getYRot()), partialTick, scale);
            float pivot = fish.getBbHeight() * 0.5F;
            stack.translate(0.0F, pivot, 0.0F);
            MarineSwimRenderPose.applyPitch(fish, stack, partialTick, 85.0F);
            stack.translate(0.0F, -pivot, 0.0F);
        } else {
            super.setupRotations(fish, stack, age, yaw, partialTick, scale);
            if (fish instanceof Sturgeon && fish.isAlive() && fish.isStranded() && !fish.isInWater()) {
                stack.translate(0.0F, STURGEON_HALF_FIN_SPAN * fish.getAgeScale(), 0.0F);
                stack.mulPose(Axis.ZP.rotationDegrees(90.0F));
            }
        }
    }

    @Override
    public void render(AbstractBreedableMarineFish fish, float yaw, float partialTick, PoseStack stack,
                       MultiBufferSource buffers, int light) {
        model = models.get(appearanceId(fish));
        super.render(fish, yaw, partialTick, stack, buffers, light);
    }

    @Override
    protected void scale(AbstractBreedableMarineFish fish, PoseStack stack, float partialTick) {
        float scale = modelScale * fish.getAgeScale();
        stack.scale(scale, scale, scale);
    }

    @Override
    public ResourceLocation getTextureLocation(AbstractBreedableMarineFish fish) {
        return textures.get(appearanceId(fish));
    }

    private static String appearanceId(AbstractBreedableMarineFish fish) {
        if (fish instanceof MarineAngelfish angelfish) {
            String appearance = angelfish.appearanceId();
            return angelfish.isBaby() && MarineAngelfish.VARIANTS.contains(appearance)
                    ? appearance + JUVENILE : appearance;
        }
        return fish.variantId();
    }
}
