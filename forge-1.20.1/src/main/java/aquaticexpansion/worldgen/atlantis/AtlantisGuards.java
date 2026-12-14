package aquaticexpansion.worldgen.atlantis;

import aquaticexpansion.registry.ModEntityTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;

final class AtlantisGuards {
    private static final long GUARD_SALT = 0x6DA1F344D514C2B7L;

    private AtlantisGuards() {}

    record Counts(int drowned, int skeletonFish) {}

    static Counts rollCounts(String scale, RandomSource random) {
        return switch (scale) {
            case "SMALL" -> new Counts(random.nextIntBetweenInclusive(0, 1), random.nextIntBetweenInclusive(1, 2));
            case "MEDIUM" -> new Counts(random.nextIntBetweenInclusive(1, 2), random.nextIntBetweenInclusive(2, 3));
            case "LARGE" -> new Counts(random.nextIntBetweenInclusive(2, 4), random.nextIntBetweenInclusive(3, 5));
            case "EXTRA_LARGE" -> new Counts(random.nextIntBetweenInclusive(4, 6), random.nextIntBetweenInclusive(5, 8));
            default -> new Counts(0, 0);
        };
    }

    static void place(ServerLevelAccessor level, BoundingBox clip, ChunkPos chunk, PiecesContainer pieces, long seed) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) return;
        var lots = pieces.pieces().stream().filter(AtlantisPiece.class::isInstance).map(AtlantisPiece.class::cast).toList();
        var plaza = lots.stream().filter(lot -> !lot.settlementScale().isEmpty()).findFirst().orElse(null);
        if (plaza == null) return;
        var anchor = plaza.getBoundingBox().getCenter();
        long settlementSeed = seed ^ Mth.getSeed(anchor) ^ GUARD_SALT;
        var counts = rollCounts(plaza.settlementScale(), RandomSource.create(settlementSeed));

        // Every decoration chunk computes the same allocation. Only the assigned chunk creates each guard.
        var lotsByChunk = new LinkedHashMap<ChunkPos, AtlantisPiece>();
        lots.stream().filter(piece -> !piece.isDecoration()).sorted(Comparator.comparing(AtlantisPiece::isOpenGuardArea).reversed()
                        .thenComparingLong(piece -> Mth.getSeed(piece.getBoundingBox().getCenter()) ^ settlementSeed))
                .forEach(piece -> lotsByChunk.putIfAbsent(new ChunkPos(piece.getBoundingBox().getCenter()), piece));
        var sites = List.copyOf(lotsByChunk.entrySet());
        var occupied = new ArrayList<AABB>();
        var random = RandomSource.create(settlementSeed ^ chunk.toLong());
        for (int slot = 0; slot < counts.skeletonFish() + counts.drowned(); slot++) {
            var site = sites.get(slot % sites.size());
            if (!chunk.equals(site.getKey())) continue;
            var lot = site.getValue();
            if (!lot.available()) continue;
            var type = slot < counts.skeletonFish() ? ModEntityTypes.SKELETON_FISH.get() : EntityType.DROWNED;
            spawn(level, clip, lot, type, occupied, random);
        }
    }

    private static void spawn(ServerLevelAccessor level, BoundingBox clip, AtlantisPiece lot, EntityType<? extends Mob> type,
                              List<AABB> occupied, RandomSource random) {
        var box = lot.getBoundingBox();
        int minX = Math.max(clip.minX() + 1, box.minX() - 2), maxX = Math.min(clip.maxX() - 1, box.maxX() + 2);
        int minZ = Math.max(clip.minZ() + 1, box.minZ() - 2), maxZ = Math.min(clip.maxZ() - 1, box.maxZ() + 2);
        int minY = Math.max(clip.minY(), lot.guardianFloor() + 1);
        int maxY = Math.min(Math.min(clip.maxY() - 2, level.getSeaLevel() - 2), Math.max(minY + 5, box.maxY() + 1));
        var candidates = new ArrayList<BlockPos>();
        if (minX > maxX || minZ > maxZ || minY > maxY) return;
        for (var pos : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
            if (!water(level, pos) || !water(level, pos.above())) continue;
            int openSides = 0;
            for (var direction : Direction.Plane.HORIZONTAL) {
                if (water(level, pos.relative(direction))) openSides++;
            }
            if (openSides >= 2) candidates.add(pos.immutable());
        }
        while (!candidates.isEmpty()) {
            var pos = candidates.remove(random.nextInt(candidates.size()));
            var feet = Vec3.atBottomCenterOf(pos);
            var bounds = type.getDimensions().makeBoundingBox(feet);
            if (occupied.stream().anyMatch(bounds::intersects) || !level.noCollision(bounds)) continue;
            var guard = type.create(level.getLevel());
            if (guard == null) return;
            guard.moveTo(feet.x, feet.y, feet.z, random.nextFloat() * 360, 0);
            ForgeEventFactory.onFinalizeSpawn(guard, level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
            guard.setPersistenceRequired();
            if (level.addFreshEntity(guard)) occupied.add(bounds);
            return;
        }
    }

    private static boolean water(ServerLevelAccessor level, BlockPos pos) {
        var block = level.getBlockState(pos);
        return block.getFluidState().is(FluidTags.WATER) && block.getCollisionShape(level, pos).isEmpty();
    }
}
