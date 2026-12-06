package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.ReefFishArt;
import aquaticexpansion.client.model.TigerSharkModel;
import aquaticexpansion.client.model.TigerSharkModel.Clip;
import aquaticexpansion.entity.fish.AbstractMarinePredator.Motion;
import aquaticexpansion.entity.fish.BlacktipReefShark;
import aquaticexpansion.entity.fish.TigerShark;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class TigerSharkRenderer extends MobRenderer<TigerShark, TigerSharkModel> {
    private static final String VARIANT = "default";
    private static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, TigerShark.ID + "/" + VARIANT), "main");
    private final boolean useFallback;
    private final ResourceLocation texture;

    public TigerSharkRenderer(EntityRendererProvider.Context context) {
        this(context, !hasTigerArt());
    }

    private TigerSharkRenderer(EntityRendererProvider.Context context, boolean useFallback) {
        super(context, new TigerSharkModel(context.bakeLayer(LAYER), loadAnimations(useFallback)), 0.7F);
        this.useFallback = useFallback;
        texture = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
                texturePath(useFallback ? BlacktipReefShark.ID : TigerShark.ID));
    }

    private static String texturePath(String species) {
        return "textures/entity/" + species + "/" + VARIANT + ".png";
    }

    private static boolean hasTigerArt() {
        return ReefFishArt.hasResource("models/entity/" + TigerShark.ID + "/model-parts.json")
                && ReefFishArt.hasResource(texturePath(TigerShark.ID));
    }

    private static Map<Clip, AnimationDefinition> loadAnimations(boolean useFallback) {
        Map<Clip, AnimationDefinition> clips = new EnumMap<>(Clip.class);
        if (useFallback) {
            var shark = ReefFishArt.loadAnimations(BlacktipReefShark.ID, VARIANT, Motion.class);
            clips.put(Clip.SWIM, shark.get(Motion.SWIM));
            clips.put(Clip.CHASE, shark.get(Motion.PREDATE));
            var bite = ReefFishArt.loadAnimations(BlacktipReefShark.ID, "bite", Motion.class);
            clips.put(Clip.BITE, bite.get(Motion.BITE));
            return clips;
        }
        for (String file : new String[] {VARIANT, "bite", "hurt"}) {
            if (ReefFishArt.hasAnimations(TigerShark.ID, file)) {
                clips.putAll(ReefFishArt.loadAnimations(TigerShark.ID, file, Clip.class));
            }
        }
        return clips;
    }

    @SubscribeEvent
    public static void registerLayer(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, () ->
                ReefFishArt.loadLayers(hasTigerArt() ? TigerShark.ID : BlacktipReefShark.ID).get(VARIANT));
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.TIGER_SHARK.get(), TigerSharkRenderer::new);
    }

    @Override
    protected void scale(TigerShark shark, PoseStack stack, float partialTick) {
        if (useFallback) {
            stack.scale(1.5F, 1.5F, 1.5F);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(TigerShark shark) {
        return texture;
    }
}
