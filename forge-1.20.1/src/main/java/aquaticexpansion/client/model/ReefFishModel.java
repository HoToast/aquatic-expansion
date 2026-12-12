package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.AbstractBreedableMarineFish;
import aquaticexpansion.entity.fish.AbstractBreedableMarineFish.Motion;
import aquaticexpansion.entity.fish.Grouper;
import aquaticexpansion.entity.fish.SeaBream;
import aquaticexpansion.entity.fish.Sturgeon;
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
    private enum Turn { TURN_LEFT, TURN_RIGHT }

    private static final class BreamTurns {
        static final Map<Turn, AnimationDefinition> CLIPS = ReefFishArt.loadAnimations(SeaBream.ID, "turn", Turn.class);
    }

    private static final float STURGEON_BLEND_TICKS = 3.0F;
    private final ModelPart root;
    private final String appearance;
    private final Map<Motion, AnimationDefinition> animations;
    private final Vector3f animationVector = new Vector3f();
    @Nullable private final PerFaceFishMesh mesh;

    public ReefFishModel(ModelPart root, String appearance, Map<Motion, AnimationDefinition> animations) {
        this(root, appearance, animations, null);
    }

    public static ReefFishModel perFace(String species, String appearance, String meshName,
                                        Map<Motion, AnimationDefinition> animations) {
        var mesh = PerFaceFishMesh.load(species, meshName);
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
        var clip = animations.getOrDefault(motion, animations.get(Motion.SWIM));
        float motionTicks = fish.motionTicks(ageInTicks);
        if (fish instanceof SeaBream bream) {
            float blend = bream.swimBlend(ageInTicks);
            animate(clip, motionTicks, blend);
            float strength = bream.turnStrength();
            float ticks = bream.turnTicks(ageInTicks);
            var turn = BreamTurns.CLIPS.get(strength > 0 ? Turn.TURN_RIGHT : Turn.TURN_LEFT);
            if (strength != 0 && ticks >= 0 && ticks < turn.lengthInSeconds() * 20.0F) {
                animate(turn, ticks, Math.abs(strength) * blend);
            }
            return;
        }
        if (fish instanceof Sturgeon) {
            float blend = fish.tickCount <= STURGEON_BLEND_TICKS ? 1.0F : Math.min(1.0F, motionTicks / STURGEON_BLEND_TICKS);
            if (blend < 1.0F) {
                Motion previous = motion == Motion.FLEE ? Motion.SWIM : Motion.FLEE;
                animate(animations.get(previous), ageInTicks, 1.0F - blend);
            }
            animate(clip, ageInTicks, blend);
            return;
        }
        animate(clip, motionTicks);
    }

    private void animate(AnimationDefinition animation, float ticks) {
        animate(animation, ticks, 1.0F);
    }

    private void animate(AnimationDefinition animation, float ticks, float weight) {
        KeyframeAnimations.animate(this, animation, (long) (ticks * 50.0F), weight, animationVector);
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
