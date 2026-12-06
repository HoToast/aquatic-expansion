package aquaticexpansion.client.renderer;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.DrownedFishermanModel;
import aquaticexpansion.client.model.ReefFishArt;
import aquaticexpansion.entity.monster.DrownedFisherman;
import aquaticexpansion.entity.monster.DrownedFisherman.Animation;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.DrownedModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DrownedFishermanRenderer extends MobRenderer<DrownedFisherman, DrownedFishermanModel> {
    private static final String VARIANT = "default";
    private static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(
            AquaticExpansion.MOD_ID, DrownedFisherman.ID + "/" + VARIANT), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            AquaticExpansion.MOD_ID, "textures/entity/drowned_fisherman/default.png");
    private static final RenderType HEAD = RenderType.entityCutoutNoCull(
            ResourceLocation.withDefaultNamespace("textures/entity/zombie/drowned.png"));
    private static final RenderType OUTER_HEAD = RenderType.entityCutoutNoCull(
            ResourceLocation.withDefaultNamespace("textures/entity/zombie/drowned_outer_layer.png"));

    private DrownedFishermanRenderer(EntityRendererProvider.Context context) {
        super(context, new DrownedFishermanModel(context.bakeLayer(LAYER),
                ReefFishArt.loadAnimations(DrownedFisherman.ID, VARIANT, Animation.class),
                new DrownedModel<>(context.bakeLayer(ModelLayers.DROWNED))), 0.5F);
        addLayer(new VanillaHeadLayer(context));
        addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()) {
            @Override
            protected void renderArmWithItem(LivingEntity entity, ItemStack stack, ItemDisplayContext display,
                                             HumanoidArm arm, PoseStack pose, MultiBufferSource buffers, int light) {
                if (arm != HumanoidArm.RIGHT || !(entity instanceof DrownedFisherman fisherman)
                        || !fisherman.isHarpoonReleased()) {
                    super.renderArmWithItem(entity, stack, display, arm, pose, buffers, light);
                }
            }
        });
    }

    @SubscribeEvent
    public static void registerLayer(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, () -> ReefFishArt.loadLayers(DrownedFisherman.ID).get(VARIANT));
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.DROWNED_FISHERMAN.get(), DrownedFishermanRenderer::new);
    }

    @Override
    public ResourceLocation getTextureLocation(DrownedFisherman entity) {
        return TEXTURE;
    }

    @Override
    protected float getFlipDegrees(DrownedFisherman entity) {
        return 0.0F;
    }

    private final class VanillaHeadLayer extends RenderLayer<DrownedFisherman, DrownedFishermanModel> {
        private final ModelPart base;
        private final ModelPart outer;

        private VanillaHeadLayer(EntityRendererProvider.Context context) {
            super(DrownedFishermanRenderer.this);
            base = context.bakeLayer(ModelLayers.DROWNED);
            outer = context.bakeLayer(ModelLayers.DROWNED_OUTER_LAYER);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, DrownedFisherman entity,
                           float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                           float netHeadYaw, float headPitch) {
            if (entity.isInvisible()) {
                return;
            }
            int overlay = getOverlayCoords(entity, 0.0F);
            pose.pushPose();
            getParentModel().translateToHead(pose);
            renderHeadParts(base, HEAD, pose, buffers, light, overlay);
            renderHeadParts(outer, OUTER_HEAD, pose, buffers, light, overlay);
            pose.popPose();
        }

        private void renderHeadParts(ModelPart layer, RenderType type, PoseStack pose, MultiBufferSource buffers,
                                     int light, int overlay) {
            var vertices = buffers.getBuffer(type);
            layer.getChild("head").render(pose, vertices, light, overlay);
            layer.getChild("hat").render(pose, vertices, light, overlay);
        }
    }
}
