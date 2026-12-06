package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.BurrowingCrab;
import aquaticexpansion.entity.fish.BurrowingCrab.Action;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class BurrowingCrabModel extends HierarchicalModel<BurrowingCrab> {
    private final PerFaceFishMesh mesh;
    private final Map<Action, AnimationDefinition> clips;
    private final Vector3f animationVector = new Vector3f();

    public BurrowingCrabModel(String species) {
        super(RenderType::entityCutout);
        mesh = PerFaceFishMesh.load(species);
        clips = ReefFishArt.loadAnimations(species, "default", Action.class);
    }

    @Override
    public ModelPart root() {
        return mesh.pose();
    }

    @Override
    public void setupAnim(BurrowingCrab fish, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        var clip = clips.get(fish.action());
        if (clip != null) KeyframeAnimations.animate(this, clip, fish.actionMillis(ageInTicks - fish.tickCount), 1.0F, animationVector);
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        mesh.render(stack, buffer, light, overlay, red, green, blue, alpha);
    }
}
