package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.AbstractBreedableMarineFish;
import aquaticexpansion.entity.fish.AbstractBreedableMarineFish.Motion;
import aquaticexpansion.entity.fish.Grouper;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class ReefFishModel extends HierarchicalModel<AbstractBreedableMarineFish> {
    private final ModelPart root;
    private final String appearance;
    private final Map<Motion, AnimationDefinition> animations;
    private final Vector3f animationVector = new Vector3f();
    @Nullable private final PerFaceFishMesh mesh;

    public ReefFishModel(ModelPart root, String appearance, Map<Motion, AnimationDefinition> animations) {
        this(root, appearance, animations, null);
    }

    public static ReefFishModel perFace(String species, String appearance, Map<Motion, AnimationDefinition> animations) {
        var mesh = PerFaceFishMesh.load(species, appearance);
        return new ReefFishModel(mesh.pose(), appearance, animations, mesh);
    }

    private ReefFishModel(ModelPart root, String appearance, Map<Motion, AnimationDefinition> animations,
                          @Nullable PerFaceFishMesh mesh) {
        super(RenderType::entityCutout);
        this.root = root;
        this.appearance = appearance;
        this.animations = animations;
        this.mesh = mesh;
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(AbstractBreedableMarineFish fish, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        if (StrandingAnimations.animate(this, fish, appearance, ageInTicks, animationVector)) {
            return;
        }
        if (!fish.isInWater() || !fish.isAlive() || fish.isNoAi()) {
            return;
        }
        Motion motion = fish.motion();
        if (fish instanceof Grouper grouper && motion != Motion.FLEE) {
            AnimationDefinition bite = animations.get(Motion.STRIKE);
            float biteTicks = grouper.biteAnimationTicks(ageInTicks);
            if (biteTicks >= 0.0F && biteTicks < bite.lengthInSeconds() * 20.0F) {
                animate(bite, biteTicks);
                return;
            }
        }
        animate(animations.getOrDefault(motion, animations.get(Motion.SWIM)), fish.motionTicks(ageInTicks));
    }

    private void animate(AnimationDefinition animation, float ticks) {
        KeyframeAnimations.animate(this, animation, (long) (ticks * 50.0F), 1.0F, animationVector);
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        if (mesh == null) {
            super.renderToBuffer(stack, buffer, light, overlay, red, green, blue, alpha);
        } else {
            mesh.render(stack, buffer, light, overlay, red, green, blue, alpha);
        }
    }
}
