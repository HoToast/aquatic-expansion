package aquaticexpansion.client.model;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.mako.MakoDrive;
import aquaticexpansion.mako.MakoMotion;
import aquaticexpansion.mako.MakoEntity;
import aquaticexpansion.mako.MakoModule;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** Shares the delivered chassis rig between the world and the inventory viewport. */
public final class MakoModel extends HierarchicalModel<MakoEntity> {
    public static final ResourceLocation BODY = texture("default");
    private static final ResourceLocation GLASS = texture("glass"), LIGHTS = texture("emissive");
    private static final String[] SIDES = {"left", "right"};
    enum Clip { IDLE, WALK, WALK_LAND, WALK_UNDERWATER, SPRINT, JUMP_START, JUMP_AIRBORNE, JUMP_LAND,
        SWIM_START, SWIM_LOOP, SWIM_STOP, HATCH_OPEN, HATCH_CLOSE }
    private final PerFaceFishMesh body = PerFaceFishMesh.load("mako_01", "chassis");
    private final PerFaceFishMesh glass = PerFaceFishMesh.load("mako_01", "glass");
    static final Map<Clip, AnimationDefinition> CLIPS = ReefFishArt.loadAnimations("mako_01", "default", Clip.class);
    private final PerFaceFishMesh lenses;
    private final MakoLayers layers = new MakoLayers();
    private final Vector3f scratch = new Vector3f();

    public MakoModel() {
        // The exporter already inverted X for ModelPart. Undo the extra mirror from
        // the entity renderer and preserve front-face culling including the 01 badge.
        reverseWinding(body);
        reverseWinding(glass);
        // Only the front lens UV island. Keep the rear markers and canopy lights in the original pass.
        var lamps = body.children().stream().filter(part -> part.name().equals("pelvis")).findFirst().orElseThrow()
                .children().stream().filter(part -> part.name().equals("torso")).findFirst().orElseThrow()
                .children().stream().filter(part -> part.name().equals("lamps")).findFirst().orElseThrow();
        var front = lamps.quads().stream().filter(q -> q[5] < 0 && q[6] == 170 / 256F && q[7] == 41 / 128F).toList();
        lenses = new PerFaceFishMesh("lenses", lamps.pose(), front, java.util.List.of());
        lamps.quads().removeAll(front);
    }

    static void reverseWinding(PerFaceFishMesh part) {
        for (float[] quad : part.quads()) {
            // Three normal components, then four vertices of five components each.
            for (int i = 8; i < 13; i++) {
                float value = quad[i];
                quad[i] = quad[i + 10];
                quad[i + 10] = value;
            }
        }
        part.children().forEach(MakoModel::reverseWinding);
    }

