package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.AbstractMarinePredator.Motion;
import aquaticexpansion.entity.fish.SeaDrake;
import aquaticexpansion.entity.fish.SeaDrakeTailSweep;
import aquaticexpansion.entity.fish.SeaDrakeTailSweep.Joint;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

public final class SeaDrakeModel extends HierarchicalModel<SeaDrake> {
    private static final Joint[] JOINTS = Joint.values();
    private static final float BLEND_TICKS = 5.0F;
    private final PerFaceFishMesh mesh = PerFaceFishMesh.load(SeaDrake.ID);
    private final Map<Clip, AnimationDefinition> clips = ReefFishArt.loadAnimations(SeaDrake.ID, "default", Clip.class);
    private final Vector3f animationVector = new Vector3f();
    private final ModelPart body = part("body");
    private final ModelPart head = part("head");
    private final ModelPart foreLeft = part("fore_left");
    private final ModelPart foreRight = part("fore_right");
    private final ModelPart hindLeft = part("hind_left");
    private final ModelPart hindRight = part("hind_right");
    private final ModelPart[] joints = Arrays.stream(JOINTS).map(joint -> part(joint.name().toLowerCase(Locale.ROOT)))
            .toArray(ModelPart[]::new);
    private final List<ModelPart> biteParts = clips.get(Clip.BITE).boneAnimations().keySet().stream().map(this::part).toList();

    public SeaDrakeModel() {
        super(RenderType::entityCutout);
    }

    private ModelPart part(String name) {
        return getAnyDescendantWithName(name).orElseThrow();
    }

    @Override
    public ModelPart root() {
        return mesh.pose();
    }

    @Override
    public void setupAnim(SeaDrake drake, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        if (!drake.isAlive() || !drake.isInWater() || drake.isNoAi()) {
            return;
        }
        if (drake.attack() == SeaDrake.Attack.TAIL) {
            float swing = SeaDrakeTailSweep.swing(drake.attackTicks(ageInTicks));
            for (int i = 0; i < joints.length; i++) {
                joints[i].yRot += JOINTS[i].rotation(swing);
            }
            return;
        }

        float transition = drake.tickCount <= BLEND_TICKS ? 1.0F
                : Math.min(1.0F, drake.motionTicks(ageInTicks) / BLEND_TICKS);
        float chase = drake.motion() == Motion.PREDATE ? transition : 1.0F - transition;
        animate(Clip.SWIM, ageInTicks, 1.0F - chase);
        animate(Clip.CHASE, ageInTicks, chase);
        if (drake.attack() == SeaDrake.Attack.BITE) {
            biteParts.forEach(ModelPart::resetPose);
            animate(Clip.BITE, drake.attackTicks(ageInTicks), 1.0F);
        } else {
            turn(drake, Mth.clamp(ageInTicks - drake.tickCount, 0.0F, 1.0F));
        }
    }

    private void turn(SeaDrake drake, float partialTick) {
        float bodyYaw = drake.historicalYaw(4, partialTick);
        float bodyPitch = drake.historicalPitch(4, partialTick);
        float renderedYaw = Mth.rotLerp(partialTick, drake.yRotO, drake.getYRot());
        float renderedPitch = Mth.clamp(Mth.lerp(partialTick, drake.xRotO, drake.getXRot()),
                -SeaDrake.MAX_SWIM_PITCH, SeaDrake.MAX_SWIM_PITCH);
        steer(body, bodyYaw - renderedYaw, bodyPitch - renderedPitch, 24.0F, 16.0F);

        float parentYaw = bodyYaw;
        float parentPitch = bodyPitch;
        for (int i = 0; i < joints.length; i++) {
            int delay = (i + 1) * 2;
            float yaw = drake.historicalYaw(delay, partialTick);
            float pitch = drake.historicalPitch(delay, partialTick);
            steer(joints[i], yaw - parentYaw, pitch - parentPitch, 12.0F, 9.0F);
            parentYaw = yaw;
            parentPitch = pitch;
        }
        steer(head, drake.historicalYaw(0, partialTick) - drake.historicalYaw(2, partialTick),
                drake.historicalPitch(0, partialTick) - drake.historicalPitch(2, partialTick), 12.0F, 9.0F);
        bankFins(drake, foreLeft, foreRight, 2, partialTick);
        bankFins(drake, hindLeft, hindRight, 6, partialTick);
    }

    private static void steer(ModelPart part, float yaw, float pitch, float yawLimit, float pitchLimit) {
        part.yRot -= Mth.clamp(Mth.wrapDegrees(yaw), -yawLimit, yawLimit) * Mth.DEG_TO_RAD;
        part.xRot += Mth.clamp(pitch, -pitchLimit, pitchLimit) * Mth.DEG_TO_RAD;
    }

    private static void bankFins(SeaDrake drake, ModelPart left, ModelPart right, int delay, float partialTick) {
        float change = Mth.wrapDegrees(drake.historicalYaw(delay, partialTick) - drake.historicalYaw(delay + 2, partialTick));
        float turn = Mth.clamp(change, -12.0F, 12.0F) * Mth.DEG_TO_RAD;
        left.yRot += turn * 0.45F;
        right.yRot -= turn * 0.45F;
        left.zRot += turn * 0.35F;
        right.zRot += turn * 0.35F;
    }

    private void animate(Clip clip, float ticks, float weight) {
        if (weight > 0.0F) {
            KeyframeAnimations.animate(this, clips.get(clip), (long) (ticks * 50.0F), weight, animationVector);
        }
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        mesh.render(stack, buffer, light, overlay, red, green, blue, alpha);
    }

    private enum Clip {
        SWIM, CHASE, BITE, TURN_LEFT, TURN_RIGHT, SHARP_TURN_LEFT, SHARP_TURN_RIGHT, UTURN_LEFT, UTURN_RIGHT
    }
}
