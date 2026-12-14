package aquaticexpansion.client.renderer;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.PelagicFishModel;
import aquaticexpansion.client.model.ReefFishArt;
import aquaticexpansion.entity.fish.AbstractMarineFish;
import aquaticexpansion.entity.fish.AntarcticToothfish;
import aquaticexpansion.entity.fish.Sailfish;
import aquaticexpansion.entity.fish.SkipjackTuna;
import aquaticexpansion.entity.fish.Tuna;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PelagicFishRenderer extends MobRenderer<AbstractMarineFish, PelagicFishModel> {
    private final ResourceLocation texture;

    private PelagicFishRenderer(EntityRendererProvider.Context context, String species, float shadow) {
        super(context, createModel(context, species), shadow);
        texture = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
                "textures/entity/" + species + "/default.png");
    }

    private static PelagicFishModel createModel(EntityRendererProvider.Context context, String species) {
        var clips = ReefFishArt.loadAnimations(species, "default", PelagicFishModel.Clip.class);
        if (PelagicFishModel.TUNA_ART.equals(species)) {
            clips.putAll(ReefFishArt.loadAnimations(species, "turn", PelagicFishModel.Clip.class));
        }
        return SkipjackTuna.ID.equals(species) || PelagicFishModel.TUNA_ART.equals(species)
                ? PelagicFishModel.perFace(species, clips) : new PelagicFishModel(context.bakeLayer(layer(species)), clips);
    }

    private static ModelLayerLocation layer(String species) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, species), "main");
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (String species : new String[] {Sailfish.ID, AntarcticToothfish.ID}) {
            event.registerLayerDefinition(layer(species), () -> ReefFishArt.loadLayers(species).get("default"));
        }
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.SKIPJACK_TUNA.get(),
                context -> new PelagicFishRenderer(context, SkipjackTuna.ID, 0.35F));
        event.registerEntityRenderer(ModEntityTypes.SAILFISH.get(),
                context -> new PelagicFishRenderer(context, Sailfish.ID, 0.5F));
        event.registerEntityRenderer(ModEntityTypes.TUNA.get(),
                context -> new PelagicFishRenderer(context, PelagicFishModel.TUNA_ART, 0.5F));
        event.registerEntityRenderer(ModEntityTypes.ANTARCTIC_TOOTHFISH.get(),
                context -> new PelagicFishRenderer(context, AntarcticToothfish.ID, 0.45F));
    }

    @Override
    protected void setupRotations(AbstractMarineFish fish, PoseStack stack, float age, float yaw, float partialTick, float scale) {
        super.setupRotations(fish, stack, age, yaw, partialTick, scale);
        if (fish instanceof SkipjackTuna || fish instanceof Sailfish || fish instanceof Tuna) {
            MarineSwimRenderPose.applyPitch(fish, stack, partialTick);
        }
    }

    @Override
    protected void scale(AbstractMarineFish fish, PoseStack stack, float partialTick) {
        if (fish instanceof SkipjackTuna) {
            float size = fish.getAgeScale();
            stack.scale(size, size, size);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(AbstractMarineFish fish) {
        return texture;
    }
}
