package aquaticexpansion.client.model;

import aquaticexpansion.registry.ModEntityTypes;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;

final class HairtailAnimations {
    private static final Map<Clip, AnimationDefinition> CLIPS =
            ReefFishArt.loadAnimations(ModEntityTypes.HAIRTAIL_KEY.location().getPath(), "default", Clip.class);
    static final AnimationDefinition SWIM = CLIPS.get(Clip.SWIM);
    static final AnimationDefinition FLEE = CLIPS.get(Clip.FLEE);

    private HairtailAnimations() {
    }

    private enum Clip {
        SWIM, FLEE
    }
}
