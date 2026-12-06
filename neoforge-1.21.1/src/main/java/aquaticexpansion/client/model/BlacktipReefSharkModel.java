package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.AbstractMarinePredator.Motion;
import aquaticexpansion.entity.fish.BlacktipReefShark;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class BlacktipReefSharkModel extends HierarchicalModel<BlacktipReefShark> {
    private final ModelPart root;
    private final Map<Motion, AnimationDefinition> animations;
    private final Vector3f animationVector = new Vector3f();

    public BlacktipReefSharkModel(ModelPart root, Map<Motion, AnimationDefinition> animations) {
        super(RenderType::entityCutout);
        this.root = root;
        this.animations = animations;
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(BlacktipReefShark shark, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        if (StrandingAnimations.animate(this, shark, ageInTicks, animationVector)) {
            return;
        }
        if (!shark.isInWater() || !shark.isAlive() || shark.isNoAi()) {
            return;
        }
        Motion motion = shark.motion();
        AnimationDefinition bite = animations.get(Motion.BITE);
        float biteTicks = shark.biteAnimationTicks(ageInTicks);
        if (motion != Motion.FLEE && biteTicks >= 0 && biteTicks < bite.lengthInSeconds() * 20.0F) {
            KeyframeAnimations.animate(this, bite, (long) (biteTicks * 50.0F), 1.0F, animationVector);
        } else {
            AnimationDefinition animation = animations.getOrDefault(motion, animations.get(Motion.SWIM));
            KeyframeAnimations.animate(this, animation, (long) (shark.motionTicks(ageInTicks) * 50.0F),
                    1.0F, animationVector);
        }
    }
}
