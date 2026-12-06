package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.Barracuda;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class BarracudaModel extends HierarchicalModel<Barracuda> {
    private final ModelPart root;
    private final Map<Clip, AnimationDefinition> animations;
    private final Vector3f animationVector = new Vector3f();

    public BarracudaModel(ModelPart root, Map<Clip, AnimationDefinition> animations) {
        super(RenderType::entityCutout);
        this.root = root;
        this.animations = animations;
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Barracuda fish, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        if (StrandingAnimations.animate(this, fish, ageInTicks, animationVector)) {
            return;
        }
        if (!fish.isAlive() || !fish.isInWater() || fish.isNoAi()) {
            return;
        }
        Clip state = fish.isDashing() ? Clip.DASH : Clip.SWIM;
        animate(animations.get(state), fish.movementAnimationTicks(ageInTicks));

        // The bite only moves the jaws, so the tail keeps swimming underneath it.
        AnimationDefinition bite = animations.get(Clip.BITE);
        float biteTicks = fish.biteAnimationTicks(ageInTicks);
        if (biteTicks >= 0 && biteTicks < bite.lengthInSeconds() * 20.0F) {
            animate(bite, biteTicks);
        }
    }

    private void animate(AnimationDefinition animation, float ticks) {
        KeyframeAnimations.animate(this, animation, (long) (ticks * 50.0F), 1.0F, animationVector);
    }

    public enum Clip {
        SWIM, DASH, BITE
    }
}
