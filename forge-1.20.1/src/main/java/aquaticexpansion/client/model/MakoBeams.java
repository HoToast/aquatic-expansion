package aquaticexpansion.client.model;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.config.MakoClientConfig;
import aquaticexpansion.mako.MakoEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Geometry only. The beam pass reads collisions and writes colour, never light or depth. */
@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
public final class MakoBeams {
    private static final int SIDES = 16;
    private static final float RANGE = 24, SLOPE = (float)Math.tan(Math.toRadians(35));
    private static final float[] SHELL = {.105F, .22F, .36F, .52F, .685F, .85F, 1};
    private static final float[] DENSITY = {13, 12, 10, 8, 5, 3, 1};
    private static final float[] SLICES = {.5F, .82F, 1.25F, 1.78F, 2.45F, 3.3F, 4.4F, 5.8F, 7.6F, 9.8F, 12.5F, 16, 20, 23};
    private static final float[] ALONG = {0, .08F, .29F, .64F, .9F, 1};
    private static final float[] X = new float[SIDES], Y = new float[SIDES];
    private static final WeakHashMap<MakoEntity, Pair> ACTIVE = new WeakHashMap<>();

    static {
        for (int i = 0; i < SIDES; i++) {
            X[i] = (float)Math.cos(i * 2 * Math.PI / SIDES);
            Y[i] = (float)Math.sin(i * 2 * Math.PI / SIDES);
        }
    }

    private static final class Pair {
        final Matrix4f sockets = new Matrix4f();
        final Cone[] lights = {new Cone(), new Cone()};
        boolean queued;
        int tick = -2;
        float lastYaw, yaw, lastPitch, pitch;

        void updateAim(MakoEntity m) {
            if (tick == m.tickCount) return;
            lastYaw = tick == m.tickCount - 1 ? yaw : m.lampYaw();
            lastPitch = tick == m.tickCount - 1 ? pitch : m.lampPitch();
            yaw = m.lampYaw();
            pitch = m.lampPitch();
            tick = m.tickCount;
        }
    }

    private MakoBeams() {}

    static void queue(MakoEntity hull, Matrix4f sockets) {
        Pair pair = ACTIVE.computeIfAbsent(hull, ignored -> new Pair());
        pair.sockets.set(sockets);
        pair.queued = true;
    }

    @SubscribeEvent
    public static void afterWeather(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || ACTIVE.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (!MakoClientConfig.BEAMS.get() || mc.level == null) {
            ACTIVE.clear();
            return;
        }
        float partial = event.getPartialTick();
        var buffers = mc.renderBuffers().bufferSource();
        // LevelRenderer already multiplied the camera pose into the model-view stack
        // before clouds and weather in Forge 1.20.1. Only apply the local beam transform.
        var pose = new PoseStack();
        var eye = event.getCamera().getPosition();
        var entries = ACTIVE.entrySet().iterator();
        VertexConsumer output = null;
        while (entries.hasNext()) {
            var entry = entries.next();
            var m = entry.getKey();
            var pair = entry.getValue();
            if (m == null || m.level() != mc.level || m.isRemoved() || !m.searchlights() || m.pilot() == null || !pair.queued) {
                entries.remove();
                continue;
            }
            pair.queued = false;
            Vec3 base = m.getPosition(partial);
            double distance = base.distanceTo(eye);
            if (distance >= 80) continue;
            if (output == null) output = buffers.getBuffer(MakoGeometry.BEAM);
            // Avoid a network round trip for the pilot. Other viewers interpolate server aim.
            var driver = m.pilot();
            pair.updateAim(m);
            float yaw = driver == mc.player ? driver.getViewYRot(partial) : Mth.rotLerp(partial, pair.lastYaw, pair.yaw);
            float pitch = driver == mc.player ? driver.getViewXRot(partial) : Mth.lerp(partial, pair.lastPitch, pair.pitch);
            Quaternionf rotation = Axis.YP.rotationDegrees(-yaw).mul(Axis.XP.rotationDegrees(pitch));
            float fade = Mth.clamp((float)(80 - distance) / 20, 0, 1);
            boolean inside = driver == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
            for (int side = 0; side < 2; side++) {
                // Centre of the two front octagons in the animated "lamps" bone, in blocks.
                var v = pair.sockets.transformPosition(new Vector3f(side == 0 ? -.7225F : .7225F, -.07375F, -.23625F));
                Vec3 source = base.add(v.x, v.y, v.z);
                Vec3 relative = source.subtract(eye);
                var cone = pair.lights[side];
                cone.clip(m, source, rotation, distance);
                pose.pushPose();
                pose.translate(relative.x, relative.y, relative.z);
                pose.mulPose(rotation);
                if (inside) {
                    cone.drawFromCab(output, pose.last().pose());
                } else {
                    var viewer = new Vector3f((float)-relative.x, (float)-relative.y, (float)-relative.z)
                            .rotate(new Quaternionf(rotation).conjugate());
                    cone.draw(output, pose.last().pose(), fade, distance > 40, viewer);
                }
                pose.popPose();
            }
        }
        if (output != null) buffers.endBatch(MakoGeometry.BEAM);
    }

