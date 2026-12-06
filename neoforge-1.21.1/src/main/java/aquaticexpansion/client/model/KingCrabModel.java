package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.KingCrab;
import aquaticexpansion.entity.fish.KingCrab.Motion;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class KingCrabModel extends HierarchicalModel<KingCrab> {
    private final ModelPart root;
    private final Map<Motion, AnimationDefinition> animations;
    private final Vector3f animationVector = new Vector3f();

    public KingCrabModel(ModelPart root, Map<Motion, AnimationDefinition> animations) {
        super(RenderType::entityCutout);
        this.root = root;
        this.animations = animations;
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(KingCrab crab, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        if (crab.isAlive()) {
            KeyframeAnimations.animate(this, animations.get(crab.motion()),
                    (long) (crab.motionTicks(ageInTicks) * 50.0F), 1.0F, animationVector);
        }
    }
}
