package aquaticexpansion.client.model;

import aquaticexpansion.mako.MakoEntity;
import aquaticexpansion.mako.MakoModule;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Each overlay is a sparse subtree of the chassis. Never bake combinations of loadouts. */
final class MakoLayers {
    private static final ResourceLocation[] DAMAGE = {
            MakoModel.texture("damage/stage_1"), MakoModel.texture("damage/stage_2"), MakoModel.texture("damage/stage_3")
    };
    private final Map<ResourceLocation, Layer> parts = new HashMap<>();
    private final PerFaceFishMesh hullWear = load("damage_hull"), plateWear = load("damage_plate");

    private static PerFaceFishMesh load(String name) {
        var mesh = PerFaceFishMesh.load("mako_01", "modules/" + name);
        MakoModel.reverseWinding(mesh);
        return mesh;
    }

    private record Layer(PerFaceFishMesh mesh, ResourceLocation texture) {
        Layer(ResourceLocation name) {
            this(load(name.getPath()), MakoModel.texture("modules/" + name.getPath()));
        }
    }

    private Layer layer(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof MakoModule module)) return null;
        return parts.computeIfAbsent(module.model(), Layer::new);
    }

    void exhaust(MakoEntity m, PoseStack pose, float partial) {
        var jet = layer(m.installedThruster());
        if (jet == null) return;
        var mount = jet.mesh.pose().getChild("pelvis").getChild("torso").getChild("mount_thruster");
        mount.translateAndRotate(pose);
        for (String port : PORTS) {
            pose.pushPose();
            mount.getChild(port).translateAndRotate(pose);
            MakoTurbine.emit(m, pose.last().pose(), partial);
            pose.popPose();
        }
    }

    private static final String[] PORTS = {"exhaust_left", "exhaust_right"};

    void draw(MakoModel base, MakoEntity m, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var jet = m.installedThruster().getItem() instanceof MakoModule.Thruster ? layer(m.installedThruster()) : null;
        var plate = m.installedPlating().getItem() instanceof MakoModule.Armor ? layer(m.installedPlating()) : null;
        if (jet != null) {
            var mount = jet.mesh.pose().getChild("pelvis").getChild("torso").getChild("mount_thruster");
            float angle = MakoTurbine.angle(m, partial);
            mount.getChild("turbine_left").zRot = angle;
            mount.getChild("turbine_right").zRot = -angle;
            drawLayer(base, jet.mesh, jet.texture, pose, buffers, light, overlay);
        }
        if (plate != null) drawLayer(base, plate.mesh, plate.texture, pose, buffers, light, overlay);
        int stage = MakoEntity.damageStage(m.hp());
        if (stage != 0) {
            var damage = DAMAGE[stage - 1];
            drawLayer(base, hullWear, damage, pose, buffers, light, overlay);
            if (plate != null) drawLayer(base, plateWear, damage, pose, buffers, light, overlay);
        }
    }

    private static void drawLayer(MakoModel base, PerFaceFishMesh mesh, ResourceLocation texture,
                                  PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        MakoModel.copyPose(mesh, base.root());
        mesh.render(pose, buffers.getBuffer(RenderType.entityCutout(texture)), light, overlay, 1, 1, 1, 1);
    }
}
