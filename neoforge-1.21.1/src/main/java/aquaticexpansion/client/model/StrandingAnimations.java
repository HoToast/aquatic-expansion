package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.AbstractBreedableMarineFish;
import aquaticexpansion.entity.fish.AbstractMarineFish;
import aquaticexpansion.entity.fish.Tuna;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.core.registries.BuiltInRegistries;
import org.joml.Vector3f;

final class StrandingAnimations {
    private static final Map<String, Optional<AnimationDefinition>> CLIPS = new HashMap<>();

    private StrandingAnimations() {
    }

    static boolean animate(HierarchicalModel<?> model, AbstractMarineFish fish, float ageInTicks, Vector3f animationVector) {
        String variant = fish instanceof AbstractBreedableMarineFish reefFish ? reefFish.variantId() : "default";
        return animate(model, fish, variant, ageInTicks, animationVector);
    }

    static boolean animate(HierarchicalModel<?> model, AbstractMarineFish fish, String appearance, float ageInTicks,
                           Vector3f animationVector) {
        if (!fish.isAlive() || !fish.isStranded()) {
            return false;
        }
        String species = fish instanceof Tuna ? PelagicFishModel.TUNA_ART
                : BuiltInRegistries.ENTITY_TYPE.getKey(fish.getType()).getPath();
        String clip = "stranding/" + appearance;
        CLIPS.computeIfAbsent(species + "/" + clip, ignored -> load(species, clip)).ifPresent(animation ->
                KeyframeAnimations.animate(model, animation, (long) (fish.strandingAnimationTicks(ageInTicks) * 50.0F),
                        1.0F, animationVector));
        return true;
    }

    private static Optional<AnimationDefinition> load(String species, String clip) {
        if (!ReefFishArt.hasAnimations(species, clip)) {
            return Optional.empty();
        }
        return Optional.ofNullable(ReefFishArt.loadAnimations(species, clip, Motion.class).get(Motion.FLOP));
    }

    private enum Motion {
        FLOP
    }
}
