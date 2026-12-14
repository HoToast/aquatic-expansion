package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.KingCrab;
import aquaticexpansion.entity.fish.KingCrab.Motion;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

public final class KingCrabModel extends HierarchicalModel<KingCrab> {
    private final ModelPart root;
    private final Map<Motion, AnimationDefinition> animations;
    private final Vector3f animationVector = new Vector3f();
    private enum Turn { TURN_LEFT, TURN_RIGHT }
    private final Map<Turn, AnimationDefinition> turns =
            ReefFishArt.loadAnimations(KingCrab.ID, "turn", Turn.class);
    private final Map<KingCrab, Gait> gaits = new WeakHashMap<>();

    public KingCrabModel(ModelPart root, Map<Motion, AnimationDefinition> animations) {
        super(RenderType::entityCutout);
        this.root = root;
        this.animations = animations;
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(KingCrab crab, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        // Navigation points forward. The rig travels along its local +X axis.
        root.yRot += Mth.HALF_PI;
        if (!crab.isAlive()) return;
        Gait gait = gaits.computeIfAbsent(crab, ignored -> new Gait());
        gait.sample(crab);
        float partial = Mth.clamp(ageInTicks - crab.tickCount, 0, 1);
        float stride = gait.phase + gait.advance * partial;
        float turn = Mth.lerp(partial, gait.lastTurn, gait.turn);
        float moving = Mth.lerp(partial, gait.lastMove, gait.move);
        float pivot = Math.abs(turn);
        float travel = (1 - pivot) * moving;
        Motion mode = crab.motion() == Motion.FLEE ? Motion.FLEE : Motion.WALK;
        play(animations.get(Motion.IDLE), ageInTicks / 76.0F, (1 - pivot) * (1 - moving));
        play(animations.get(mode), stride, travel);
        play(turns.get(turn < 0 ? Turn.TURN_LEFT : Turn.TURN_RIGHT), stride, pivot);
    }

    private void play(AnimationDefinition clip, float cycles, float weight) {
        if (weight > 0.001F) {
            long millis = Math.round((cycles - Math.floor(cycles)) * clip.lengthInSeconds() * 1000);
            KeyframeAnimations.animate(this, clip, millis, weight, animationVector);
        }
    }

    // Client-only phase tracking. Ignore teleports and long gaps outside the view.
    private static final class Gait {
        int tick = -1;
        float phase, advance, move, lastMove, turn, lastTurn;

        void sample(KingCrab crab) {
            if (tick == crab.tickCount) return;
            if (tick + 1 != crab.tickCount) {
                advance = move = turn = 0;
            }
            tick = crab.tickCount;
            phase = (phase + advance + 1) % 1;
            lastMove = move;
            lastTurn = turn;
            float yaw = crab.yBodyRot * Mth.DEG_TO_RAD;
            double dx = crab.getX() - crab.xo, dz = crab.getZ() - crab.zo;
            float distance = Math.hypot(dx, dz) > 0.6 ? 0 : (float) (dz * Mth.cos(yaw) - dx * Mth.sin(yaw));
            float spin = Mth.wrapDegrees(crab.yBodyRot - crab.yBodyRotO);
            float speed = Math.abs(distance);
            move = Mth.approach(move, Mth.clamp(speed / 0.035F, 0, 1), 0.35F);
            turn = Mth.approach(turn, Mth.clamp(spin / (6 + speed * 100), -1, 1), 0.36F);
            float stride = crab.motion() == Motion.FLEE ? 4.95F : 4.55F;
            float linear = distance * 16 * 0.56F / stride;
            float angular = Math.abs(spin) * Mth.DEG_TO_RAD * 0.56F / 0.295F;
            advance = Mth.clamp(Mth.lerp(Math.abs(turn), linear, angular), -0.29F, 0.29F);
        }
    }
}
