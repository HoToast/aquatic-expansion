package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.Cuttlefish;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class CuttlefishModel extends HierarchicalModel<Cuttlefish> {
    private final ModelPart root;
    private final Map<Clip, AnimationDefinition> animations;
    private final Vector3f animationVector = new Vector3f();

    public CuttlefishModel(ModelPart root, Map<Clip, AnimationDefinition> animations) {
        super(RenderType::entityCutout);
        this.root = root;
        this.animations = animations;
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Cuttlefish fish, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        if (StrandingAnimations.animate(this, fish, ageInTicks, animationVector)) {
            return;
        }
        if (!fish.isAlive()) {
            return;
        }
        AnimationDefinition squirt = animations.get(Clip.SQUIRT);
        float squirtTicks = fish.squirtAnimationTicks(ageInTicks);
        float squirtDuration = squirt.lengthInSeconds() * 20;
        if (squirtTicks >= 0 && squirtTicks < squirtDuration) {
            animate(squirt, squirtTicks);
        } else if (fish.isInWater() && !fish.isNoAi()) {
            Clip movement = fish.isFleeing() ? Clip.FLEE : Clip.SWIM;
            // The squirt ends in the first fleeing pose. Start its movement loop from that pose.
            float ticks = fish.movementAnimationTicks(ageInTicks);
            animate(animations.get(movement), Math.min(ticks, squirtTicks - squirtDuration));
        }
    }

    private void animate(AnimationDefinition animation, float ticks) {
        KeyframeAnimations.animate(this, animation, (long) (ticks * 50), 1.0F, animationVector);
    }

    public enum Clip {
        SWIM, FLEE, SQUIRT
    }
}
