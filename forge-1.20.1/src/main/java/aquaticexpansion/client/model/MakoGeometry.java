package aquaticexpansion.client.model;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/** Untextured, vertex-coloured metal in the hand pass and a colour-only pass for transparent cones. */
final class MakoGeometry extends RenderType {
    private MakoGeometry() {
        super("aquatic_expansion_mako", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
                256, false, false, () -> {}, () -> {});
    }

    private static CompositeState.CompositeStateBuilder state() {
        return CompositeState.builder().setShaderState(new ShaderStateShard(GameRenderer::getPositionColorShader))
                .setDepthTestState(LEQUAL_DEPTH_TEST).setCullState(NO_CULL);
    }

    static final RenderType CAB = create("aquatic_expansion_cockpit", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 131072, false, false, state().createCompositeState(false));
    static final RenderType GLASS = create("aquatic_expansion_canopy", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 16384, false, false, state().setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    static final RenderType BEAM = create("aquatic_expansion_searchlights", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 131072, false, false, state().setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE).createCompositeState(false));

    static void vertex(VertexConsumer out, Matrix4f pose, float x, float y, float z, int argb) {
        out.vertex(pose, x, y, z).color(argb).endVertex();
    }
}
