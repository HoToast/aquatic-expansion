package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.AnglerfishModel;
import aquaticexpansion.entity.fish.Anglerfish;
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
public final class AnglerfishRenderer extends MobRenderer<Anglerfish, AnglerfishModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            AquaticExpansion.MOD_ID, "textures/entity/anglerfish/default.png");
    private static final RenderType EYES_AND_LURE = RenderType.entityCutout(ResourceLocation.fromNamespaceAndPath(
            AquaticExpansion.MOD_ID, "textures/entity/anglerfish/emissive.png"));

    private AnglerfishRenderer(EntityRendererProvider.Context context) {
        super(context, new AnglerfishModel(), 0.3F);
        addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack stack, MultiBufferSource buffers, int light, Anglerfish fish,
                               float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                               float netHeadYaw, float headPitch) {
                if (fish.isInvisible() || LightTexture.block(light) == 15) {
                    return;
                }
                int organLight = LightTexture.pack(15, LightTexture.sky(light));
                getParentModel().renderToBuffer(stack, buffers.getBuffer(EYES_AND_LURE), organLight,
                        LivingEntityRenderer.getOverlayCoords(fish, 0.0F), 1.0F, 1.0F, 1.0F, 1.0F);
            }
        });
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.ANGLERFISH.get(), AnglerfishRenderer::new);
    }

    @Override
    public ResourceLocation getTextureLocation(Anglerfish fish) {
        return TEXTURE;
    }
}
