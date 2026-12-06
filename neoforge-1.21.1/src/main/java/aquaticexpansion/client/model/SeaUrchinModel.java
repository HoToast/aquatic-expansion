package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.SeaUrchin;
import aquaticexpansion.entity.fish.SeaUrchin.Motion;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class SeaUrchinModel extends HierarchicalModel<SeaUrchin> {
    private final ModelPart root;
    private final Map<Motion, AnimationDefinition> animations;
    private final Vector3f animationVector = new Vector3f();

    public SeaUrchinModel(ModelPart root, Map<Motion, AnimationDefinition> animations) {
        super(RenderType::entityCutout);
        this.root = root;
        this.animations = animations;
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(SeaUrchin urchin, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        if (urchin.isAlive()) {
            KeyframeAnimations.animate(this, animations.get(urchin.motion()),
                    (long) (urchin.motionTicks(ageInTicks) * 50.0F), 1.0F, animationVector);
        }
    }
}
