package aquaticexpansion.worldgen;

import aquaticexpansion.entity.fish.AbstractMarineFish;
import aquaticexpansion.registry.ModEntityTypes;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.phys.AABB;

public final class SchoolSpawnPositions {
    private static final List<BlockPos> OFFSETS = BlockPos.betweenClosedStream(-2, 0, -2, 2, 0, 2)
            .map(BlockPos::immutable)
            .filter(offset -> !offset.equals(BlockPos.ZERO))
            .sorted(Comparator.comparingDouble(offset -> offset.distSqr(BlockPos.ZERO)))
            .toList();

    private static final ThreadLocal<SchoolSpawnPositions> CURRENT = new ThreadLocal<>();
    @Nullable private final SchoolSpawnPositions previous;
    @Nullable private BlockPos center;
    @Nullable private BlockPos position;
    private int cursor;
    private boolean shallowWater;
    private boolean hairtail;

    private SchoolSpawnPositions(@Nullable SchoolSpawnPositions previous) {
        this.previous = previous;
    }

    public static void begin() {
        CURRENT.set(new SchoolSpawnPositions(CURRENT.get()));
    }

    public static SchoolSpawnPositions current() {
        return CURRENT.get();
    }

    public void end() {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }

    public void resetPack() {
        center = null;
        position = null;
        cursor = 0;
    }

    public void setCenter(BlockPos selected, EntityType<?> type) {
        shallowWater = type == ModEntityTypes.SEA_BREAM.get();
        hairtail = type == ModEntityTypes.HAIRTAIL.get();
        center = selected.immutable();
        position = center;
    }

    public int nextX(ServerLevel level, int vanillaX) {
        if (center != null) {
            position = next(level, center);
        }
        return position == null ? vanillaX : position.getX();
    }

    public int currentZ(int vanillaZ) {
        return position == null ? vanillaZ : position.getZ();
    }

    public boolean canSpawnAt(ServerLevel level, BlockPos candidate) {
        return candidate.equals(position) && isUnoccupied(level, candidate);
    }

    public static boolean appliesTo(EntityType<?> type) {
        return type == ModEntityTypes.MACKEREL.get() || type == ModEntityTypes.SKIPJACK_TUNA.get()
                || type == ModEntityTypes.FLASHLIGHT_FISH.get() || type == ModEntityTypes.SEA_BREAM.get()
                || type == ModEntityTypes.HAIRTAIL.get();
    }

    @Nullable
    private BlockPos next(ServerLevel level, BlockPos center) {
        while (cursor < OFFSETS.size()) {
            BlockPos candidate = center.offset(OFFSETS.get(cursor++));
            if (hairtail && !HairtailSpawns.isRibbonfishChunk(level.getSeed(), candidate)) {
                continue;
            }
            if (level.hasChunkAt(candidate) && level.getFluidState(candidate).is(FluidTags.WATER)
                    && (shallowWater || level.getFluidState(candidate.above()).is(FluidTags.WATER)
                            && level.getFluidState(candidate.below()).is(FluidTags.WATER))
                    && isUnoccupied(level, candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private static boolean isUnoccupied(ServerLevel level, BlockPos cell) {
        return level.getEntitiesOfClass(WaterAnimal.class, new AABB(cell),
                fish -> fish.isAlive() && (fish instanceof AbstractFish || fish instanceof AbstractMarineFish)
                        && fish.blockPosition().equals(cell)).isEmpty();
    }
}
