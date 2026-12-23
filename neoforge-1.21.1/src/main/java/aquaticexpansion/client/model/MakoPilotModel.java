package aquaticexpansion.client.model;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.mako.MakoEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** A separate seated rig with the driver's skin, attached to the cabin rather than the world camera. */
@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
public final class MakoPilotModel {
    private static final float SEAT_ORIGIN = 35.1F;
    private static final Panel HEAD = new Panel(0, 0, 32, 0, 8, 8, 8, .5F, PlayerModelPart.HAT);
    private static final Panel TORSO = new Panel(16, 16, 16, 32, 8, 12, 4, .22F, PlayerModelPart.JACKET);
    private static final MakoPilotModel WIDE = new MakoPilotModel(4);
    private static final MakoPilotModel SLIM = new MakoPilotModel(3);
    private final Limb[] limbs;

    @SubscribeEvent
    public static void hideRider(RenderPlayerEvent.Pre event) {
        var player = event.getEntity();
        // Inventory portraits use an orthographic projection and must stay independent.
        if (player.getVehicle() instanceof MakoEntity m && m.pilot() == player
                && RenderSystem.getProjectionMatrix().m33() == 0) event.setCanceled(true);
    }

    static void draw(MakoEntity m, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!(m.pilot() instanceof AbstractClientPlayer player) || player.isInvisible() || player.isSpectator()) return;
        var model = player.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM ? SLIM : WIDE;
        var out = buffers.getBuffer(RenderType.entityCutoutNoCull(player.getSkin().texture()));
        pose.pushPose();
        // The chassis mesh is X-mirrored by its exporter. Restore the player's skin handedness.
        pose.scale(-1, 1, 1);
        for (var limb : model.limbs) limb.draw(player, pose, out, light);
        float yaw = Mth.wrapDegrees(player.getViewYRot(partial) - m.getViewYRot(partial));
        pose.translate(0, (SEAT_ORIGIN - 48.95F) / 16, -6.66F / 16);
        pose.mulPose(Axis.YP.rotationDegrees(Mth.clamp(yaw, -5, 5)));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.clamp(player.getViewXRot(partial), -4, 4)));
        pose.scale(.65F, .65F, .65F);
        HEAD.draw(player, pose, out, light);
        pose.popPose();
    }

    private MakoPilotModel(int armWidth) {
        limbs = new Limb[9];
        // Coordinates in the original hull model: height above the sole, nose toward -Z.
        limbs[0] = Limb.between(TORSO, 0, 46.64F, -5.67F, 0, 39.03F, -1.24F, .70F, .70F);
        // Keep the inner shoulder against the jacket even with slim arms and no sleeve overlays.
        float shoulderX = 2.59F + armWidth * .32F;
        for (int side = 0; side < 2; side++) {
            boolean left = side == 0;
            int s = left ? 1 : -1, i = 1 + 4 * side;
            int armU = left ? 32 : 40, armV = left ? 48 : 16;
            int legU = left ? 16 : 0, legV = left ? 48 : 16;
            var sleeve = left ? PlayerModelPart.LEFT_SLEEVE : PlayerModelPart.RIGHT_SLEEVE;
            var pants = left ? PlayerModelPart.LEFT_PANTS_LEG : PlayerModelPart.RIGHT_PANTS_LEG;
            // Knees above the cushion, boots tucked into the gap behind the instrument panel.
            limbs[i] = Limb.between(segment(legU, legV, 4, 0, pants),
                    s * 1.56F, 39.1F, -1.12F, s * 1.59F, 40.8F, -5.97F, .70F, .69F);
            limbs[i + 1] = Limb.between(segment(legU, legV, 4, 6, pants),
                    s * 1.59F, 41.1F, -5.82F, s * 1.59F, 35.49F, -5.82F, .70F, .55F);
            // The existing handle centres are at (+/-6, 42.4, -3.87). Leave the trigger above the fist.
            limbs[i + 2] = Limb.between(segment(armU, armV, armWidth, 0, sleeve),
                    s * shoulderX, 46.12F, -4.94F, s * 5.45F, 41.64F, -.72F, .64F, .62F);
            limbs[i + 3] = Limb.between(segment(armU, armV, armWidth, 6, sleeve),
                    s * 5.45F, 41.68F, -.50F, s * 6.12F, 42.11F, -4.90F, .63F, .50F);
        }
    }

    private static Panel segment(int u, int v, int width, int row, PlayerModelPart part) {
        int overlayU = v == 48 ? (u == 16 ? 0 : 48) : u;
        return new Panel(segmentBox(u, v, width, row, 0),
                segmentBox(overlayU, v == 48 ? 48 : 32, width, row, .2F), part, 6);
    }

    private static ModelPart.Cube cube(int u, int v, int w, int h, int d, float extra, EnumSet<Direction> faces) {
        return new ModelPart.Cube(u, v, -w * .5F, -h * .5F, -d * .5F, w, h, d,
                extra, extra, extra, false, 64, 64, faces);
    }

    private static ModelPart box(int u, int v, int w, int h, int d, float extra) {
        return new ModelPart(List.of(cube(u, v, w, h, d, extra, EnumSet.allOf(Direction.class))), Map.of());
    }

    private static ModelPart segmentBox(int u, int v, int w, int row, float extra) {
        // Only the four side strips shift down the skin. Keep the real palm/sole UV on the
        // positive-Y cap (UP in ModelPart), and wrap the middle rows around the bent joint.
        var sides = cube(u, v + row, w, 6, 4, extra, EnumSet.of(
                Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST));
        var top = cube(u, row == 0 ? v : v + 8, w, 6, 4, extra, EnumSet.of(Direction.DOWN));
        var end = cube(row == 0 ? u - w : u, row == 0 ? v + 8 : v, w, 6, 4, extra, EnumSet.of(Direction.UP));
        return new ModelPart(List.of(sides, top, end), Map.of());
    }

    private record Panel(ModelPart skin, ModelPart outer, PlayerModelPart toggle, int height) {
        Panel(int u, int v, int u2, int v2, int w, int h, int d, float extra, PlayerModelPart toggle) {
            this(box(u, v, w, h, d, 0), box(u2, v2, w, h, d, extra), toggle, h);
        }

        void draw(AbstractClientPlayer player, PoseStack pose, VertexConsumer out, int light) {
            skin.render(pose, out, light, OverlayTexture.NO_OVERLAY);
            if (player.isModelPartShown(toggle)) outer.render(pose, out, light, OverlayTexture.NO_OVERLAY);
        }
    }

    // Bake the rigid transform once per segment. Both hands move with the console, even on a step.
    private record Limb(Panel panel, float x, float y, float z, float pitch, float roll,
                        float width, float length, float depth) {
        static Limb between(Panel panel, float x0, float h0, float z0, float x1, float h1, float z1, float width, float depth) {
            return new Limb(panel, (x0 + x1) / 32, (SEAT_ORIGIN - (h0 + h1) * .5F) / 16, (z0 + z1) / 32,
                    (float)Math.atan2(z1 - z0, h0 - h1),
                    (float)Math.atan2(x0 - x1, Math.hypot(h0 - h1, z1 - z0)), width,
                    (float)Math.hypot(x1 - x0, Math.hypot(h0 - h1, z1 - z0)) / panel.height, depth);
        }

        void draw(AbstractClientPlayer player, PoseStack pose, VertexConsumer out, int light) {
            pose.pushPose();
            pose.translate(x, y, z);
            pose.mulPose(Axis.XP.rotation(pitch));
            pose.mulPose(Axis.ZP.rotation(roll));
            pose.scale(width, length, depth);
            panel.draw(player, pose, out, light);
            pose.popPose();
        }
    }
}
