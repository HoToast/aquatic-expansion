package aquaticexpansion.client.model;

import aquaticexpansion.config.MakoClientConfig;
import aquaticexpansion.mako.MakoEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** A separate perspective model. The driver's world camera and mouse ray never inherit its motion. */
public final class MakoCockpit {
    private record Piece(String paint, int depth, int thickness, float[] xy) {}
    private record Pane(String paint, int[] vertices) {}
    private record Kit(Map<String, String> palette, List<Piece> paired, List<Piece> fixed,
                       List<Pane> glass, List<Pane> reflections) {}
    private record Face(int color, float[] points) {}
    private static final List<Face> FRAME, GLASS, REFLECTIONS;
    private static final List<Face> NEEDLE = new ArrayList<>();
    private static final List<Face> INDICATORS = new ArrayList<>();
    private static final List<Face> WARNING = new ArrayList<>();

    static {
        Kit kit = ReefFishArt.read("models/entity/mako_01/cockpit.json", Kit.class);
        var frame = bake(kit);
        GLASS = panes(kit, kit.glass);
        REFLECTIONS = panes(kit, kit.reflections);
        plate(NEEDLE, 0xffffad3c, 364, 3, -3, 5, -1, -31, 2, -31, 3, 5);
        plate(NEEDLE, 0xff96acb7, 361, 2, -4, -4, 4, -4, 4, 4, -4, 4);
        for (int x : new int[]{604, 645}) {
            plate(INDICATORS, 0xffb7f5ff, 380, 4, x, 376, x + 28, 376, x + 28, 382, x, 382);
        }
        for (int sign : new int[]{-1, 1}) {
            lamp(sign * 56, -428.5F, 24, 7);
            lamp(sign * 777, 395, 36, 7);
            int x = sign * 789;
            plate(frame, 0xff101823, 436, 4, x-14,-108, x+14,-108, x+14,-27, x-14,-27);
            plate(frame, 0xff52606a, 430, 2, x-12,-105, x+12,-105, x+12,-30, x-12,-30);
            plate(frame, 0xff361e22, 425, 1, x-9,-100, x+9,-100, x+9,-35, x-9,-35);
            for (int y : new int[]{-88, -68, -48}) lamp(x, y, 12, 14);
        }
        FRAME = List.copyOf(frame);
    }

    private MakoCockpit() {}

    // Full-bright vertex colours in the transparent cockpit pass. No lightmap writes.
    private static void lamp(float x, float y, float w, float h) {
        float a = w / 2, b = h / 2;
        // Fan of transparent wedges, with zero opacity at the edge of the halo.
        float u = a + 52, v = b + 41;
        for (int i = 0; i < 16; i++) {
            float start = Mth.TWO_PI * i / 16, end = Mth.TWO_PI * (i + 1) / 16;
            float cx = x * .29F / 800, cy = -y * .29F / 450;
            WARNING.add(new Face(0xff1706, new float[]{
                    cx, cy, -.29F, 104,
                    (x + u * Mth.cos(start)) * .29F / 800, -(y + v * Mth.sin(start)) * .29F / 450, -.29F, 0,
                    (x + u * Mth.cos(end)) * .29F / 800, -(y + v * Mth.sin(end)) * .29F / 450, -.29F, 0,
                    cx, cy, -.29F, 104}));
        }
        tint(WARNING, 0xfe170b, 255, x-a,y-b, x+a,y-b, x+a,y+b, x-a,y+b);
        tint(WARNING, 0xffb585, 235, x-a+3,y-b+3, x+a-3,y-b+3, x+a-3,y+b-3, x-a+3,y+b-3);
    }

    private static void tint(List<Face> faces, int color, int alpha, float... xy) {
        float depth = faces == WARNING ? .29F : .5F;
        float[] v = new float[16];
        for (int i = 0; i < 4; i++) {
            v[i*4] = xy[i*2] * depth / 800;
            v[i*4+1] = -xy[i*2+1] * depth / 450;
            v[i*4+2] = -depth;
            v[i*4+3] = alpha;
        }
        faces.add(new Face(color, v));
    }

    // Cumulative damage on the driver's side of the glass. The exterior atlas is mirrored.
    // Each path continues from the preceding stage, leaving the sight and gauges clear.
    private static final List<Face> CHIP = new ArrayList<>();
    private static final List<Face> FRACTURE = new ArrayList<>();
    private static final List<Face> BREAK = new ArrayList<>();

