package aquaticexpansion.entity.fish;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

public abstract class AbstractSharkEntity extends AbstractMarinePredator {
    protected AbstractSharkEntity(EntityType<? extends AbstractSharkEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected double strandedHopScale() {
        return 0.0;
    }
}