    /** Central ray and two sparse rings. Limits are interpolated radially, not read per block or frame. */
    private static final class Cone {
        private final float[] inner = new float[SIDES], outer = new float[SIDES];
        private float center;
        private int refresh;
        private boolean wet;

        void clip(MakoEntity m, Vec3 origin, Quaternionf rotation, double distance) {
            if (m.tickCount < refresh) return;
            refresh = m.tickCount + (distance > 40 ? 6 : 3);
            wet = m.level().getFluidState(net.minecraft.core.BlockPos.containing(origin)).is(net.minecraft.tags.FluidTags.WATER);
            center = reach(m, origin, rotation, 0, 0);
            for (int i = 0; i < SIDES; i++) {
                inner[i] = reach(m, origin, rotation, .46F, i);
                outer[i] = reach(m, origin, rotation, 1, i);
            }
        }

        private float reach(MakoEntity m, Vec3 start, Quaternionf rotation, float ratio, int index) {
            float radius = SLOPE * ratio;
            var ray = new Vector3f(X[index] * radius, Y[index] * radius, 1).rotate(rotation);
            Vec3 end = start.add(ray.x * RANGE, ray.y * RANGE, ray.z * RANGE);
            var hit = m.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, m));
            if (hit.getType() != HitResult.Type.BLOCK) return RANGE;
            return Math.max(0, (float)start.distanceTo(hit.getLocation()) / ray.length() - .025F);
        }

        private float depth(float ratio, int i) {
            return ratio < .46F ? Mth.lerp(ratio / .46F, center, inner[i])
                    : Mth.lerp((ratio - .46F) / .54F, inner[i], outer[i]);
        }

        // From between the two lamps, the sides of nested cones would look like hard V-shaped bands.
        // Integrate soft radial cross-sections instead. Each sample is still at its own world depth.
        void drawFromCab(VertexConsumer out, Matrix4f matrix) {
            for (float z : SLICES) {
                float strength = (wet ? 6.5F : 3.5F) * (1 - z / RANGE);
                float previous = 0;
                for (float ratio : SHELL) {
                    for (int i = 0; i < SIDES; i++) {
                        int next = (i + 1) % SIDES;
                        sample(out, matrix, z, strength, i, previous);
                        sample(out, matrix, z, strength, i, ratio);
                        sample(out, matrix, z, strength, next, ratio);
                        sample(out, matrix, z, strength, next, previous);
                    }
                    previous = ratio;
                }
            }
        }

        private void sample(VertexConsumer out, Matrix4f matrix, float z, float strength, int i, float ratio) {
            float fade = Mth.clamp((depth(ratio, i) - z) / 1.5F, 0, 1);
            float edge = 1 - ratio * ratio;
            int alpha = Math.round(fade * strength * edge * edge * edge);
            float r = ratio * (.09F + SLOPE * z);
            MakoGeometry.vertex(out, matrix, X[i] * r, Y[i] * r, z, alpha << 24 | (wet ? 0xbce8ff : 0xe3f4ff));
        }

        // Fade the two polygons near the silhouette even when the tangent falls between rays.
        private float tangentFade(Vector3f viewer, int i, float ratio, float margin, float width) {
            float projection = viewer.x * X[i] + viewer.y * Y[i] - ratio * (SLOPE * viewer.z + .09F);
            float t = Mth.clamp((Math.abs(projection) - margin) / width, 0, 1);
            return t * t * (3 - 2 * t);
        }

        void draw(VertexConsumer out, Matrix4f matrix, float fade, boolean far, Vector3f viewer) {
            int interval = far ? 2 : 1;
            float transverse = Mth.sqrt(viewer.x * viewer.x + viewer.y * viewer.y);
            float margin = transverse * Mth.sin((float)Math.PI * interval / SIDES);
            float width = .06F + .48F * transverse + .07F * Math.abs(viewer.z);
            float scattering = fade * (wet ? 1.14F : .58F) * interval;
            for (int layer = 0; layer < SHELL.length; layer += interval) {
                float radius = SHELL[layer], strength = DENSITY[layer] * scattering;
                for (int i = 0; i < SIDES; i += interval) {
                    int next = (i + interval) % SIDES;
                    float a = depth(radius, i), b = depth(radius, next);
                    if (Math.max(a, b) < .08F) continue;
                    float left = strength * tangentFade(viewer, i, radius, margin, width);
                    float right = strength * tangentFade(viewer, next, radius, margin, width);
                    for (int k = 1; k < ALONG.length; k++) {
                        float near = ALONG[k - 1], end = ALONG[k];
                        point(out, matrix, i, radius, left, a, near);
                        point(out, matrix, next, radius, right, b, near);
                        point(out, matrix, next, radius, right, b, end);
                        point(out, matrix, i, radius, left, a, end);
                    }
                }
            }
        }

        private void point(VertexConsumer out, Matrix4f matrix, int i, float band, float strength, float limit, float portion) {
            float z = portion * limit;
            float r = band * (.09F + SLOPE * z);
            float falloff = (1 - z / RANGE) * (1 - portion * portion);
            int alpha = Math.round(strength * falloff);
            MakoGeometry.vertex(out, matrix, X[i] * r, Y[i] * r, z, alpha << 24 | (wet ? 0xbce8ff : 0xe3f4ff));
        }
    }
}
