package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.SeaDrakeModel;
import aquaticexpansion.entity.fish.SeaDrake;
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
public final class SeaDrakeRenderer extends MobRenderer<SeaDrake, SeaDrakeModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
            "textures/entity/sea_drake/default.png");

    private SeaDrakeRenderer(EntityRendererProvider.Context context) {
        super(context, new SeaDrakeModel(), 0.85F);
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.SEA_DRAKE.get(), SeaDrakeRenderer::new);
    }

    @Override
    protected void setupRotations(SeaDrake drake, PoseStack stack, float age, float yaw, float partialTick) {
        float facing = drake.isInWater() ? Mth.rotLerp(partialTick, drake.yRotO, drake.getYRot()) : yaw;
        super.setupRotations(drake, stack, age, facing, partialTick);
        stack.translate(0.0F, SeaDrake.BODY_PIVOT, 0.0F);
        MarineSwimRenderPose.applyPitch(drake, stack, partialTick, SeaDrake.MAX_SWIM_PITCH);
        stack.translate(0.0F, -SeaDrake.BODY_PIVOT, 0.0F);
    }

    @Override
    public ResourceLocation getTextureLocation(SeaDrake drake) {
        return TEXTURE;
    }
}
