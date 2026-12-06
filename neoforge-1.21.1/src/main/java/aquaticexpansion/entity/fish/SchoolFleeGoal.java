package aquaticexpansion.entity.fish;

import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

final class SchoolFleeGoal extends WaterFleeGoal {
    private final AbstractSchoolingMarineFish fish;

    SchoolFleeGoal(AbstractSchoolingMarineFish fish, double cruiseSpeedModifier, double fleeSpeedRatio,
                   Consumer<Boolean> onRunningChanged) {
        this(fish, cruiseSpeedModifier, fleeSpeedRatio, () -> null, onRunningChanged);
    }

    SchoolFleeGoal(AbstractSchoolingMarineFish fish, double cruiseSpeedModifier, double fleeSpeedRatio,
                   Supplier<Threat> sighting, Consumer<Boolean> onRunningChanged) {
        super(fish, cruiseSpeedModifier, fleeSpeedRatio, () -> getThreat(fish, sighting), onRunningChanged);
        this.fish = fish;
    }

    @Nullable
    private static Threat getThreat(AbstractSchoolingMarineFish fish, Supplier<Threat> sighting) {
        if (!(fish.level() instanceof ServerLevel server)) {
            return null;
        }
        Threat alarm = SchoolThreats.get(server).activeThreat(fish.schoolId(), server.getGameTime());
        if (alarm != null) {
            return alarm;
        }
        Threat local = sighting.get();
        SchoolingBehavior school = fish.schooling();
        return school == null ? local : school.shareSighting(local);
    }

    @Override
    protected Vec3 preferredEscapeHeading(Vec3 source) {
        SchoolingBehavior school = fish.schooling();
        return school == null ? null : school.escapeHeading(source);
    }
}
