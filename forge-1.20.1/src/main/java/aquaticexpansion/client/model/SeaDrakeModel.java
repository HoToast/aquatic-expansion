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
import java.util.WeakHashMap;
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
    private final Map<LandClip, AnimationDefinition> land = ReefFishArt.loadAnimations(SeaDrake.ID, "land", LandClip.class);
    private final Map<SeaDrake, GroundPose> grounded = new WeakHashMap<>();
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
        if (!drake.isAlive()) {
            return;
        }
        GroundPose pose = grounded.computeIfAbsent(drake, ignored -> new GroundPose());
        pose.sample(drake);
        if (pose.previous > 0 || pose.contact > 0) {
            float partial = Mth.clamp(ageInTicks - drake.tickCount, 0, 1);
            float weight = Mth.lerp(partial, pose.previous, pose.contact);
            if (weight > 0) {
                float walking = Mth.lerp(partial, pose.lastMove, pose.move);
                float phase = pose.phase + pose.step * partial;
                playLand(LandClip.LAND_IDLE, drake.isNoAi() ? 0 : ageInTicks, weight * (1 - walking));
                playLand(LandClip.LAND_CRAWL, phase, weight * walking);
                float steering = Mth.lerp(partial, pose.lastTurn, pose.turn);
                playLand(steering < 0 ? LandClip.LAND_STEER_LEFT : LandClip.LAND_STEER_RIGHT,
                        phase, weight * walking * Math.abs(steering));
                // Roll the tail onto its side before lowering the belly.
                body.y = body.getInitialPose().y + (body.y - body.getInitialPose().y) * weight;
                for (int i = joints.length - 3; i < joints.length; i++) {
                    joints[i].zRot *= 2 - weight;
                }
                if (!drake.isNoAi()) animate(Clip.SWIM, ageInTicks, 1 - weight);
                return;
            }
        }
        if (!drake.isInWater() || drake.isNoAi()) return;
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

    private enum LandClip { LAND_IDLE, LAND_CRAWL, LAND_STEER_LEFT, LAND_STEER_RIGHT }

    private void playLand(LandClip action, float ticks, float weight) {
        if (weight > 0) KeyframeAnimations.animate(this, land.get(action), Math.round(ticks * 50), weight, animationVector);
    }

    // Model instances are shared. Each visible animal needs its own landing and stride phase.
    private static final class GroundPose {
        private int tick = -1;
        private float contact, previous, move, lastMove, turn, lastTurn, phase, step;

        void sample(SeaDrake drake) {
            if (tick == drake.tickCount) return;
            boolean dry = !drake.isInWater() && drake.onGround();
            if (tick < 0 || tick + 1 != drake.tickCount) {
                contact = dry ? 1 : 0;
                phase = 17;
                move = turn = step = 0;
            }
            tick = drake.tickCount;
            previous = contact;
            contact = Mth.approach(contact, dry ? 1 : 0, 1 / 6.0F);
            lastMove = move;
            lastTurn = turn;
            phase = (phase + step) % 38;
            double distance = Math.hypot(drake.getX() - drake.xo, drake.getZ() - drake.zo);
            float speed = dry && !drake.isNoAi() && distance < 0.6 ? (float) distance : 0;
            move = Mth.approach(move, Mth.clamp(speed / 0.008F, 0, 1), 0.2F);
            turn = Mth.approach(turn, Mth.clamp(Mth.wrapDegrees(drake.yBodyRot - drake.yBodyRotO) / 6, -1, 1), 0.25F);
            step = Math.min(1.75F, speed * 76);
        }
    }

    private enum Clip {
        SWIM, CHASE, BITE, TURN_LEFT, TURN_RIGHT, SHARP_TURN_LEFT, SHARP_TURN_RIGHT, UTURN_LEFT, UTURN_RIGHT
    }
}
