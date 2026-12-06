package aquaticexpansion.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;

// Uses vanilla ModelPart for animation poses and keeps each source face's atlas UV.
record PerFaceFishMesh(String name, ModelPart pose, List<float[]> quads, List<PerFaceFishMesh> children) {
    static PerFaceFishMesh load(String species) {
        return load(species, "mesh");
    }

    static PerFaceFishMesh load(String species, String fileName) {
        return bake(ReefFishArt.read("models/entity/" + species + "/" + fileName + ".json", Part.class));
    }

    private static PerFaceFishMesh bake(Part part) {
        List<PerFaceFishMesh> children = part.children().stream().map(PerFaceFishMesh::bake).toList();
        Map<String, ModelPart> childPoses = new HashMap<>();
        for (PerFaceFishMesh child : children) {
            childPoses.put(child.name(), child.pose());
        }
        // The source uses a separate UV rectangle for each face. ModelPart handles bone poses,
        // while the mesh retains the delivered UVs and uses the same bone transforms when drawn.
        ModelPart pose = new ModelPart(List.of(), childPoses);
        var pivot = part.pivot();
        pose.setInitialPose(PartPose.offset(pivot[0], pivot[1], pivot[2]));
        pose.resetPose();
        return new PerFaceFishMesh(part.name(), pose, part.quads(), children);
    }

    private record Part(String name, float[] pivot, List<float[]> quads, List<Part> children) { }

    void render(PoseStack stack, VertexConsumer buffer, int light, int overlay,
                        float red, float green, float blue, float alpha) {
        stack.pushPose();
        pose.translateAndRotate(stack);
        var transform = stack.last();
        for (float[] quad : quads) {
            // Each row contains the face normal and four groups of local XYZ and atlas UV.
            for (int vertex = 3; vertex < quad.length; vertex += 5) {
                buffer.vertex(transform.pose(), quad[vertex], quad[vertex + 1], quad[vertex + 2])
                        .color(red, green, blue, alpha).uv(quad[vertex + 3], quad[vertex + 4])
                        .overlayCoords(overlay).uv2(light)
                        .normal(transform.normal(), quad[0], quad[1], quad[2]).endVertex();
            }
        }
        for (PerFaceFishMesh child : children) {
            child.render(stack, buffer, light, overlay, red, green, blue, alpha);
        }
        stack.popPose();
    }
}
