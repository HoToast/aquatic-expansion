package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.LeopardSharkModel;
import aquaticexpansion.entity.fish.LeopardShark;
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
public final class LeopardSharkRenderer extends MobRenderer<LeopardShark, LeopardSharkModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
            "textures/entity/leopard_shark/default.png");

    private LeopardSharkRenderer(EntityRendererProvider.Context context) {
        super(context, new LeopardSharkModel(), 0.44F);
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.LEOPARD_SHARK.get(), LeopardSharkRenderer::new);
    }

    @Override
    protected void setupRotations(LeopardShark shark, PoseStack stack, float age, float yaw, float partialTick) {
        float facing = shark.isInWater() ? Mth.rotLerp(partialTick, shark.yRotO, shark.getYRot()) : yaw;
        super.setupRotations(shark, stack, age, facing, partialTick);
        MarineSwimRenderPose.applyPitch(shark, stack, partialTick);
    }

    @Override
    public ResourceLocation getTextureLocation(LeopardShark shark) {
        return TEXTURE;
    }
}
