package aquaticexpansion.client;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.MakoModel;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.IKeyConflictContext;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;
import aquaticexpansion.mako.MakoEntity;
import aquaticexpansion.mako.MakoMenu;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MakoRenderer extends EntityRenderer<MakoEntity> {
    public static final KeyMapping LIGHTS = new KeyMapping("key.aquatic_expansion.mako_searchlights",
            new IKeyConflictContext() {
                @Override public boolean isActive() {
                    Minecraft mc = Minecraft.getInstance();
                    return mc.screen == null && mc.player != null && mc.player.getVehicle() instanceof MakoEntity;
                }
                @Override public boolean conflicts(IKeyConflictContext other) { return this == other; }
            }, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L, "key.categories.aquatic_expansion");

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) { event.register(LIGHTS); }

    private final MakoModel model = new MakoModel();

    private MakoRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 1;
    }

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.MAKO.get(), MakoRenderer::new);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(MakoMenu.TYPE.get(), MakoScreen::new));
    }

    @Override public ResourceLocation getTextureLocation(MakoEntity entity) { return MakoModel.BODY; }

    @Override public boolean shouldRender(MakoEntity hull, net.minecraft.client.renderer.culling.Frustum frustum,
                                          double x, double y, double z) {
        return super.shouldRender(hull, frustum, x, y, z)
                || hull.searchlights() && aquaticexpansion.config.MakoClientConfig.BEAMS.get()
                && hull.distanceToSqr(x, y, z) < 80 * 80 && frustum.isVisible(hull.getBoundingBox().inflate(30));
    }

    @Override public void render(MakoEntity chassis, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        var mc = Minecraft.getInstance();
        boolean cockpit = mc.getCameraEntity() == chassis.pilot() && chassis.pilot() != null
                && mc.options.getCameraType().isFirstPerson();
        if (!cockpit) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180 - yaw));
            pose.scale(1, -1, 1);
            pose.translate(0, -1.5, 0);
            model.draw(chassis, partial, pose, buffers, light);
            pose.popPose();
            super.render(chassis, yaw, partial, pose, buffers, light);
        }
        model.exhaust(chassis, yaw, partial, cockpit);
        model.queueBeams(chassis, yaw, partial, cockpit);
    }
}
