package aquaticexpansion.entity.monster;

import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;

public abstract class AbstractAdultDrowned extends Drowned {
    private static final ZombieGroupData ADULT_GROUP = new ZombieGroupData(false, false);

    protected AbstractAdultDrowned(EntityType<? extends AbstractAdultDrowned> type, Level level) {
        super(type, level);
    }

    @Override
    public final void setBaby(boolean baby) {
        // Also clears the vanilla baby speed modifier when loading an older entity.
        super.setBaby(false);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData group, @Nullable CompoundTag spawnTag) {
        SpawnGroupData sharedGroup = group == null ? new ZombieGroupData(getSpawnAsBabyOdds(level.getRandom()), true) : group;
        if (sharedGroup instanceof ZombieGroupData zombieGroup && zombieGroup.isBaby) {
            // Skip vanilla baby and jockey setup for this entity. Keep the age roll for ordinary drowned in the group.
            super.finalizeSpawn(level, difficulty, reason, ADULT_GROUP, spawnTag);
            return sharedGroup;
        }
        return super.finalizeSpawn(level, difficulty, reason, sharedGroup, spawnTag);
    }
}
