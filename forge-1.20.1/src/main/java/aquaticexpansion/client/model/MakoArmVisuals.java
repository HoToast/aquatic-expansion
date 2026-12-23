package aquaticexpansion.client.model;

import aquaticexpansion.mako.MakoEntity;
import aquaticexpansion.mako.MakoArmItem;
import aquaticexpansion.mako.MakoModule.Mount;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;

/** Model and animation IDs come from the component's replicated visual state, never from a screen slot. */
public final class MakoArmVisuals {
    public record State(ResourceLocation model, ResourceLocation animation, float animationTick, int brakePhase) {
        public State(ResourceLocation model, ResourceLocation animation, float animationTick) {
            this(model, animation, animationTick, 0);
        }
    }
    public record Frame(MakoEntity hull, Mount side, State state, float partial, PoseStack pose,
                        MultiBufferSource buffers, int light) {}
    @FunctionalInterface public interface Source {
        State installed(MakoEntity hull, Mount side, float partial);
    }
    public interface Renderer {
        void cockpit(Frame arm);
        void exterior(Frame arm);
    }

    private static final Map<ResourceLocation, Renderer> MODELS = new HashMap<>();
    private static Source source = (hull, side, partial) -> {
        var stack = hull.installedArm(side);
        var arm = MakoArmItem.installed(side, stack);
        if (arm == null) return null;
        long now = hull.level().getGameTime();
        var state = MakoArmItem.state(stack);
        if (!(arm instanceof MakoArmItem item))
            return new State(arm.model(), arm.type(), (now - state.started()) + partial);
        var phase = item.phase(state, now);
        float tick = phase == null ? 0 : phase.localTick(state, now) + partial;
        return new State(arm.model(), item.animation(state, now), tick,
                phase == aquaticexpansion.mako.MakoArmAction.DRILL_STOP ? phase.brakePhase(state) : 0);
    };
    private MakoArmVisuals() {}

    public static void bind(Source replicatedState) { source = replicatedState; }
    public static void register(ResourceLocation model, Renderer renderer) { MODELS.put(model, renderer); }

    static void draw(MakoModel exterior, MakoEntity hull, float partial, PoseStack pose,
                     MultiBufferSource buffers, int light) {
        if (source == null) return;
        drawSide(exterior, hull, Mount.LEFT, partial, pose, buffers, light);
        drawSide(exterior, hull, Mount.RIGHT, partial, pose, buffers, light);
    }

    private static void drawSide(MakoModel exterior, MakoEntity hull, Mount side, float partial, PoseStack pose,
                                 MultiBufferSource buffers, int light) {
        State state = source.installed(hull, side, partial);
        if (state == null) return;
        Renderer renderer = MODELS.computeIfAbsent(state.model(), MakoArmModel::new);
        var frame = new Frame(hull, side, state, partial, pose, buffers, light);
        if (exterior == null) MakoModel.atFirstPersonMount(pose, side, () -> renderer.cockpit(frame));
        else exterior.atMount(pose, side, () -> renderer.exterior(frame));
    }
}
