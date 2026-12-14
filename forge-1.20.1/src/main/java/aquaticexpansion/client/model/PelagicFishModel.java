package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.AbstractMarineFish;
import aquaticexpansion.entity.fish.AntarcticToothfish;
import aquaticexpansion.entity.fish.Sailfish;
import aquaticexpansion.entity.fish.SkipjackTuna;
import aquaticexpansion.entity.fish.Tuna;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class PelagicFishModel extends HierarchicalModel<AbstractMarineFish> {
    public static final String TUNA_ART = "bluefin_tuna";
    private final ModelPart root;
    private final PerFaceFishMesh mesh;
    private final Map<Clip, AnimationDefinition> animations;
    private final Vector3f animationVector = new Vector3f();

    public PelagicFishModel(ModelPart root, Map<Clip, AnimationDefinition> animations) {
        this(root, null, animations);
    }

    public static PelagicFishModel perFace(String species, Map<Clip, AnimationDefinition> animations) {
        PerFaceFishMesh mesh = PerFaceFishMesh.load(species);
        return new PelagicFishModel(mesh.pose(), mesh, animations);
    }

    private PelagicFishModel(ModelPart root, PerFaceFishMesh mesh, Map<Clip, AnimationDefinition> animations) {
        super(RenderType::entityCutout);
        this.root = root;
        this.mesh = mesh;
        this.animations = animations;
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        if (mesh != null) {
            mesh.render(stack, buffer, light, overlay, red, green, blue, alpha);
        } else {
            super.renderToBuffer(stack, buffer, light, overlay, red, green, blue, alpha);
        }
    }

    @Override
    public void setupAnim(AbstractMarineFish fish, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        if (StrandingAnimations.animate(this, fish, ageInTicks, animationVector)
                || !fish.isInWater() || !fish.isAlive() || fish.isNoAi()) {
            return;
        }
        if (fish instanceof Sailfish sailfish) {
            animateSailfish(sailfish, ageInTicks);
        } else if (fish instanceof Tuna tuna) {
            animateTuna(tuna, ageInTicks);
        } else if (fish instanceof AntarcticToothfish toothfish) {
            animateToothfish(toothfish, ageInTicks);
        } else if (fish instanceof SkipjackTuna tuna) {
            sample(tuna.isFleeing() ? Clip.FLEE : Clip.SWIM, ageInTicks * 50.0F);
        }
    }

    private void animateTuna(Tuna tuna, float ageInTicks) {
        float partial = ageInTicks - tuna.tickCount;
        float blend = tuna.swimBlend(partial);
        // Both loops use one phase. The faster clip is exactly half as long.
        float phase = tuna.swimPhaseTicks(partial);
        sample(Clip.SWIM, phase * 50, 1 - blend);
        sample(Clip.FLEE, phase * 25, blend);
        float turn = tuna.turnStrength();
        sample(turn < 0 ? Clip.TURN_LEFT : Clip.TURN_RIGHT, tuna.turnTicks(ageInTicks) * 50, Math.abs(turn));
        if (tuna.motion() == Tuna.Motion.PREDATE) {
            sample(Clip.BITE, tuna.biteTicks(ageInTicks) * 50, 1);
        }
    }

    private void animateToothfish(AntarcticToothfish fish, float ageInTicks) {
        boolean fast = fish.motion() == AntarcticToothfish.Motion.PREDATE || fish.motion() == AntarcticToothfish.Motion.FLEE;
        sample(fast ? Clip.BURST_SWIM : Clip.SWIM, ageInTicks * 50.0F);
        float biteTime = fish.biteAnimationTicks(ageInTicks) * 50.0F;
        if (biteTime >= 0 && biteTime < animations.get(Clip.BITE).lengthInSeconds() * 1000.0F) {
            // Bite overrides the two head tracks, leaving the swimming pose on the rest of the model.
            getAnyDescendantWithName("head").orElseThrow().resetPose();
            getAnyDescendantWithName("lower_jaw").orElseThrow().resetPose();
            sample(Clip.BITE, biteTime);
        }
    }

    private void animateSailfish(Sailfish fish, float ageInTicks) {
        boolean folding = fish.isSailFolding();
        sample(folding ? Clip.BURST_SWIM : Clip.SWIM, ageInTicks * 50.0F);

        float openness = fish.sailOpenness(ageInTicks - fish.tickCount);
        if (openness >= 1.0F) {
            sample(Clip.SAIL_OPEN, 0);
        } else if (openness <= 0.0F) {
            sample(Clip.SAIL_CLOSED, 0);
        } else {
            Clip transition = folding ? Clip.FOLD_SAIL : Clip.DEPLOY_SAIL;
            float progress = folding ? 1.0F - openness : openness;
            sample(transition, progress * animations.get(transition).lengthInSeconds() * 1000.0F);
        }

        // Bite moves the head and jaw while the rear body and sail continue their own clips.
        float biteTime = fish.biteAnimationTicks(ageInTicks) * 50.0F;
        if (fish.motion() != Sailfish.Motion.FLEE && biteTime >= 0
                && biteTime < animations.get(Clip.BITE).lengthInSeconds() * 1000.0F) {
            sample(Clip.BITE, biteTime);
        }
    }

    private void sample(Clip clip, float milliseconds) {
        KeyframeAnimations.animate(this, animations.get(clip), (long) milliseconds, 1.0F, animationVector);
    }

    private void sample(Clip clip, float milliseconds, float weight) {
        var animation = animations.get(clip);
        if (weight > 0 && milliseconds >= 0 && (animation.looping() || milliseconds < animation.lengthInSeconds() * 1000)) {
            KeyframeAnimations.animate(this, animation, (long) milliseconds, weight, animationVector);
        }
    }

    public enum Clip {
        SWIM, FLEE, BURST_SWIM, SAIL_OPEN, SAIL_CLOSED, FOLD_SAIL, DEPLOY_SAIL, BITE, TURN_LEFT, TURN_RIGHT
    }
}
