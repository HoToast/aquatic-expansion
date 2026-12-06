package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.CoelacanthModel;
import aquaticexpansion.entity.fish.Coelacanth;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CoelacanthRenderer extends MobRenderer<Coelacanth, CoelacanthModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
            "textures/entity/coelacanth/default.png");

    private CoelacanthRenderer(EntityRendererProvider.Context context) {
        super(context, new CoelacanthModel(), 0.40F);
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.COELACANTH.get(), CoelacanthRenderer::new);
    }

    @Override
    protected void setupRotations(Coelacanth fish, PoseStack stack, float age, float yaw, float partialTick) {
        float facing = fish.isInWater() ? Mth.rotLerp(partialTick, fish.yRotO, fish.getYRot()) : yaw;
        super.setupRotations(fish, stack, age, facing, partialTick);
    }

    @Override
    public ResourceLocation getTextureLocation(Coelacanth fish) {
        return TEXTURE;
    }
}
