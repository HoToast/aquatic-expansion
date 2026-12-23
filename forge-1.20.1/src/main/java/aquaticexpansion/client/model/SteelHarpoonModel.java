package aquaticexpansion.client.model;

import aquaticexpansion.AquaticExpansion;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.resources.ResourceLocation;

/** Local +Y runs from the cutting point to the tail. Both render paths use the same mesh. */
public final class SteelHarpoonModel {
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            AquaticExpansion.MOD_ID, "textures/entity/harpoon/steel_harpoon.png");
    private final PerFaceFishMesh mesh = PerFaceFishMesh.load("harpoon", "steel_harpoon");

    public void render(PoseStack pose, VertexConsumer out, int light, int overlay) {
        mesh.render(pose, out, light, overlay, 1, 1, 1, 1);
    }
}
