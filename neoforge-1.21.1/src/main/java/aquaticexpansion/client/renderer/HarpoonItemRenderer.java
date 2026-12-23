package aquaticexpansion.client.renderer;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.SteelHarpoonModel;
import aquaticexpansion.item.HarpoonItem;
import aquaticexpansion.item.SteelHarpoonItem;
import aquaticexpansion.item.HarpoonVariant;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HarpoonItemRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ResourceLocation IN_HAND = ResourceLocation.fromNamespaceAndPath(
            AquaticExpansion.MOD_ID, "item/harpoon_in_hand");

    private static final ResourceLocation STEEL_IN_HAND = ResourceLocation.fromNamespaceAndPath(
            AquaticExpansion.MOD_ID, "item/steel_harpoon_in_hand");

    private SteelHarpoonModel steel;
    private final Map<HarpoonVariant, ModelPart> models = new EnumMap<>(HarpoonVariant.class);
    private final Map<HarpoonVariant, RenderType> renderTypes = new EnumMap<>(HarpoonVariant.class);

    private static class Holder {
        private static final HarpoonItemRenderer INSTANCE = new HarpoonItemRenderer(Minecraft.getInstance());
    }

    private HarpoonItemRenderer(Minecraft minecraft) {
        super(minecraft.getBlockEntityRenderDispatcher(), minecraft.getEntityModels());
        for (HarpoonVariant variant : HarpoonVariant.values()) {
            renderTypes.put(variant, RenderType.entityCutout(HarpoonRenderer.texture(variant)));
        }
    }

    public static HarpoonItemRenderer instance() {
        return Holder.INSTANCE;
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        models.clear();
        steel = null;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext display,
                             PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (stack.getItem() instanceof SteelHarpoonItem) {
            if (steel == null) steel = new SteelHarpoonModel();
            pose.pushPose();
            pose.translate(.5, .5, .5);
            pose.mulPose(Axis.XP.rotationDegrees(180));
            // Present the polished bevel instead of looking edge-on at the two barbs.
            if (display.firstPerson()) {
                pose.mulPose(Axis.YP.rotationDegrees(display == ItemDisplayContext.FIRST_PERSON_LEFT_HAND ? 65 : -65));
            }
            pose.translate(0, -9.25 / 16, 0);
            steel.render(pose, ItemRenderer.getFoilBufferDirect(buffers,
                    RenderType.entityCutout(SteelHarpoonModel.TEXTURE), false, stack.hasFoil()), light, overlay);
            pose.popPose();
            return;
        }
        if (!(stack.getItem() instanceof HarpoonItem harpoon)) {
            return;
        }
        HarpoonVariant variant = harpoon.variant();
        ModelPart model = models.computeIfAbsent(variant,
                key -> Minecraft.getInstance().getEntityModels().bakeLayer(HarpoonRenderer.layer(key)));
        // Center the exposed grip between the head binding and the first tail wrap.
        double gripZ = variant == HarpoonVariant.BAMBOO ? 3.864 : 4.006;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.XP.rotationDegrees(90.0F));
        pose.translate(0.0, 0.0, -gripZ / 16.0);
        model.render(pose, ItemRenderer.getFoilBufferDirect(buffers, renderTypes.get(variant), false, stack.hasFoil()),
                light, overlay);
        pose.popPose();
    }

    @SubscribeEvent
    public static void registerReloadListener(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(instance());
    }

    @SubscribeEvent
    public static void registerHandModel(ModelEvent.RegisterAdditional event) {
        event.register(ModelResourceLocation.standalone(STEEL_IN_HAND));
        event.register(ModelResourceLocation.standalone(IN_HAND));
    }

    @SubscribeEvent
    public static void selectHandModel(ModelEvent.ModifyBakingResult event) {
        BakedModel ammo = event.getModels().get(ModelResourceLocation.standalone(STEEL_IN_HAND));
        if (ammo != null) selectHandModel(event, ammo, "steel_harpoon");
        BakedModel inHand = event.getModels().get(IN_HAND);
        if (inHand == null) {
            return;
        }
        for (HarpoonVariant variant : HarpoonVariant.values()) {
            selectHandModel(event, inHand, variant.itemId());
        }
    }

    private static void selectHandModel(ModelEvent.ModifyBakingResult event, BakedModel inHand, String id) {
        var key = new ModelResourceLocation(
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, id), "inventory");
        BakedModel icon = event.getModels().get(key);
        if (icon != null) {
            event.getModels().put(key, new BakedModelWrapper<>(icon) {
                @Override
                public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
                    return switch (context) {
                        case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND,
                                THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND ->
                                inHand.applyTransform(context, pose, leftHand);
                        default -> super.applyTransform(context, pose, leftHand);
                    };
                }
            });
        }
    }
}
