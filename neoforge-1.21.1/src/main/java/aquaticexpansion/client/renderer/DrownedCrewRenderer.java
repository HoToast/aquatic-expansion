package aquaticexpansion.client.renderer;

import net.minecraft.client.resources.model.ModelResourceLocation;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.DrownedCrewModel;
import aquaticexpansion.client.model.FlintlockPoses;
import aquaticexpansion.client.model.ReefFishArt;
import aquaticexpansion.entity.monster.AbstractShipwreckDrowned;
import aquaticexpansion.entity.monster.DrownedCaptain;
import aquaticexpansion.entity.monster.DrownedSailor;
import aquaticexpansion.item.CutlassItem;
import aquaticexpansion.item.FlintlockItem;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.DrownedModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DrownedCrewRenderer<T extends AbstractShipwreckDrowned> extends MobRenderer<T, DrownedCrewModel<T>> {
    private static final List<String> SAILOR_OUTFITS = List.of("deckhand", "uniform", "raider");
    private static final List<String> CAPTAIN_OUTFIT = List.of("default");
    private static final RenderType HEAD = RenderType.entityCutoutNoCull(
            ResourceLocation.withDefaultNamespace("textures/entity/zombie/drowned.png"));
    private static final RenderType OUTER_HEAD = RenderType.entityCutoutNoCull(
            ResourceLocation.withDefaultNamespace("textures/entity/zombie/drowned_outer_layer.png"));

    private final List<ResourceLocation> textures;
    private final boolean captain;

    private DrownedCrewRenderer(EntityRendererProvider.Context context, String species, List<String> outfits,
                                String animationVariant, boolean captain) {
        super(context, new DrownedCrewModel<>(outfits.stream().map(outfit -> context.bakeLayer(layer(species, outfit))).toList(),
                ReefFishArt.loadAnimations(species, animationVariant, DrownedCrewModel.Animation.class),
                new DrownedModel<>(context.bakeLayer(ModelLayers.DROWNED))), captain ? 0.6F : 0.5F);
        this.captain = captain;
        textures = outfits.stream().map(outfit -> ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
                "textures/entity/" + species + "/" + outfit + ".png")).toList();
        addLayer(new VanillaHeadLayer(context));
        addLayer(new HeldWeaponLayer());
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        registerLayers(event, DrownedSailor.ID, SAILOR_OUTFITS);
        registerLayers(event, DrownedCaptain.ID, CAPTAIN_OUTFIT);
    }

    private static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event, String species, List<String> outfits) {
        var layers = ReefFishArt.loadLayers(species);
        for (String outfit : outfits) {
            event.registerLayerDefinition(layer(species, outfit), () -> layers.get(outfit));
        }
    }

    private static ModelLayerLocation layer(String species, String outfit) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, species + "/" + outfit), "main");
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.DROWNED_SAILOR.get(), context ->
                new DrownedCrewRenderer<>(context, DrownedSailor.ID, SAILOR_OUTFITS, "shared", false));
        event.registerEntityRenderer(ModEntityTypes.DROWNED_CAPTAIN.get(), context ->
                new DrownedCrewRenderer<>(context, DrownedCaptain.ID, CAPTAIN_OUTFIT, "default", true));
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return textures.get(entity instanceof DrownedSailor sailor ? sailor.outfit() : 0);
    }

    @Override
    protected void scale(T entity, PoseStack pose, float partialTick) {
        if (captain) {
            pose.scale(DrownedCaptain.SIZE_SCALE, DrownedCaptain.SIZE_SCALE, DrownedCaptain.SIZE_SCALE);
        }
    }

    @Override
    protected float getFlipDegrees(T entity) {
        return captain ? 0.0F : super.getFlipDegrees(entity);
    }

    private final class VanillaHeadLayer extends RenderLayer<T, DrownedCrewModel<T>> {
        private final ModelPart base;
        private final ModelPart outer;

        private VanillaHeadLayer(EntityRendererProvider.Context context) {
            super(DrownedCrewRenderer.this);
            base = context.bakeLayer(ModelLayers.DROWNED);
            outer = context.bakeLayer(ModelLayers.DROWNED_OUTER_LAYER);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing,
                           float limbAmount, float partialTick, float age, float headYaw, float headPitch) {
            if (entity.isInvisible()) {
                return;
            }
            pose.pushPose();
            getParentModel().translateToHead(pose);
            renderHead(base, HEAD, pose, buffers, light, getOverlayCoords(entity, 0.0F));
            renderHead(outer, OUTER_HEAD, pose, buffers, light, getOverlayCoords(entity, 0.0F));
            pose.popPose();
        }

        private void renderHead(ModelPart layer, RenderType type, PoseStack pose, MultiBufferSource buffers,
                                int light, int overlay) {
            var vertices = buffers.getBuffer(type);
            layer.getChild("head").render(pose, vertices, light, overlay);
            layer.getChild("hat").render(pose, vertices, light, overlay);
        }
    }

    private final class HeldWeaponLayer extends RenderLayer<T, DrownedCrewModel<T>> {
        private HeldWeaponLayer() {
            super(DrownedCrewRenderer.this);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing,
                           float limbAmount, float partialTick, float age, float headYaw, float headPitch) {
            renderHeld(entity, entity.getMainHandItem(), HumanoidArm.RIGHT, pose, buffers, light, partialTick);
            renderHeld(entity, entity.getOffhandItem(), HumanoidArm.LEFT, pose, buffers, light, partialTick);
        }

        private void renderHeld(T entity, ItemStack stack, HumanoidArm arm, PoseStack pose, MultiBufferSource buffers,
                                int light, float partialTick) {
            if (stack.isEmpty()) {
                return;
            }
            var client = Minecraft.getInstance();
            var items = client.getItemRenderer();
            var itemModel = items.getModel(stack, entity.level(), entity, entity.getId());
            pose.pushPose();
            getParentModel().translateToHand(arm, pose);
            ItemDisplayContext display = ItemDisplayContext.NONE;
            if (stack.getItem() instanceof FlintlockItem) {
                pose.mulPose(Axis.YP.rotationDegrees(-90.0F));
                pose.mulPose(Axis.ZP.rotationDegrees(90.0F));
                pose.scale(0.68F, 0.68F, 0.68F);
                if (entity instanceof DrownedCaptain captainEntity && !entity.isDeadOrDying()
                        && captainEntity.action() == DrownedCaptain.Action.GUN_FIRE) {
                    int frame = Mth.floor(captainEntity.actionTicks(partialTick));
                    if (frame >= 2 && frame <= 13) {
                        itemModel = client.getModelManager().getModel(net.minecraft.client.resources.model.ModelResourceLocation.standalone(
                                FlintlockPoses.resource("item/flintlocks/firing/barnacle_frames/" + frame)));
                    }
                }
            } else if (stack.getItem() instanceof CutlassItem || stack.is(Items.IRON_SWORD)) {
                getParentModel().orientBlade(arm, pose);
                if (stack.is(Items.IRON_SWORD)) {
                    pose.mulPose(Axis.ZP.rotationDegrees(45.0F));
                    pose.scale(0.87F, 0.87F, 0.87F);
                    pose.translate((8.0 - 3.3) / 16.0, (8.0 - 3.5) / 16.0, 0.0);
                } else {
                    // Roll only the cutlass about its +Y shaft, keeping the palm and tip fixed.
                    pose.mulPose(Axis.YP.rotationDegrees(180.0F));
                    pose.scale(0.72F, 0.72F, 0.72F);
                }
            } else {
                display = arm == HumanoidArm.LEFT ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                        : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            }
            items.render(stack, display, arm == HumanoidArm.LEFT, pose, buffers, light, OverlayTexture.NO_OVERLAY, itemModel);
            pose.popPose();
        }
    }
}
