package aquaticexpansion.entity.fish;

import java.util.Comparator;
import javax.annotation.Nullable;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

final class PredatorAvoidance {
    private static final double RANGE = 12.0;
    private static final int SCAN_INTERVAL = 10;

    private final TagKey<EntityType<?>> predators;
    private long nextScan;
    @Nullable private WaterFleeGoal.Threat sighting;

    PredatorAvoidance(TagKey<EntityType<?>> predators) {
        this.predators = predators;
    }

    @Nullable
    WaterFleeGoal.Threat activeThreat(AbstractMarineFish fish) {
        if (!fish.isInWater()) {
            return null;
        }
        long now = fish.level().getGameTime();
        if (now >= nextScan) {
            nextScan = now + SCAN_INTERVAL;
            LivingEntity predator = fish.level().getEntitiesOfClass(LivingEntity.class,
                    fish.getBoundingBox().inflate(RANGE), candidate -> candidate != fish
                            && candidate.isAlive() && candidate.isInWater() && candidate.getType().is(predators)
                            && fish.distanceToSqr(candidate) <= RANGE * RANGE
                            && fish.getSensing().hasLineOfSight(candidate))
                    .stream().min(Comparator.comparingDouble(fish::distanceToSqr)).orElse(null);
            sighting = predator == null ? null : new WaterFleeGoal.Threat(predator.position(), nextScan);
        }
        return sighting;
    }

    static Vec3 damageOrigin(AbstractMarineFish fish, DamageSource damage) {
        Vec3 source = damage.getEntity() == null ? damage.getSourcePosition() : damage.getEntity().position();
        return source == null || source.distanceToSqr(fish.position()) < 1.0E-6
                ? fish.position().subtract(fish.getLookAngle()) : source;
    }
}
