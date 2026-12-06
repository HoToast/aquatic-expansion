package aquaticexpansion.client.renderer;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.FlintlockPoses;
import aquaticexpansion.client.model.ReefFishArt;
import aquaticexpansion.entity.projectile.FlintlockPellet;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class FlintlockPelletRenderer extends EntityRenderer<FlintlockPellet> {
    private static final String FAMILY = "flintlock_projectile";
    private static final String GRAPESHOT = "grapeshot";
    private static final String BARNACLE = "barnacle_shot";
    private static final String SLUG = "slug";
    private static final ResourceLocation SLUG_TEXTURE = texture(SLUG);
    private static final ResourceLocation GRAPESHOT_TEXTURE = texture(GRAPESHOT);
    private static ModelPart reloadSlug;
    private static ModelPart reloadGrapeshot;
    private final ModelPart model;
    private final ResourceLocation texture;

    public FlintlockPelletRenderer(EntityRendererProvider.Context context, String material) {
        super(context);
        model = context.bakeLayer(layer(material));
        texture = texture(material);
    }

    @Override
    public void render(FlintlockPellet pellet, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        float opacity = pellet.opacity(partialTick);
        if (opacity <= 0.0F) {
            return;
        }
        float heading = pellet.getYRot();
        float pitch = pellet.getXRot();
        if (!pellet.isEmbedded()) {
            var velocity = pellet.getDeltaMovement();
            heading = (float) Math.toDegrees(Math.atan2(velocity.x, velocity.z));
            pitch = (float) Math.toDegrees(Math.atan2(velocity.y, velocity.horizontalDistance()));
        }
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180.0F + heading));
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.scale(-0.14F, -0.14F, 0.14F);
        var layer = opacity == 1.0F ? RenderType.entityCutout(texture) : RenderType.entityTranslucentCull(texture);
        model.render(pose, buffers.getBuffer(layer), light, OverlayTexture.NO_OVERLAY,
                (Math.round(opacity * 255.0F) << 24) | 0xFFFFFF);
        pose.popPose();
        super.render(pellet, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(FlintlockPellet pellet) {
        return texture;
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        ReefFishArt.loadLayers(FAMILY).forEach((material, definition) ->
                event.registerLayerDefinition(layer(material), () -> definition));
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.GRAPESHOT_PROJECTILE.get(),
                context -> new FlintlockPelletRenderer(context, GRAPESHOT));
        event.registerEntityRenderer(ModEntityTypes.BARNACLE_SHOT.get(),
                context -> new FlintlockPelletRenderer(context, BARNACLE));
        event.registerEntityRenderer(ModEntityTypes.SLUG_PROJECTILE.get(),
                context -> new FlintlockPelletRenderer(context, SLUG));
    }

    @SubscribeEvent
    public static void bakeReloadModels(EntityRenderersEvent.AddLayers event) {
        reloadSlug = event.getEntityModels().bakeLayer(layer(SLUG));
        reloadGrapeshot = event.getEntityModels().bakeLayer(layer(GRAPESHOT));
    }

    public static void renderReloadSlug(PoseStack pose, MultiBufferSource buffers, int light) {
        reloadSlug.render(pose, buffers.getBuffer(RenderType.entityCutout(SLUG_TEXTURE)), light, OverlayTexture.NO_OVERLAY);
    }

    public static void renderReloadGrapeshot(PoseStack pose, MultiBufferSource buffers, int light) {
        reloadGrapeshot.render(pose, buffers.getBuffer(RenderType.entityCutout(GRAPESHOT_TEXTURE)),
                light, OverlayTexture.NO_OVERLAY);
    }

    private static ResourceLocation texture(String material) {
        return FlintlockPoses.resource("textures/entity/" + FAMILY + "/" + material + ".png");
    }

    private static ModelLayerLocation layer(String material) {
        return new ModelLayerLocation(FlintlockPoses.resource(FAMILY + "/" + material), "main");
    }
}
