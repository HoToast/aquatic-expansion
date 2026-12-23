package aquaticexpansion.client.model;

import aquaticexpansion.mako.MakoDrive;
import aquaticexpansion.mako.MakoEntity;
import aquaticexpansion.mako.MakoModule.Mount;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** Each rig is sampled from scratch. No actor, action clock or cooldown lives in a renderer. */
public final class MakoArmModel implements MakoArmVisuals.Renderer {
    public record Fit(float pitch, float yaw, float scale) {}
    @FunctionalInterface public interface Action {
        void sample(ModelPart arm, MakoArmVisuals.Frame frame, boolean cockpit);
    }

    private final String module;
    private final ResourceLocation texture;
    private final Fit cab, world;
    private final boolean available;
    private final Map<ResourceLocation, Action> actions = new HashMap<>();
    private final Map<Mount, Rig> outside = new EnumMap<>(Mount.class), inside = new EnumMap<>(Mount.class);

    public MakoArmModel(ResourceLocation model) {
        this(model, MakoModel.BODY, new Fit(-53, 13, .50F), new Fit(0, 0, 1));
    }

    public MakoArmModel(ResourceLocation model, ResourceLocation texture, Fit cab, Fit world) {
        this.module = "modules/" + model.getPath();
        String prefix = "models/entity/mako_01/" + module;
        available = ReefFishArt.hasResource(prefix + "_left.json") && ReefFishArt.hasResource(prefix + "_right.json");
        this.texture = texture;
        this.cab = cab;
        this.world = world;
        MakoArmActions.install(this, model);
    }

    public void registerAction(ResourceLocation name, Action action) { actions.put(name, action); }
    @Override public void cockpit(MakoArmVisuals.Frame frame) { draw(frame, true); }
    @Override public void exterior(MakoArmVisuals.Frame frame) { draw(frame, false); }