    static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "textures/entity/mako_01/" + name + ".png");
    }

    @Override public ModelPart root() { return body.pose(); }

    private void animate(Clip clip, float tick) {
        KeyframeAnimations.animate(this, CLIPS.get(clip), (long)(tick * 50), 1, scratch);
    }

    private static void mix(HierarchicalModel<?> rig, Clip clip, float time, float amount, Vector3f temp) {
        if (amount > .001F) KeyframeAnimations.animate(rig, CLIPS.get(clip), (long)(time * 50), amount, temp);
    }

    // Body and both arm rigs sample the same clock. Tool-specific poses are applied afterwards.
    static void locomotion(HierarchicalModel<?> rig, MakoEntity m, float t, float gain, Vector3f temp) {
        var g = m.gait();
        int flags = m.motion();
        float age = g.age(t);
        if ((flags & MakoDrive.SWIM) != 0) {
            if (g.swimTime(t) < MakoMotion.TRANSITION)
                mix(rig, Clip.SWIM_START, g.swimTime(t), gain, temp);
            else mix(rig, Clip.SWIM_LOOP, g.loop(t) + 40 - MakoMotion.TRANSITION, gain, temp);
            return;
        }
        if ((flags & MakoDrive.AIRBORNE) != 0) {
            if ((flags & MakoDrive.LAUNCH) != 0) mix(rig, Clip.JUMP_START, age, gain, temp);
            else mix(rig, Clip.JUMP_AIRBORNE, g.climb(t) < -.45F ? 12 : Math.min(age, 12), gain, temp);
            return;
        }
        if ((flags & MakoDrive.LANDING) != 0) {
            mix(rig, Clip.JUMP_LAND, age, gain, temp);
            gain *= Mth.clamp((age - 2) / 4, 0, 1);
        } else if (g.exiting()) {
            mix(rig, Clip.SWIM_STOP, g.swimTime(t), gain, temp);
            gain *= g.swimTime(t) / MakoMotion.TRANSITION;
        }
        float stride = g.weight(t);
        float land = stride * (1 - g.water(t));
        float phase = g.phase(t);
        mix(rig, Clip.IDLE, m.tickCount + t, gain * (1 - stride), temp);
        mix(rig, Clip.WALK, phase * MakoMotion.WALK, gain * land * (1 - g.run(t)), temp);
        mix(rig, Clip.SPRINT, phase * MakoMotion.RUN, gain * land * g.run(t), temp);
        mix(rig, Clip.WALK_UNDERWATER, phase * MakoMotion.SEABED, gain * stride * g.water(t), temp);
    }

    @Override public void setupAnim(MakoEntity m, float partial, float swing, float age, float yaw, float pitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        int flags = m.motion();
        locomotion(this, m, partial, 1, scratch);
        var gait = m.gait();
        float glide = (flags & MakoDrive.SWIM) != 0 ? Math.min(1, gait.swimTime(partial) / 8)
                : gait.exiting() ? 1 - gait.swimTime(partial) / 8 : 0;
        float open = m.hatch(partial);
        animate(m.isVehicle() ? Clip.HATCH_CLOSE : Clip.HATCH_OPEN, m.isVehicle() ? 28 - open : open);
        var pelvis = root().getChild("pelvis");
        var torso = pelvis.getChild("torso");
        if ((flags & MakoDrive.TURN) != 0) torso.yRot += Mth.clamp(Mth.wrapDegrees(m.getYRot() - m.yRotO), -5, 5) * .025F;
        torso.xRot -= glide * .31F * gait.climb(partial);
        torso.zRot -= glide * .14F * gait.bank(partial);
        boolean basic = (flags & (MakoDrive.SWIM | MakoDrive.AIRBORNE)) == 0;
        if (basic && (flags & MakoDrive.RISING) != 0) torso.xRot -= .16F * (1 - glide);
        for (String side : SIDES) {
            var hip = pelvis.getChild("hip_" + side);
            var knee = hip.getChild("knee_" + side);
            var foot = knee.getChild("foot_" + side);
            if (!basic) continue;
            if ((flags & MakoDrive.STEP) != 0) {
                hip.xRot += .25F;
                knee.xRot -= .48F;
                foot.xRot += .23F;
            } else if ((flags & MakoDrive.RISING) != 0) {
                hip.xRot += .24F * (1 - glide);
                knee.xRot -= .52F * (1 - glide);
            } else if ((flags & MakoDrive.SINKING) != 0) {
                knee.xRot -= .16F * (1 - glide);
                hip.zRot += (side.equals("left") ? .08F : -.08F) * (1 - glide);
            } else if (gait.weight(partial) > 0) {
                // Rotate the stride axis, not the knee hinge, when reversing or strafing.
                float axis = hip.xRot + knee.xRot * .5F;
                float shift = (gait.fore() - 1) * axis;
                hip.xRot += shift;
                foot.xRot -= shift;
                hip.zRot += axis * gait.side() * .43F;
                foot.zRot -= axis * gait.side() * .43F;
            }
        }
        copyPose(glass, root());
    }

    static void copyPose(PerFaceFishMesh pane, ModelPart bone) {
        pane.pose().copyFrom(bone);
        for (var next : pane.children()) {
            if (bone.hasChild(next.name())) copyPose(next, bone.getChild(next.name()));
        }
    }

    /** Render one component in camera space. The base hull never draws an empty arm. */
    public static void atFirstPersonMount(PoseStack pose, MakoModule.Mount side, Runnable render) {
        if (side != MakoModule.Mount.LEFT && side != MakoModule.Mount.RIGHT) return;
        pose.pushPose();
        pose.translate(side == MakoModule.Mount.LEFT ? -.72 : .72, -.47, -.95);
        render.run();
        pose.popPose();
    }

    /** Called with the chassis transform active, once per installed part. */
    public void atMount(PoseStack pose, MakoModule.Mount mount, Runnable render) {
        for (String name : mount.bones) {
            pose.pushPose();
            root().translateAndRotate(pose);
            ModelPart pelvis = root().getChild("pelvis"), torso = pelvis.getChild("torso");
            pelvis.translateAndRotate(pose);
            torso.translateAndRotate(pose);
            if (mount == MakoModule.Mount.LEFT || mount == MakoModule.Mount.RIGHT) {
                torso.getChild(mount == MakoModule.Mount.LEFT ? "shoulder_left" : "shoulder_right").translateAndRotate(pose);
            }
            getAnyDescendantWithName(name).orElseThrow().translateAndRotate(pose);
            render.run();
            pose.popPose();
        }
    }

    private void torsoPose(PoseStack pose) {
        root().translateAndRotate(pose);
        ModelPart pelvis = root().getChild("pelvis");
        pelvis.translateAndRotate(pose);
        pelvis.getChild("torso").translateAndRotate(pose);
    }

    /** Called by the level renderer only. GUI renders never emit particles or sounds. */
    public void exhaust(MakoEntity m, float yaw, float partial, boolean cockpit) {
        if (!MakoTurbine.pulse(m)) return;
        if (cockpit) setupAnim(m, partial, 0, m.tickCount + partial, 0, 0);
        var pose = new PoseStack();
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180 - yaw));
        pose.scale(1, -1, 1);
        pose.translate(0, -1.5, 0);
        torsoPose(pose);
        layers.exhaust(m, pose, partial);
    }

    /** Reconstruct the animated lamp sockets without inheriting the camera's view transform. */
    public void queueBeams(MakoEntity chassis, float yaw, float partial, boolean cockpit) {
        if (!chassis.searchlights() || !aquaticexpansion.config.MakoClientConfig.BEAMS.get()) return;
        if (cockpit) setupAnim(chassis, partial, 0, chassis.tickCount + partial, 0, 0);
        var pose = new PoseStack();
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180 - yaw));
        pose.scale(1, -1, 1);
        pose.translate(0, -1.5, 0);
        torsoPose(pose);
        lenses.pose().translateAndRotate(pose);
        MakoBeams.queue(chassis, pose.last().pose());
    }

    public void draw(MakoEntity chassis, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        setupAnim(chassis, partial, 0, chassis.tickCount + partial, 0, 0);
        int overlay = OverlayTexture.NO_OVERLAY;
        body.render(pose, buffers.getBuffer(RenderType.entityCutout(BODY)), light, overlay, 1, 1, 1, 1);
        body.render(pose, buffers.getBuffer(RenderType.eyes(LIGHTS)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        pose.pushPose();
        torsoPose(pose);
        lenses.render(pose, buffers.getBuffer(RenderType.entityCutout(BODY)), light, overlay, .27F, .35F, .44F, 1);
        if (chassis.searchlights()) {
            lenses.render(pose, buffers.getBuffer(RenderType.eyes(LIGHTS)), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, .69F, .91F, 1, 1);
        }
        if (chassis.pilot() != null) {
            root().getChild("pelvis").getChild("torso").getChild("cockpit").translateAndRotate(pose);
            MakoPilotModel.draw(chassis, partial, pose, buffers, light);
        }
        pose.popPose();
        layers.draw(this, chassis, partial, pose, buffers, light, overlay);
        MakoArmVisuals.draw(this, chassis, partial, pose, buffers, light);
        glass.render(pose, buffers.getBuffer(RenderType.entityTranslucent(GLASS)), light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
    }

    @Override public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay,
                                         float r, float g, float b, float a) {
        body.render(pose, buffer, light, overlay, r, g, b, a);
    }
}