    static {
        // Branches grow from fixed impact sites. Narrow facets catch light along the chipped edges.
        chip(CHIP, -544, 121, 1);
        split(CHIP, 2, -544,121, -525,92, -487,81, -475,57);
        split(CHIP, 2, -544,121, -582,90, -590,61, -628,35);
        split(CHIP, 1, -559,154, -544,175, -552,194);
        split(CHIP, 3, -643, 100, -586, 128, -544, 121, -510, 154);
        split(CHIP, 2, -544, 121, -559, 154, -597, 178);

        chip(FRACTURE, 361, -227, -1);
        split(FRACTURE, 2, 361,-227, 319,-252, 287,-242, 252,-272, 215,-266);
        split(FRACTURE, 2, 361,-227, 342,-197, 302,-178, 269,-145);
        split(FRACTURE, 2, 393,-299, 349,-306, 336,-285, 319,-252);
        split(FRACTURE, 2, -525,92, -498,48, -425,39, -385,8, -358,15);
        split(FRACTURE, 2, -446,201, -430,164, -445,128, -417,110);
        split(FRACTURE, 2, -582,90, -547,53, -535,13, -488,23);
        tint(FRACTURE, 0xa3dcf2, 29, -544,121,-525,92,-470,129,-510,154);
        tint(FRACTURE, 0x174259, 42, 361,-227,393,-299,398,-259,415,-201);
        split(FRACTURE, 3, -510, 154, -496, 189, -446, 201, -392, 174, -364, 135);
        split(FRACTURE, 2, -496, 189, -543, 217, -605, 211, -652, 224);
        split(FRACTURE, 2, -543, 217, -564, 254, -601, 265);

        split(FRACTURE, 2, -510, 154, -470, 129, -463, 89, -498, 48, -488, 23);
        split(FRACTURE, 2, -364, 135, -374, 105, -340, 98, -320, 61, -286, 38);
        split(FRACTURE, 3, 481, -339, 430, -307, 393, -299, 398, -259, 361, -227, 377, -170);
        split(FRACTURE, 2, 361, -227, 415, -201, 451, -225, 504, -232, 535, -218);

        chip(BREAK, 455, 130, 1);
        chip(BREAK, -505, -64, -1);
        split(BREAK, 2, 455,130, 440,66, 394,44);
        split(BREAK, 2, 440,66, 486,40, 513,6);
        split(BREAK, 1.5F, 440,66, 433,33, 449,23);
        split(BREAK, 2, -505,-64, -516,-23, -574,4, -590,61);
        split(BREAK, 2, -525,-129, -496,-164, -509,-209, -477,-247);
        split(BREAK, 2, -356,213, -331,184, -287,173, -249,137);
        split(BREAK, 3, -471,-337, -397,-311, -337,-323, -298,-284, -233,-270, -187,-215);
        split(BREAK, 2, -337,-323, -301,-366, -246,-374, -227,-406);
        split(BREAK, 2, -415,-106, -389,-181, -321,-201, -298,-284);
        split(BREAK, 2, -321,-201, -256,-175, -220,-180, -163,-147);
        split(BREAK, 2, -441,-107, -402,-73, -424,-38, -385,8);
        split(BREAK, 3, 392,44, 422,-14, 460,-28, 460,-113);
        split(BREAK, 2, 460,-28, 513,6, 524,49, 499,88);
        split(BREAK, 2, 403,96, 348,121, 304,97, 260,107, 199,81);
        split(BREAK, 2, 413,172, 348,121, 319,164, 262,179, 234,220);
        split(BREAK, 2, 301,255, 241,243, 212,276, 148,285);
        split(BREAK, 2, 257,-88, 208,-102, 166,-73, 138,-82);
        tint(BREAK, 0xc5efff, 36, 455,130,403,96,392,44,499,88);
        tint(BREAK, 0x103047, 49, -505,-64,-441,-107,-402,-73,-471,-10);
        tint(BREAK, 0xe2faff, 27, -446,201,-392,174,-356,213,-415,239);

        // The upper fracture reaches the roof. Two new splits enter from the side seals.
        split(BREAK, 2, 481, -339, 514, -380, 567, -397);
        split(BREAK, 2, 430, -307, 391, -342, 320, -345, 271, -385);
        split(BREAK, 3, 377, -170, 331, -157, 310, -109, 257, -88);
        split(BREAK, 2, 377, -170, 436, -150, 460, -113, 532, -93, 565, -62);
        split(BREAK, 2, 331, -157, 312, -192, 249, -196, 207, -233, 165, -240);
        split(BREAK, 2, 310, -109, 278, -137, 236, -132);

        split(BREAK, 2, -601, 265, -615, 301);
        split(BREAK, 3, -446, 201, -415, 239, -352, 246, -330, 274);
        split(BREAK, 2, -415, 239, -356, 213, -294, 227, -258, 260, -168, 282);
        split(BREAK, 2, -340, 98, -379, 70, -391, 39);
        split(BREAK, 2, -286, 38, -259, 62, -189, 68, -157, 104);
        split(BREAK, 3, -488, 23, -471, -10, -505, -64, -576, -83, -611, -131);
        split(BREAK, 2, -505, -64, -525, -129, -573, -186, -531, -233, -517, -294,
                -471, -337, -468, -373);
        split(BREAK, 2, -505, -64, -441, -107, -415, -106, -371, -134);
        split(BREAK, 2, -505, -64, -545, -43, -621, -36);

        split(BREAK, 3, 646, 174, 571, 163, 534, 117, 455, 130, 403, 96, 392, 44);
        split(BREAK, 2, 455, 130, 413, 172, 421, 195, 359, 242, 301, 255);
        split(BREAK, 2, 455, 130, 499, 88, 556, 73);
        split(BREAK, 2, 534, 117, 538, 170, 596, 213);
    }

