package aquaticexpansion.client.renderer;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.GiantGrouperModel;
import aquaticexpansion.entity.fish.GiantGrouper;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
public final class GiantGrouperRenderer extends MobRenderer<GiantGrouper, GiantGrouperModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
            "textures/entity/giant_grouper/default.png");

    private GiantGrouperRenderer(EntityRendererProvider.Context context) {
        super(context, new GiantGrouperModel(), 0.50F);
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.GIANT_GROUPER.get(), GiantGrouperRenderer::new);
    }

    @Override
    protected void setupRotations(GiantGrouper fish, PoseStack stack, float age, float yaw, float partialTick, float scale) {
        // An almost stationary fish may keep an old body yaw while its mouth tracks a target.
        float facing = fish.isInWater() ? Mth.rotLerp(partialTick, fish.yRotO, fish.getYRot()) : yaw;
        super.setupRotations(fish, stack, age, facing, partialTick, scale);
    }

    @Override
    public ResourceLocation getTextureLocation(GiantGrouper fish) {
        return TEXTURE;
    }
}
