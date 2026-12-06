package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.Mackerel;
import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;

final class MackerelAnimations {
    // Local Mojmaps rotation offsets from art-workspace/mackerel/mackerel.animations.json.
    static final AnimationDefinition SWIM = loop(Mackerel.SWIM_CYCLE_TICKS,
            new float[]{0, -2.121F, -3, -2.121F, 0, 2.121F, 3, 2.121F, 0},
            new float[]{4.95F, 0, -4.95F, -7, -4.95F, 0, 4.95F, 7, 4.95F},
            new float[]{13, 9.192F, 0, -9.192F, -13, -9.192F, 0, 9.192F, 13},
            new float[]{-1.768F, -2.5F, -1.768F, 0, 1.768F, 2.5F, 1.768F, 0, -1.768F});

    static final AnimationDefinition FLEE = loop(Mackerel.FLEE_CYCLE_TICKS,
            new float[]{0, -3.889F, -5.5F, -3.889F, 0, 3.889F, 5.5F, 3.889F, 0},
            new float[]{7.778F, 0, -7.778F, -11, -7.778F, 0, 7.778F, 11, 7.778F},
            new float[]{24, 16.971F, 0, -16.971F, -24, -16.971F, 0, 16.971F, 24},
            new float[]{-1.061F, -1.5F, -1.061F, 0, 1.061F, 1.5F, 1.061F, 0, -1.061F});

    private MackerelAnimations() {
    }

    private static AnimationDefinition loop(int durationTicks, float[] body, float[] rearBody,
                                            float[] tail, float[] pectoral) {
        float seconds = durationTicks / 20.0F;
        return AnimationDefinition.Builder.withLength(seconds).looping()
                .addAnimation("body", rotation(durationTicks, body, 1.0F, 0.0F))
                .addAnimation("rear_body", rotation(durationTicks, rearBody, 1.0F, 0.0F))
                .addAnimation("caudal_fin", rotation(durationTicks, tail, 1.0F, 0.0F))
                .addAnimation("pectoral_left", rotation(durationTicks, pectoral, 0.0F, 1.0F))
                .addAnimation("pectoral_right", rotation(durationTicks, pectoral, 0.0F, -1.0F))
                .build();
    }

    private static AnimationChannel rotation(int durationTicks, float[] degrees, float yawScale, float rollScale) {
        Keyframe[] frames = new Keyframe[degrees.length];
        for (int i = 0; i < degrees.length; i++) {
            float seconds = (float) i * durationTicks / ((degrees.length - 1) * 20);
            frames[i] = new Keyframe(seconds,
                    KeyframeAnimations.degreeVec(0.0F, degrees[i] * yawScale, degrees[i] * rollScale),
                    AnimationChannel.Interpolations.LINEAR);
        }
        return new AnimationChannel(AnimationChannel.Targets.ROTATION, frames);
    }
}
