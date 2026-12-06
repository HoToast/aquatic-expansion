package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.TigerShark;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class TigerSharkModel extends HierarchicalModel<TigerShark> {
    private final ModelPart root;
    private final Map<Clip, AnimationDefinition> animations;
    private final Vector3f animationVector = new Vector3f();

    public TigerSharkModel(ModelPart root, Map<Clip, AnimationDefinition> animations) {
        super(RenderType::entityCutout);
        this.root = root;
        this.animations = animations;
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(TigerShark shark, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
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
        if (isPlaying(bite, biteTicks)) {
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
