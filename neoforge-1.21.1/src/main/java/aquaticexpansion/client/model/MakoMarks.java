package aquaticexpansion.client.model;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.mako.HarpoonImpact;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayDeque;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Matrix4f;

/** Small chipped socket with a dark core and a lit lower lip. No entity or saved world data. */
@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
public final class MakoMarks {
    private static final int LIMIT = 96, LIFE = 240, FADE = 40;
    private static final String[] CHIP = {"  2  1", " 2221 ", " 2332 ", "12332 ", " 144  ", "   1  "};
    private static final int[] PALETTE = {0, 0x90342821, 0xce312821, 0xf8100e11, 0xb6c7ac88};
    private static final WeakHashMap<ClientLevel, ArrayDeque<Mark>> ACTIVE = new WeakHashMap<>();

    private record Mark(HarpoonImpact hit, BlockState state, AABB box, long born) {}

    private MakoMarks() {}

    public static void add(HarpoonImpact hit) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.hasChunkAt(hit.pos())) return;
        var state = level.getBlockState(hit.pos());
        var box = hit.surface(state.getCollisionShape(level, hit.pos()));
        if (box == null) return;
        var marks = ACTIVE.computeIfAbsent(level, ignored -> new ArrayDeque<>());
        marks.removeIf(m -> m.hit.face() == hit.face() && m.hit.pos().equals(hit.pos())
                && m.hit.point().distanceToSqr(hit.point()) < 1.0 / 256);
        if (marks.size() >= LIMIT) marks.removeFirst();
        marks.addLast(new Mark(hit, state, box, level.getGameTime()));
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        var mc = Minecraft.getInstance();
        var level = mc.level;
        var marks = ACTIVE.get(level);
        if (level == null || marks == null || marks.isEmpty()) return;
        var eye = event.getCamera().getPosition();
        var matrix = event.getPoseStack().last().pose();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer out = null;
        var it = marks.iterator();
        while (it.hasNext()) {
            var m = it.next();
            var pos = m.hit.pos();
            long age = level.getGameTime() - m.born;
            if (age >= LIFE || !level.hasChunkAt(pos) || level.getBlockState(pos) != m.state) {
                it.remove();
                continue;
            }
            var face = m.hit.face();
            Vec3 delta = m.hit.point().subtract(eye);
            if (delta.lengthSqr() > 64 * 64 || delta.get(face.getAxis()) * face.getAxisDirection().getStep() >= 0) continue;
            if (out == null) out = buffers.getBuffer(MakoGeometry.GLASS);
            float light = .1F + .06F * level.getMaxLocalRawBrightness(pos.relative(face));
            draw(out, matrix, m, delta, light, Math.min(1, (LIFE - age) / (float)FADE));
        }
        if (out != null) buffers.endBatch(MakoGeometry.GLASS);
    }

    private static void draw(VertexConsumer out, Matrix4f matrix, Mark m, Vec3 delta, float light, float alpha) {
        var face = m.hit.face();
        Axis n = face.getAxis(), u = n == Axis.X ? Axis.Z : Axis.X, v = n == Axis.Y ? Axis.Z : Axis.Y;
        var hit = m.hit.point();
        boolean flip = (Math.round(hit.get(u) * 16) & 1) == 0;
        float depth = (float)(delta.get(n) + face.getAxisDirection().getStep() * .002);
        for (int row = 0; row < CHIP.length; row++) {
            for (int col = 0; col < CHIP[row].length(); col++) {
                int index = CHIP[row].charAt(col) - '0';
                if (index <= 0) continue;
                double x = ((flip ? 5 - col : col) - 3) / 16.0, y = (2 - row) / 16.0;
                float x0 = (float)(delta.get(u) + Math.max(x, m.box.min(u) - hit.get(u)));
                float x1 = (float)(delta.get(u) + Math.min(x + .0625, m.box.max(u) - hit.get(u)));
                float y0 = (float)(delta.get(v) + Math.max(y, m.box.min(v) - hit.get(v)));
                float y1 = (float)(delta.get(v) + Math.min(y + .0625, m.box.max(v) - hit.get(v)));
                if (x0 >= x1 || y0 >= y1) continue;
                int rgb = PALETTE[index];
                int tint = ((int)((rgb >>> 24) * alpha) << 24) | ((int)((rgb >> 16 & 255) * light) << 16)
                        | ((int)((rgb >> 8 & 255) * light) << 8) | (int)((rgb & 255) * light);
                corner(out, matrix, n, depth, x0, y0, tint);
                corner(out, matrix, n, depth, x1, y0, tint);
                corner(out, matrix, n, depth, x1, y1, tint);
                corner(out, matrix, n, depth, x0, y1, tint);
            }
        }
    }

    private static void corner(VertexConsumer out, Matrix4f matrix, Axis axis, float depth, float u, float v, int color) {
        MakoGeometry.vertex(out, matrix, axis == Axis.X ? depth : u, axis == Axis.Y ? depth : v,
                axis == Axis.Z ? depth : axis == Axis.X ? u : v, color);
    }
}