    private static void chip(List<Face> faces, int x, int y, int sign) {
        int[] rim = x < -530 ? new int[]{-24,-4, -13,-18, 8,-12, 22,-4, 12,14, -6,20, -19,9, -24,-4}
                : x < 0 ? new int[]{-30,4, -19,-14, -3,-27, 18,-13, 29,2, 7,25, -15,12, -30,4}
                : x < 400 ? new int[]{-18,-8, -5,-23, 12,-20, 20,6, 8,21, -12,9, -18,-8}
                : new int[]{-28,-7, -11,-14, 8,-23, 26,-8, 18,12, -4,28, -18,17, -28,-7};
        for (int i = 0; i < rim.length - 2; i += 2) {
            int u = x + sign * rim[i], v = y + rim[i+1];
            int a = x + sign * rim[i+2], b = y + rim[i+3];
            split(faces, 1, u,v, a,b);
            split(faces, 1.6F, x,y, u,v, u + (u-x)/2, v + (v-y)/3);
            tint(faces, i % 4 == 0 ? 0xe4f9ff : 0x203e52, 78, x,y, u,v, a,b, x,y);
        }
    }

    // A shallow dark facet next to a tapering glint keeps each split visible against
    // bright sky and dark water. All vertices are baked once in the glass pass's space.
    private static void split(List<Face> faces, float width, int... xy) {
        for (int i = 2; i < xy.length; i += 2) {
            float x = xy[i - 2], y = xy[i - 1], u = xy[i], v = xy[i + 1];
            float k = width / (float)Math.hypot(u - x, v - y);
            float dx = (v - y) * k, dy = (x - u) * k;
            float tip = i == xy.length - 2 ? .42F : 1;
            faces.add(new Face(0x193a49, new float[]{
                    x / 1600, -y / 900, -.5F, 139, u / 1600, -v / 900, -.5F, 98,
                    (u - dx * tip) / 1600, -(v - dy * tip) / 900, -.5F, 63,
                    (x - dx) / 1600, -(y - dy) / 900, -.5F, 97}));
            faces.add(new Face(0xc2e6ee, new float[]{
                    x / 1600, -y / 900, -.5F, 183, u / 1600, -v / 900, -.5F, 126,
                    (u + dx * tip) / 1600, -(v + dy * tip) / 900, -.5F, 101,
                    (x + dx) / 1600, -(y + dy) / 900, -.5F, 157}));
        }
    }

    private static List<Face> bake(Kit kit) {
        List<Face> faces = new ArrayList<>();
        for (Piece panel : kit.fixed) add(kit, faces, panel, 1);
        for (Piece panel : kit.paired) {
            add(kit, faces, panel, -1);
            add(kit, faces, panel, 1);
        }
        return faces;
    }

    private static void add(Kit kit, List<Face> faces, Piece part, int side) {
        int paint = 0xff000000 | Integer.parseInt(kit.palette.get(part.paint), 16);
        float[] xy = part.xy.clone();
        for (int i = 0; i < xy.length; i += 2) xy[i] *= side;
        plate(faces, paint, part.depth, part.thickness, xy);
    }

    // The windshield, oblique roof and quarter lights have independent depth at every vertex.
    private static List<Face> panes(Kit kit, List<Pane> panes) {
        List<Face> faces = new ArrayList<>();
        for (Pane pane : panes) {
            int[] v = pane.vertices;
            float[] positions = new float[16];
            for (int i = 0; i < 16; i += 4) {
                float depth = v[i + 2] / 1000F;
                positions[i] = v[i] * depth / 800;
                positions[i + 1] = -v[i + 1] * depth / 450;
                positions[i + 2] = -depth;
                positions[i + 3] = v[i + 3];
            }
            faces.add(new Face(Integer.parseInt(kit.palette.get(pane.paint), 16), positions));
        }
        return List.copyOf(faces);
    }

