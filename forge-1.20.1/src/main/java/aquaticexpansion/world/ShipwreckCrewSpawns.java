package aquaticexpansion.world;

import aquaticexpansion.entity.monster.AbstractShipwreckDrowned;
import aquaticexpansion.entity.monster.DrownedCaptain;
import aquaticexpansion.entity.monster.DrownedSailor;
import aquaticexpansion.mixin.StructureTemplateAccess;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Zombie.ZombieGroupData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.structures.ShipwreckPieces;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import org.slf4j.Logger;

public final class ShipwreckCrewSpawns {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int NEAR_SHIPWRECK = 8;
    private static final double NEAR_SHIPWRECK_SQR = NEAR_SHIPWRECK * NEAR_SHIPWRECK;
    private static final long CREW_SEED_SALT = 0x38B979501573E1A7L;

    private ShipwreckCrewSpawns() {
    }

    public static boolean place(WorldGenRegion region, StructureStart start, ChunkPos placingChunk) {
        // A vanilla shipwreck is a single rotated template. Only the chunk containing its
        // center can spawn crew, regardless of which of its other chunks is generated first.
        if (start.getPieces().size() != 1 || !(start.getPieces().get(0) instanceof ShipwreckPieces.ShipwreckPiece piece)) {
            return false;
        }
        var structures = region.registryAccess().registryOrThrow(Registries.STRUCTURE);
        boolean beached = start.getStructure() == structures.get(BuiltinStructures.SHIPWRECK_BEACHED);
        if (!beached && start.getStructure() != structures.get(BuiltinStructures.SHIPWRECK)) {
            return false;
        }
        BoundingBox bounds = piece.getBoundingBox();
        BlockPos center = bounds.getCenter();
        if (!placingChunk.equals(new ChunkPos(center)) || !placingChunk.equals(region.getCenter())) {
            return false;
        }
        if (region.getLevel().getDifficulty() == Difficulty.PEACEFUL) {
            return true;
        }

        ChunkPos startChunk = start.getChunkPos();
        // Never draw from the random source that places blocks or assigns chest loot.
        var random = RandomSource.create(region.getSeed() ^ Mth.getSeed(startChunk.x, beached ? 1 : 0, startChunk.z)
                ^ CREW_SEED_SALT);
        int sailors = rollSailorCount(random);
        boolean captain = rollCaptain(random);
        var hull = placedHull(region, piece, placingChunk);
        var candidates = hull.isEmpty() ? List.<BlockPos>of() : findCandidates(region, bounds, placingChunk, center);
        var occupied = new ArrayList<AABB>(sailors + 1);
        int placedSailors = 0;
        for (; placedSailors < sailors; placedSailors++) {
            if (!spawn(region, ModEntityTypes.DROWNED_SAILOR.get(), candidates, hull, occupied, center, random)) {
                break;
            }
        }
        boolean placedCaptain = captain
                && spawn(region, ModEntityTypes.DROWNED_CAPTAIN.get(), candidates, hull, occupied, center, random);
        if (placedSailors < sailors || captain && !placedCaptain) {
            LOGGER.debug("Shipwreck {} at {} had insufficient crew sites: sailors {}/{}, captain {}/{}",
                    startChunk, center, placedSailors, sailors, placedCaptain, captain);
        }
        return true;
    }

    public static int rollSailorCount(RandomSource random) {
        return 2 + random.nextInt(4);
    }

    public static boolean rollCaptain(RandomSource random) {
        return random.nextInt(100) < 30;
    }

    private static List<AABB> placedHull(WorldGenRegion region, ShipwreckPieces.ShipwreckPiece piece, ChunkPos chunk) {
        var palettes = ((StructureTemplateAccess) piece.template()).aquaticExpansion$getPalettes();
        var hull = new ArrayList<AABB>();
        if (palettes.isEmpty()) {
            return hull;
        }
        var settings = piece.placeSettings();
        BlockPos origin = piece.templatePosition();
        for (var block : settings.getRandomPalette(palettes, origin).blocks()) {
            BlockPos pos = StructureTemplate.calculateRelativePosition(settings, block.pos()).offset(origin);
            // Adjacent chunks may not have placed their part of the wreck yet, or may place it at another Y.
            if (!chunk.equals(new ChunkPos(pos)) || region.isOutsideBuildHeight(pos)
                    || block.state().isAir() || block.state().is(Blocks.STRUCTURE_BLOCK)) {
                continue;
            }
            var placed = region.getBlockState(pos);
            if (placed.is(block.state().getBlock())) {
                for (AABB part : placed.getCollisionShape(region, pos).toAabbs()) {
                    hull.add(part.move(pos));
                }
            }
        }
        return hull;
    }

    private static List<BlockPos> findCandidates(WorldGenRegion region, BoundingBox ship, ChunkPos chunk, BlockPos center) {
        int minX = Math.max(chunk.getMinBlockX() + 1, ship.minX() - NEAR_SHIPWRECK);
        int minY = Math.max(region.getMinBuildHeight() + 1, ship.minY() - NEAR_SHIPWRECK);
        int minZ = Math.max(chunk.getMinBlockZ() + 1, ship.minZ() - NEAR_SHIPWRECK);
        int maxX = Math.min(chunk.getMaxBlockX() - 1, ship.maxX() + NEAR_SHIPWRECK);
        int maxY = Math.min(region.getMaxBuildHeight() - 3, ship.maxY() + NEAR_SHIPWRECK);
        int maxZ = Math.min(chunk.getMaxBlockZ() - 1, ship.maxZ() + NEAR_SHIPWRECK);
        var candidates = new ArrayList<BlockPos>();
        for (BlockPos pos : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
            var fluid = region.getFluidState(pos);
            boolean water = fluid.is(FluidTags.WATER);
            boolean onLand = fluid.isEmpty() && region.getBlockState(pos.below())
                    .isFaceSturdy(region, pos.below(), Direction.UP);
            if ((water || onLand) && region.getBlockState(pos).getCollisionShape(region, pos).isEmpty()) {
                candidates.add(pos.immutable());
            }
        }
        candidates.sort(Comparator.comparing((BlockPos pos) -> !ship.isInside(pos)).thenComparingDouble(center::distSqr));
        return candidates;
    }

    private static boolean spawn(WorldGenRegion region, EntityType<? extends AbstractShipwreckDrowned> type,
                                 List<BlockPos> candidates, List<AABB> hull, List<AABB> occupied, BlockPos shipwreck,
                                 RandomSource random) {
        for (BlockPos pos : candidates) {
            Vec3 feet = Vec3.atBottomCenterOf(pos);
            AABB box = type.getDimensions().makeBoundingBox(feet);
            if (occupied.stream().anyMatch(box::intersects) || !region.noCollision(box)
                    || hull.stream().noneMatch(part -> part.distanceToSqr(feet) <= NEAR_SHIPWRECK_SQR)) {
                continue;
            }
            var drowned = type.create(region.getLevel());
            if (drowned == null) {
                return false;
            }
            drowned.moveTo(feet.x, feet.y, feet.z, random.nextFloat() * 360.0F, 0.0F);
            drowned.setPersistenceRequired();
            if (drowned instanceof DrownedCaptain captain) {
                captain.bindShipwreck(shipwreck);
            } else if (drowned instanceof DrownedSailor sailor) {
                sailor.bindShipwreck(shipwreck);
            }
            ForgeEventFactory.onFinalizeSpawn(drowned, region, region.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE,
                    new ZombieGroupData(false, false), null);
            if (region.addFreshEntity(drowned)) {
                occupied.add(box);
                return true;
            }
            return false;
        }
        return false;
    }
}
