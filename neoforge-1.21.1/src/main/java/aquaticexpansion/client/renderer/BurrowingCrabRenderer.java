package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.BurrowingCrabModel;
import aquaticexpansion.entity.fish.BurrowingCrab;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
public final class BurrowingCrabRenderer extends MobRenderer<BurrowingCrab, BurrowingCrabModel> {
    private final ResourceLocation texture;
    private final float modelScale;

    private BurrowingCrabRenderer(EntityRendererProvider.Context context, String species, float modelScale) {
        super(context, new BurrowingCrabModel(species), 0.16F);
        texture = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "textures/entity/" + species + "/default.png");
        this.modelScale = modelScale;
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.SWIMMING_CRAB.get(), ctx -> new BurrowingCrabRenderer(ctx, "swimming_crab", 1.875F));
        event.registerEntityRenderer(ModEntityTypes.BROWN_CRAB.get(), ctx -> new BurrowingCrabRenderer(ctx, "brown_crab", 2.25F));
    }

    @Override
    protected void scale(BurrowingCrab crab, PoseStack pose, float partial) {
        float size = crab.getAgeScale() * modelScale;
        pose.scale(size, size, size);
    }

    @Override
    public ResourceLocation getTextureLocation(BurrowingCrab fish) {
        return texture;
    }
}
