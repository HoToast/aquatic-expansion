package aquaticexpansion.client.model;

import aquaticexpansion.entity.monster.SkeletonFish;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class SkeletonFishModel extends HierarchicalModel<SkeletonFish> {
    private enum Clip { IDLE, SWIM, BITE, FLOP, HURT, DEATH }

    private final PerFaceFishMesh mesh = PerFaceFishMesh.load(SkeletonFish.ID);
    private final Map<Clip, AnimationDefinition> clips = ReefFishArt.loadAnimations(SkeletonFish.ID, "default", Clip.class);
    private final Vector3f animationVector = new Vector3f();

    public SkeletonFishModel() { super(RenderType::entityCutout); }

    @Override public ModelPart root() { return mesh.pose(); }

    @Override
    public void setupAnim(SkeletonFish fish, float swing, float amount, float age, float yaw, float pitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        float partial = age - fish.tickCount;
        float bite = fish.biteTicks(partial);
        float flop = fish.flopTicks(partial);
        float hurt = fish.hurtDuration - fish.hurtTime + partial;
        if (fish.isDeadOrDying()) play(Clip.DEATH, Math.max(0, fish.deathTime - 1 + partial));
        else if (active(Clip.BITE, bite) && flop < 0) play(Clip.BITE, bite);
        else if (fish.hurtTime > 0 && active(Clip.HURT, hurt)) play(Clip.HURT, hurt);
        else if (flop >= 0) play(Clip.FLOP, flop);
        else play(amount > 0.03F ? Clip.SWIM : Clip.IDLE, age);
    }

    private boolean active(Clip clip, float ticks) {
        return ticks >= 0 && ticks < clips.get(clip).lengthInSeconds() * 20;
    }

    private void play(Clip clip, float ticks) {
        KeyframeAnimations.animate(this, clips.get(clip), (long) (ticks * 50), 1.0F, animationVector);
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        mesh.render(stack, buffer, light, overlay, red, green, blue, alpha);
    }
}
