package aquaticexpansion.client;

import aquaticexpansion.trident.TridentGeometry;
import aquaticexpansion.trident.TridentParameters;
import aquaticexpansion.trident.Wavefront;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class TridentFxDraw {
    private static final Vec3 NORMAL = new Vec3(0, 0, 1);
    private static final float[] WAVE_V = {0, 0.32F, 1};
    private static final Map<Wavefront, Visibility> WAVE_VISIBILITY = new WeakHashMap<>();

    private TridentFxDraw() {}

    static void spirit(TridentArt art, TridentArt.Key frame, float yaw, float pitch,
                       Vec3 offset, float opacity, PoseStack matrices, MultiBufferSource buffers) {
        float alpha = frame.opacity() * opacity;
        if (alpha <= 0 || frame.scale() <= 0) return;
        matrices.pushPose();
        matrices.translate(offset.x, offset.y + frame.bob(), offset.z);
        matrices.mulPose(Axis.YP.rotationDegrees(-yaw));
        matrices.mulPose(Axis.XP.rotationDegrees(90 + pitch));
        matrices.mulPose(Axis.ZP.rotationDegrees((float) frame.rotation().z));
        matrices.mulPose(Axis.YP.rotationDegrees((float) frame.rotation().y));
        matrices.mulPose(Axis.XP.rotationDegrees((float) frame.rotation().x));
        matrices.scale(frame.scale(), frame.scale(), frame.scale());
        var buffer = buffers.getBuffer(Translucent.get(art.spiritTexture()));
        var pose = matrices.last();
        for (var face : art.spirit()) {
            float shade = (float) (0.79 + 0.13 * face.normal().y + 0.08 * face.normal().x);
            vertex(buffer, pose, face.a(), face.u0(), face.v1(), shade, alpha, face.normal());
            vertex(buffer, pose, face.b(), face.u1(), face.v1(), shade, alpha, face.normal());
            vertex(buffer, pose, face.c(), face.u1(), face.v0(), shade, alpha, face.normal());
            vertex(buffer, pose, face.d(), face.u0(), face.v0(), shade, alpha, face.normal());
        }
        matrices.popPose();
    }

    static void spiritParticles(TridentArt art, String stage, float age, float duration, int seed, Vec3 offset,
                                PoseStack pose, MultiBufferSource buffers) {
        if (age < 0 || age >= duration) return;
        float progress = age / duration;
        float fraction = stage.equals("summon") ? 1 - progress : progress;
        var texture = art.sprite(art.spiritSprite(), fraction);
        for (int i = 0; i < art.spiritParticles().getOrDefault(stage, 0); i++) {
            double angle = seed * 1.16 + i * 2.35;
            var direction = new Vec3(Math.cos(angle), Math.sin(angle * 1.83), Math.sin(angle)).normalize();
            Vec3 point = offset.add(direction.scale(0.09 + 0.49 * fraction));
            sprite(pose, buffers, texture, point, 0.089F * (1 - 0.5F * fraction), 0.77F * (1 - 0.8F * fraction), (float) angle);
        }
    }

    static void wave(TridentArt art, Wavefront wave, float age, PoseStack matrices, MultiBufferSource buffers) {
        if (age <= 0 || age >= TridentParameters.WAVE_LIFETIME) return;
        var profile = art.profile(wave);
        var visibility = WAVE_VISIBILITY.get(wave);
        if (visibility == null || visibility.profile != profile) {
            visibility = new Visibility(wave, profile);
            WAVE_VISIBILITY.put(wave, visibility);
        }
        double radius = wave.maximumRadius() * TridentParameters.WAVE_PROGRESS.at(age);
        float alpha = profile.opacity() * art.waveOpacity().at(age);
        if (alpha > 0) {
            var vertices = buffers.getBuffer(Translucent.get(profile.texture()));
            double twist = art.twist().at(age) * Mth.DEG_TO_RAD;
            double bend = art.curl().at(age) * Mth.DEG_TO_RAD * (wave.medium() == Wavefront.Medium.AIR ? 0.42 : 1);
            for (int p = 0; p < profile.pieces().size(); p++) {
                var patch = profile.pieces().get(p);
                if (age >= patch.breakTick()) continue;
                float shrink = Mth.clamp((age - TridentParameters.WAVE_EXPANSION)
                        / Math.max(0.001F, patch.breakTick() - TridentParameters.WAVE_EXPANSION), 0, 1);
                float opacity = alpha * (1 - 0.68F * shrink);
                var columns = patch.columns();
                Vec3 middle = columns[0][0].lerp(columns[columns.length - 1][0], 0.5);
                Vec3[] previous = null;
                for (int c = 0; c < columns.length; c++) {
                    float u = (float) c / (columns.length - 1);
                    double weight = patch.crest() ? 1 : Math.sin(Math.PI * u);
                    var current = new Vec3[3];
                    for (int row = 0; row < current.length; row++) {
                        var radial = columns[c][0].lerp(columns[c][row], profile.thickness()).lerp(middle, 0.76 * shrink);
                        current[row] = wavePoint(radial, radius, twist * (1 - row * 0.42), bend * weight * (1 - row * 0.43));
                    }
                    if (previous != null) {
                        float u0 = (float) (c - 1) / (columns.length - 1);
                        double cutoff = Math.min(visibility.cutoffs[p][c - 1], visibility.cutoffs[p][c]);
                        for (int row = 0; row < 2; row++) {
                            if (Math.max(previous[row].lengthSqr(), current[row].lengthSqr()) >= cutoff * cutoff) continue;
                            waveQuad(wave, vertices, matrices.last(), previous[row], current[row], current[row + 1], previous[row + 1],
                                    u0, u, WAVE_V[row], WAVE_V[row + 1], opacity);
                        }
                    }
                    previous = current;
                }
            }
        }
        waveSprites(art, wave, profile, visibility, age, radius, matrices, buffers);
    }

    private static void waveQuad(Wavefront wave, VertexConsumer vertices, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                 float u0, float u1, float v0, float v1, float opacity) {
        int first = sectorMask(wave, a, b, c, d, 1);
        int second = sectorMask(wave, a, b, c, d, -1);
        if ((first | second) == 0) return;
        Vec3 normal = b.subtract(a).cross(d.subtract(a)).normalize();
        if (first == 15 || second == 15) {
            vertex(vertices, pose, a, u0, v0, 1, opacity, normal);
            vertex(vertices, pose, b, u1, v0, 1, opacity, normal);
            vertex(vertices, pose, c, u1, v1, 1, opacity, normal);
            vertex(vertices, pose, d, u0, v1, 1, opacity, normal);
            return;
        }

        var patch = List.of(new WaveVertex(a, u0, v0), new WaveVertex(b, u1, v0),
                new WaveVertex(c, u1, v1), new WaveVertex(d, u0, v1));
        if (first != 0) drawWavePolygon(vertices, pose, clipSector(wave, patch, 1, true), opacity, normal);
        // Draw only the portion of the second half-plane that the first has not covered.
        if (second != 0) drawWavePolygon(vertices, pose,
                clipSector(wave, clipSector(wave, patch, 1, false), -1, true), opacity, normal);
    }

    private static int sectorMask(Wavefront wave, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int side) {
        return (wave.sectorEdge(a, side) >= 0 ? 1 : 0) | (wave.sectorEdge(b, side) >= 0 ? 2 : 0)
                | (wave.sectorEdge(c, side) >= 0 ? 4 : 0) | (wave.sectorEdge(d, side) >= 0 ? 8 : 0);
    }

    private static List<WaveVertex> clipSector(Wavefront wave, List<WaveVertex> polygon, int side, boolean keepInside) {
        if (polygon.isEmpty()) return polygon;
        var clipped = new ArrayList<WaveVertex>(polygon.size() + 1);
        var previous = polygon.get(polygon.size() - 1);
        double previousEdge = wave.sectorEdge(previous.position(), side);
        for (var current : polygon) {
            double edge = wave.sectorEdge(current.position(), side);
            if ((edge >= 0) != (previousEdge >= 0)) {
                double fraction = previousEdge / (previousEdge - edge);
                clipped.add(new WaveVertex(previous.position().lerp(current.position(), fraction),
                        Mth.lerp((float) fraction, previous.u(), current.u()), Mth.lerp((float) fraction, previous.v(), current.v())));
            }
            if ((edge >= 0) == keepInside) clipped.add(current);
            previous = current;
            previousEdge = edge;
        }
        return clipped;
    }

    private static void drawWavePolygon(VertexConsumer vertices, PoseStack.Pose pose, List<WaveVertex> polygon,
                                        float opacity, Vec3 normal) {
        for (int i = 1; i + 1 < polygon.size(); i++) {
            var a = polygon.get(0);
            var b = polygon.get(i);
            var c = polygon.get(i + 1);
            vertex(vertices, pose, a.position(), a.u(), a.v(), 1, opacity, normal);
            vertex(vertices, pose, b.position(), b.u(), b.v(), 1, opacity, normal);
            vertex(vertices, pose, c.position(), c.u(), c.v(), 1, opacity, normal);
            vertex(vertices, pose, c.position(), c.u(), c.v(), 1, opacity, normal);
        }
    }

    private record WaveVertex(Vec3 position, float u, float v) {}

    private static Vec3 wavePoint(Vec3 local, double radius, double twist, double bend) {
        double length = local.length();
        if (length < 1.0E-6) return Vec3.ZERO;
        double azimuth = Math.atan2(local.z, local.x) + twist;
        double elevation = Math.asin(Mth.clamp(local.y / length, -1.0, 1.0))
                + bend * (0.65 + 0.35 * Math.sin(azimuth * 3));
        double distance = Math.min(1, length) * radius;
        return new Vec3(Math.cos(elevation) * Math.cos(azimuth), Math.sin(elevation),
                Math.cos(elevation) * Math.sin(azimuth)).scale(distance);
    }

    private static void waveSprites(TridentArt art, Wavefront wave, TridentArt.WaveProfile profile, Visibility visibility,
                                    float age, double radius, PoseStack matrices, MultiBufferSource buffers) {
        for (int i = 0; i < profile.particleBudget(); i++) {
            boolean burst = i % 4 == 0;
            double born = burst ? 0.15 : 2 + (i * 7 % 11) * 0.8;
            double end = burst ? 7 : Math.min(TridentParameters.WAVE_LIFETIME, born + 8 + i % 3);
            if (age <= born || age >= end) continue;
            float phase = (float) ((age - born) / (end - born));
            float size = (wave.medium() == Wavefront.Medium.AIR ? 0.16F : 0.29F) * (wave.ghost() ? 0.73F : 1)
                    * (0.72F + 0.35F * Mth.sin(Mth.PI * phase)) * (1 - 0.68F * phase);
            double distance = Math.max(0, Math.min(wave.maximumRadius() - size * 1.42,
                    radius * (burst ? 0.8 : 0.94) * (0.84 + 0.14 * phase)));
            if (distance + size * 1.42 >= visibility.particleCutoffs[i]) continue;
            float alpha = (float) (art.particleOpacity().at(age) * profile.opacity() * Math.pow(Math.sin(Math.PI * phase), 0.45));
            sprite(matrices, buffers, art.sprite(profile.particles().get(i % profile.particles().size()), phase),
                    visibility.particleDirections[i].scale(distance), size, alpha, i * 0.47F);
        }
    }

    private static void sprite(PoseStack matrices, MultiBufferSource buffers, ResourceLocation texture, Vec3 offset,
                               float size, float alpha, float roll) {
        if (size <= 0 || alpha <= 0) return;
        matrices.pushPose();
        matrices.translate(offset.x, offset.y, offset.z);
        matrices.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        matrices.mulPose(Axis.ZP.rotation(roll));
        var pose = matrices.last();
        var vertices = buffers.getBuffer(Translucent.get(texture));
        vertex(vertices, pose, new Vec3(-size, -size, 0), 0, 1, 1, alpha, NORMAL);
        vertex(vertices, pose, new Vec3(size, -size, 0), 1, 1, 1, alpha, NORMAL);
        vertex(vertices, pose, new Vec3(size, size, 0), 1, 0, 1, alpha, NORMAL);
        vertex(vertices, pose, new Vec3(-size, size, 0), 0, 0, 1, alpha, NORMAL);
        matrices.popPose();
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose pose, Vec3 point,
                               float u, float v, float shade, float alpha, Vec3 normal) {
        vertices.vertex(pose.pose(), (float) point.x, (float) point.y, (float) point.z).color(shade, shade, shade, alpha)
                .uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(pose.normal(), (float) normal.x, (float) normal.y, (float) normal.z).endVertex();
    }

    private static final class Visibility {
        private final TridentArt.WaveProfile profile;
        private final double[][] cutoffs;
        private final Vec3[] particleDirections;
        private final double[] particleCutoffs;

        private Visibility(Wavefront wave, TridentArt.WaveProfile profile) {
            this.profile = profile;
            cutoffs = new double[profile.pieces().size()][];
            for (int i = 0; i < cutoffs.length; i++) {
                var columns = profile.pieces().get(i).columns();
                cutoffs[i] = new double[columns.length];
                for (int c = 0; c < columns.length; c++) {
                    cutoffs[i][c] = limit(wave, columns[c][0].normalize(), wave.maximumRadius());
                }
            }
            particleDirections = new Vec3[profile.particleBudget()];
            particleCutoffs = new double[particleDirections.length];
            for (int i = 0; i < particleDirections.length; i++) {
                double theta = i * 2.39996 + (wave.getId() & 31) * 0.31;
                double y = wave.medium() == Wavefront.Medium.SUBMERGED ? Math.sin(i * 2.04) * 0.86
                        : i % 4 == 0 ? 0.74 : 0.07 + (i % 4) * 0.16;
                particleDirections[i] = new Vec3(Math.cos(theta), y, Math.sin(theta)).normalize();
                particleCutoffs[i] = wave.inSector(particleDirections[i]) ? limit(wave, particleDirections[i], wave.maximumRadius()) : 0;
            }
        }

        private static double limit(Entity context, Vec3 direction, double radius) {
            var center = context.position();
            var hit = TridentGeometry.clip(context.level(), center, center.add(direction.scale(radius)), context);
            return hit.getType() == HitResult.Type.BLOCK ? Math.max(0, center.distanceTo(hit.getLocation()) - 0.015)
                    : Double.POSITIVE_INFINITY;
        }
    }

    private static final class Translucent extends RenderType {
        private static final Map<ResourceLocation, RenderType> TYPES = new HashMap<>();

        private Translucent() {
            super("aquatic_expansion_trident_fx", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS,
                    256, false, true, () -> {}, () -> {});
        }

        private static RenderType get(ResourceLocation texture) {
            return TYPES.computeIfAbsent(texture, id -> create("aquatic_expansion_trident_fx", DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS, 256, false, true, CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                            .setTextureState(new TextureStateShard(id, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP).setOverlayState(OVERLAY)
                            .setWriteMaskState(COLOR_WRITE).createCompositeState(false)));
        }
    }
}
