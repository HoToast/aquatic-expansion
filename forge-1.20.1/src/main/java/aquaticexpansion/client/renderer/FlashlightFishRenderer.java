package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.FlashlightFishModel;
import aquaticexpansion.entity.fish.FlashlightFish;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class FlashlightFishRenderer extends MobRenderer<FlashlightFish, FlashlightFishModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
            "textures/entity/flashlight_fish/default.png");
    private static final RenderType PHOTOPHORES = RenderType.entityCutout(ResourceLocation.fromNamespaceAndPath(
            AquaticExpansion.MOD_ID, "textures/entity/flashlight_fish/emissive.png"));

    private FlashlightFishRenderer(EntityRendererProvider.Context context) {
        super(context, new FlashlightFishModel(), 0.14F);
        addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack stack, MultiBufferSource buffers, int light, FlashlightFish fish,
                               float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                               float netHeadYaw, float headPitch) {
                if (fish.isInvisible() || LightTexture.block(light) == 15) {
                    return;
                }
                // Keep the animated pose and sky light. Only the two subocular organs use full block light.
                int organLight = LightTexture.pack(15, LightTexture.sky(light));
                getParentModel().renderToBuffer(stack, buffers.getBuffer(PHOTOPHORES), organLight,
                        LivingEntityRenderer.getOverlayCoords(fish, 0.0F), 1.0F, 1.0F, 1.0F, 1.0F);
            }
        });
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.FLASHLIGHT_FISH.get(), FlashlightFishRenderer::new);
    }

    @Override
    protected void setupRotations(FlashlightFish fish, PoseStack stack, float age, float yaw, float partialTick) {
        super.setupRotations(fish, stack, age, yaw, partialTick);
        MarineSwimRenderPose.applyPitch(fish, stack, partialTick, Float.POSITIVE_INFINITY);
    }

    @Override
    public ResourceLocation getTextureLocation(FlashlightFish fish) {
        return TEXTURE;
    }
}
