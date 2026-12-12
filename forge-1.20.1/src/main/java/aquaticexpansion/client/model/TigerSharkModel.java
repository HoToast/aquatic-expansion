package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.TigerShark;
import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

public final class TigerSharkModel extends HierarchicalModel<TigerShark> {
    private final ModelPart root;
    private final Map<Clip, AnimationDefinition> animations;
    private final Vector3f animationVector = new Vector3f();
    // Renderers share one model. Keep a separate, short heading trail per visible shark.
    private final Map<TigerShark, HeadingTrail> trails = new WeakHashMap<>();
    private final ModelPart[] spine;

    public TigerSharkModel(ModelPart root, Map<Clip, AnimationDefinition> animations) {
        super(RenderType::entityCutout);
        this.root = root;
        this.animations = animations;
        String[] joints = {"head", "body", "mid_body", "rear_body", "tail_base", "tail_mid", "peduncle", "caudal_fin"};
        // The blacktip fallback has no articulated midsection.
        spine = getAnyDescendantWithName("mid_body").isPresent() && getAnyDescendantWithName("peduncle").isPresent()
                ? Arrays.stream(joints).map(name -> getAnyDescendantWithName(name).orElseThrow())
                        .toArray(ModelPart[]::new)
                : new ModelPart[0];
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(TigerShark shark, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        if (!shark.isInWater() || !shark.isAlive() || shark.isStranded() || shark.isNoAi()) {
            trails.remove(shark);
        } else if (spine.length > 0) {
            trails.computeIfAbsent(shark, ignored -> new HeadingTrail()).record(shark);
        }
        if (StrandingAnimations.animate(this, shark, ageInTicks, animationVector)) {
            return;
        }
        if (!shark.isAlive()) {
            return;
        }
        AnimationDefinition hurt = animations.get(Clip.HURT);
        float hurtTicks = shark.hurtAnimationTicks(ageInTicks);
        if (isPlaying(hurt, hurtTicks)) {
            animate(hurt, hurtTicks);
            return;
        }
        if (!shark.isInWater() || shark.isNoAi()) {
            return;
        }
        AnimationDefinition bite = animations.get(Clip.BITE);
        float biteTicks = shark.biteAnimationTicks(ageInTicks);
        boolean biting = isPlaying(bite, biteTicks);
        if (biting && spine.length == 0) {
            animate(bite, biteTicks);
            return;
        }
        Clip movement = switch (shark.motion()) {
            case PREDATE -> Clip.CHASE;
            case INVESTIGATE -> Clip.INVESTIGATE;
            default -> Clip.SWIM;
        };
        AnimationDefinition animation = animations.getOrDefault(movement, animations.get(Clip.SWIM));
        if (animation != null) {
            animate(animation, shark.motionTicks(ageInTicks));
        }
        HeadingTrail trail = trails.get(shark);
        if (trail != null) {
            trail.bend(spine, Mth.clamp(ageInTicks - shark.tickCount, 0.0F, 1.0F));
        }
        // Bite only animates the two jaw bones. Keep the propulsive wave and turn underneath it.
        if (biting) {
            animate(bite, biteTicks);
        }
    }

    private static final class HeadingTrail {
        private static final int[] DELAYS = {0, 1, 3, 5, 7, 9, 11, 13};
        private static final float[] LIMITS = {0, 6, 7, 8, 9, 10, 11, 12};
        private final float[] yaw = new float[DELAYS[DELAYS.length - 1] + 2];
        private int lastTick = -1;

        void record(TigerShark shark) {
            int elapsed = shark.tickCount - lastTick;
            if (lastTick < 0 || elapsed < 0 || elapsed >= yaw.length) {
                Arrays.fill(yaw, shark.yBodyRotO);
            } else if (elapsed > 0) {
                System.arraycopy(yaw, 0, yaw, elapsed, yaw.length - elapsed);
                Arrays.fill(yaw, 0, elapsed, shark.yBodyRotO);
            }
            yaw[1] = shark.yBodyRotO;
            yaw[0] = shark.yBodyRot;
            lastTick = shark.tickCount;
        }

        private float heading(int delay, float partial) {
            return Mth.rotLerp(partial, yaw[delay + 1], yaw[delay]);
        }

        void bend(ModelPart[] joints, float partial) {
            // Head is a child of the front body, not the parent of the spine.
            float previous = heading(0, partial);
            for (int i = 1; i < joints.length; i++) {
                float next = heading(DELAYS[i], partial);
                // ModelPart yaw adds to entity yaw after the living renderer's X/Y flip.
                float delta = Mth.clamp(Mth.wrapDegrees(next - previous), -LIMITS[i], LIMITS[i]);
                joints[i].yRot += delta * Mth.DEG_TO_RAD;
                if (i == 1) {
                    joints[0].yRot -= delta * Mth.DEG_TO_RAD;
                }
                previous = next;
            }
        }
    }

    private boolean isPlaying(AnimationDefinition animation, float ticks) {
        return animation != null && ticks >= 0 && ticks < animation.lengthInSeconds() * 20.0F;
    }

    private void animate(AnimationDefinition animation, float ticks) {
        KeyframeAnimations.animate(this, animation, (long) (ticks * 50.0F), 1.0F, animationVector);
    }

    public enum Clip {
        SWIM, CHASE, BITE, HURT, INVESTIGATE
    }
}
