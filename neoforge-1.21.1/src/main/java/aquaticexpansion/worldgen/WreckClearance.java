package aquaticexpansion.worldgen;

import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.structures.OceanRuinStructure;
import net.minecraft.world.level.levelgen.structure.structures.ShipwreckStructure;

/** Predict neighbouring starts with their own seeded context, never by requesting world chunks. */
final class WreckClearance {
    private record Neighbor(ResourceLocation id, int reach) {
        Neighbor(String name, int reach) { this(ResourceLocation.parse(name), reach); }
    }

    // Search bounds in chunks, not exclusion radii. Only intersecting pieces reject a site.
    // Other wrecks are already separated by the 16-chunk placement gap.
    private static final List<Neighbor> SETS = List.of(
            new Neighbor("aquatic_expansion:deep_sea_research_stations", 2),
            new Neighbor("aquatic_expansion:sunken_polis", 9),
            new Neighbor("aquatic_expansion:whale_falls", 2),
            new Neighbor("aquatic_expansion:abandoned_minefields", 1),
            new Neighbor("minecraft:ocean_monuments", 3),
            new Neighbor("minecraft:shipwrecks", 3),
            new Neighbor("minecraft:ocean_ruins", 3));

    private WreckClearance() {}

    static boolean intersects(Structure.GenerationContext c, BoundingBox hull) {
        var sets = c.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        var state = ChunkGeneratorStructureState.createForFlat(c.randomState(), c.seed(), c.biomeSource(), Stream.empty());
        for (var other : SETS) {
            var set = sets.get(other.id);
            if (set == null || !(set.placement() instanceof RandomSpreadStructurePlacement grid)) continue;
            int minX = (hull.minX() >> 4) - other.reach, maxX = (hull.maxX() >> 4) + other.reach;
            int minZ = (hull.minZ() >> 4) - other.reach, maxZ = (hull.maxZ() >> 4) + other.reach;
            int step = grid.spacing();
            for (int x = Math.floorDiv(minX, step) * step; x <= maxX; x += step) {
                for (int z = Math.floorDiv(minZ, step) * step; z <= maxZ; z += step) {
                    ChunkPos pos = grid.getPotentialStructureChunk(c.seed(), x, z);
                    if (pos.x < minX || pos.x > maxX || pos.z < minZ || pos.z > maxZ
                            || !grid.isStructureChunk(state, pos.x, pos.z)) continue;
                    for (var entry : set.structures()) {
                        var structure = entry.structure().value();
                        if (structure instanceof SubmarineWreckStructure) continue;
                        var start = structure.generate(c.registryAccess(), c.chunkGenerator(), c.biomeSource(),
                                c.randomState(), c.structureTemplateManager(), c.seed(), pos, 0,
                                c.heightAccessor(), structure.biomes()::contains);
                        if (!start.isValid()) continue;
                        // Vanilla wrecks and ruins move to the seabed during FEATURES.
                        boolean moves = structure instanceof ShipwreckStructure || structure instanceof OceanRuinStructure;
                        for (var piece : start.getPieces()) {
                            var box = piece.getBoundingBox();
                            if (moves ? box.intersects(hull.minX(), hull.minZ(), hull.maxX(), hull.maxZ())
                                    : box.intersects(hull)) return true;
                        }
                    }
                }
            }
        }
        return false;
    }
}