    private void draw(MakoArmVisuals.Frame frame, boolean cockpit) {
        if (!available) return;
        var rig = (cockpit ? inside : outside).computeIfAbsent(frame.side(), side -> new Rig(module, side, cockpit));
        var pose = frame.pose();
        var hull = frame.hull();
        int sign = frame.side() == Mount.LEFT ? -1 : 1;
        Fit fit = cockpit ? cab : world;
        if (cockpit) {
            // Keep both shoulders at the low side-window mounts, clear of the instruments.
            pose.translate(sign * .34, .11, -.09);
            pose.scale(1, -16F / 9, .86F);
        }
        pose.scale(fit.scale(), fit.scale(), fit.scale());
        pose.mulPose(Axis.YP.rotationDegrees(sign * fit.yaw()));
        pose.mulPose(Axis.XP.rotationDegrees(fit.pitch()));
        // Lower the upper arm toward the inside of the side window.
        if (cockpit) pose.mulPose(Axis.ZP.rotationDegrees(sign * 22));
        rig.setupAnim(hull, frame.partial(), cockpit ? .21F : 1, hull.tickCount + frame.partial(), 0, 0);
        if (cockpit && rig.jaws != null) {
            rig.jaws.yRot += sign * 1.16F;
            rig.jaws.zRot += sign * .24F;
        }
        if (rig.blade != null) {
            // Carry the long blade forward of the shins. In cab space keep the point below the sight line.
            // Counter the rearward swing so the long point stays clear of a flat seabed.
            float backswing = Math.max(0, rig.mesh.pose().xRot);
            if (!cockpit) rig.blade.xRot -= .99F + .55F * backswing;
            rig.blade.yRot -= sign * (cockpit ? .08F : .33F);
            rig.blade.zRot -= sign * (cockpit ? -.055F : .12F);
        } else if (rig.cannon != null && !cockpit) {
            rig.elbow.xRot -= .31F;
        }
        Action action = actions.get(frame.state().animation());
        if (action != null) action.sample(rig.mesh.pose(), frame, cockpit);
        if (cockpit) {
            // Both links descend, the forearm more gently. Lift only the tool at its own pivot.
            // Fit after blending so action weights cannot flatten the resting elbow.
            rig.elbow.xRot += 10 * Mth.DEG_TO_RAD;
            rig.elbow.yRot -= sign * (rig.blade == null ? .14F : .30F);
            rig.wrist.xRot -= (rig.blade == null ? 65 : 50) * Mth.DEG_TO_RAD;
        } else if (rig.cannon != null && hull.pilot() != null) {
            // Aim from the shoulder. Retain bolt travel and the short recoil kick.
            var root = rig.mesh.pose();
            root.xRot = (-90 + hull.pilot().getViewXRot(frame.partial())) * Mth.DEG_TO_RAD;
            root.yRot = Mth.wrapDegrees(hull.pilot().getViewYRot(frame.partial()) - hull.getViewYRot(frame.partial())) * -Mth.DEG_TO_RAD;
            root.zRot = 0;
            rig.elbow.xRot = action == null ? 0 : (rig.elbow.xRot + .31F) * .4F;
        }
        var layer = RenderType.entityCutout(texture);
        var out = frame.buffers().getBuffer(layer);
        rig.renderToBuffer(pose, out, frame.light(), OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        if (cockpit && frame.buffers() instanceof net.minecraft.client.renderer.MultiBufferSource.BufferSource source)
            source.endBatch(layer);
    }

    private static final class Rig extends HierarchicalModel<MakoEntity> {
        private final PerFaceFishMesh mesh;
        private final ModelPart root, elbow, wrist, jaws, blade, cannon;
        private final Vector3f scratch = new Vector3f();

        Rig(String module, Mount side, boolean cockpit) {
            String suffix = side == Mount.LEFT ? "_left" : "_right";
            mesh = PerFaceFishMesh.load("mako_01", module + suffix);
            if (cockpit) extendShoulder(mesh);
            MakoModel.reverseWinding(mesh);
            // Wrap the arm so the parent's named keyframe can find the root bone too.
            root = new ModelPart(List.of(), Map.of(mesh.name(), mesh.pose()));
            elbow = mesh.pose().getChild("elbow" + suffix);
            wrist = elbow.getChild("wrist" + suffix);
            blade = wrist.hasChild("edge" + suffix) ? wrist : null;
            cannon = wrist.hasChild("barrel" + suffix) ? wrist : null;
            jaws = wrist.hasChild("jaw_inner" + suffix) ? wrist : null;
        }

        // Only the sleeve's end ring lies behind the shoulder pivot (local Y < 0).
        // Extend it once on the cockpit copy, leaving the elbow and all child poses in place.
        private static void extendShoulder(PerFaceFishMesh upperArm) {
            final float extension = 3.5F / 16;
            for (float[] face : upperArm.quads()) {
                // Face normal, then four XYZ/UV vertices. Move the rim and cap together.
                for (int y = 4; y < face.length; y += 5) {
                    if (face[y] < 0) face[y] -= extension;
                }
            }
        }

        @Override public ModelPart root() { return root; }

        @Override public void setupAnim(MakoEntity hull, float partial, float gain, float age, float yaw, float pitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            int flags = hull.motion();
            MakoModel.locomotion(this, hull, partial, gain, scratch);
            if ((flags & MakoDrive.SWIM) == 0) {
                if ((flags & MakoDrive.RISING) != 0) elbow.xRot -= .26F * gain;
                if ((flags & MakoDrive.SINKING) != 0) elbow.xRot += .14F * gain;
            }
            if ((flags & MakoDrive.STEP) != 0) elbow.xRot -= .15F * gain;
            if ((flags & MakoDrive.TURN) != 0)
                mesh.pose().yRot += Mth.clamp(Mth.wrapDegrees(hull.getYRot() - hull.yRotO), -5, 5) * .016F * gain;
        }

        @Override public void renderToBuffer(PoseStack pose, VertexConsumer out, int light, int overlay, float r, float g, float b, float a) {
            mesh.render(pose, out, light, overlay, r, g, b, a);
        }
    }
}
