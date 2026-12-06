package aquaticexpansion.client.renderer;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.ShortfinMakoSharkModel;
import aquaticexpansion.entity.fish.AbstractMarinePredator.Motion;
import aquaticexpansion.entity.fish.ShortfinMakoShark;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
public final class ShortfinMakoSharkRenderer extends MobRenderer<ShortfinMakoShark, ShortfinMakoSharkModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
            "textures/entity/" + ShortfinMakoShark.ID + "/default.png");

    private ShortfinMakoSharkRenderer(EntityRendererProvider.Context context) {
        super(context, new ShortfinMakoSharkModel(), 0.65F);
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.SHORTFIN_MAKO_SHARK.get(), ShortfinMakoSharkRenderer::new);
    }

    @Override
    protected void setupRotations(ShortfinMakoShark shark, PoseStack stack, float age, float yaw, float partialTick, float scale) {
        super.setupRotations(shark, stack, age, yaw, partialTick, scale);
        if (shark.motion() != Motion.BREACH) {
            MarineSwimRenderPose.applyPitch(shark, stack, partialTick);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(ShortfinMakoShark shark) {
        return TEXTURE;
    }
}