    private static void glass(List<Face> faces, VertexConsumer out, Matrix4f pose, float gain) {
        for (Face f : faces) {
            float[] v = f.points;
            for (int i = 0; i < 16; i += 4) {
                int alpha = Math.round(v[i + 3] * gain);
                MakoGeometry.vertex(out, pose, v[i], v[i + 1], v[i + 2], alpha << 24 | f.color);
            }
        }
    }

    // Projected design coordinates at rest, millimetres in depth. The return faces reveal the
    // wall thickness during motion. The metal sill and console occlude the glass pass.
    private static void plate(List<Face> out, int paint, float mm, float thickness, float... xy) {
        float d = mm / 1000F, back = (mm + thickness) / 1000F;
        float[] cap = new float[12];
        for (int i = 0; i < 4; i++) {
            cap[i * 3] = xy[2 * i] * d / 800;
            cap[i * 3 + 1] = -xy[2 * i + 1] * d / 450;
            cap[i * 3 + 2] = -d;
        }
        out.add(new Face(paint, cap));
        if (thickness <= 0) return;
        for (int i = 0; i < 4; i++) {
            int a = 3 * i, b = (a + 3) % 12;
            int shade = 0xff000000 | (paint & 0xfefefe) >> 1;
            out.add(new Face(shade, new float[]{cap[a], cap[a + 1], -d, cap[b], cap[b + 1], -d,
                    cap[b], cap[b + 1], -back, cap[a], cap[a + 1], -back}));
        }
    }

    private static void draw(List<Face> faces, VertexConsumer out, Matrix4f pose) {
        for (Face f : faces) {
            float[] v = f.points;
            for (int i = 0; i < v.length; i += 3) MakoGeometry.vertex(out, pose, v[i], v[i + 1], v[i + 2], f.color);
        }
    }

    public static void render(MakoEntity m, float partial, int light) {
        var client = Minecraft.getInstance();
        var buffers = client.renderBuffers().bufferSource();
        var projection = RenderSystem.getProjectionMatrix();
        var pose = new PoseStack();
        // 1.21 carries camera rotation on the model-view stack during the hand pass.
        // Undo only that transform locally, without applying item sway or changing global state.
        pose.last().pose().set(RenderSystem.getModelViewMatrix()).invert();
        float age = m.tickCount + partial;
        float strength = MakoClientConfig.MOTION.get().floatValue();
        var motion = MakoCabMotion.sample(m, partial, strength);
        // Compensate hand FOV and window aspect, without modifying the global projection.
        pose.scale(1 / projection.m00(), 1 / projection.m11(), 1);
        pose.translate(motion.x(), motion.y(), 0);
        pose.mulPose(Axis.ZP.rotation(motion.roll()));
        MakoArmVisuals.draw(null, m, partial, pose, buffers, light);
        var out = buffers.getBuffer(MakoGeometry.CAB);
        draw(FRAME, out, pose.last().pose());
        if (m.searchlights()) draw(INDICATORS, out, pose.last().pose());
        pose.pushPose();
        pose.translate(-636 * .364 / 800, -392 * .364 / 450, 0);
        pose.scale(1, 800F / 450, 1);
        pose.mulPose(Axis.ZP.rotationDegrees(-client.gameRenderer.getMainCamera().getXRot() * .92F));
        pose.scale(1, 450F / 800, 1);
        draw(NEEDLE, out, pose.last().pose());
        pose.popPose();
        buffers.endBatch(MakoGeometry.CAB);

        // The reflected bands follow view angle; their ambient term never affects the world.
        var camera = client.gameRenderer.getMainCamera();
        float ambient = Math.max(LightTexture.block(light), LightTexture.sky(light) - m.level().getSkyDarken()) / 15F;
        var pane = buffers.getBuffer(MakoGeometry.GLASS);
        glass(GLASS, pane, pose.last().pose(), .63F + .37F * ambient);
        int stage = MakoEntity.damageStage(m.hp());
        float contrast = .84F + .16F * ambient;
        if (m.emergency()) {
            float pulse = Mth.cos((age % 20) * Mth.TWO_PI / 20);
            glass(WARNING, pane, pose.last().pose(), .56F + .44F * pulse * MakoClientConfig.FLASH.get().floatValue());
        }
        if (stage >= 1) glass(CHIP, pane, pose.last().pose(), contrast);
        if (stage >= 2) glass(FRACTURE, pane, pose.last().pose(), contrast);
        if (stage >= 3) glass(BREAK, pane, pose.last().pose(), contrast);
        pose.translate(.018F * Mth.sin(camera.getYRot() * Mth.DEG_TO_RAD * 2),
                .013F * Mth.sin(camera.getXRot() * Mth.DEG_TO_RAD), 0);
        glass(REFLECTIONS, pane, pose.last().pose(), .34F + .66F * ambient);
        buffers.endBatch(MakoGeometry.GLASS);
    }
}
