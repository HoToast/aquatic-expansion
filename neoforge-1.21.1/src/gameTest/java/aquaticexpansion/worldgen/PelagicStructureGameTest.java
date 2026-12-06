package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PelagicStructureGameTest {
    @GameTest(template = "sea_platinum_test", timeoutTicks = 400)
    public static void oceanStructureFootprintsStopAtThePelagicRim(GameTestHelper test) {
        long seed = -8675309L;
        var level = test.getLevel();
        var registries = level.registryAccess();
        var biomes = registries.registryOrThrow(Registries.BIOME);
        var settings = registries.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD);
        var source = PelagicWorldgenGameTest.normalSource(level, seed, true);
        var sampler = RandomState.create(settings.value(), registries.lookupOrThrow(Registries.NOISE), seed);
        var generator = new NoiseBasedChunkGenerator(source, settings);
        var structures = registries.registryOrThrow(Registries.STRUCTURE);
        var templates = level.getServer().getStructureManager();
        var center = new ChunkPos(new BlockPos(289456, 0, -617120));
        for (var key : List.of(BuiltinStructures.SHIPWRECK, BuiltinStructures.OCEAN_MONUMENT)) {
            var holder = structures.getHolderOrThrow(key);
            var structure = holder.value();
            // Try a structure in each sampled chunk regardless of the random-spread grid.
            var placement = new RandomSpreadStructurePlacement(1, 0, RandomSpreadType.LINEAR, 0);
            var state = ChunkGeneratorStructureState.createForFlat(sampler, seed, source,
                    Stream.of(Holder.direct(new StructureSet(holder, placement))));
            boolean allowed = false;
            boolean rejected = false;
            for (int radius = 0; radius <= 28 && !(allowed && rejected); radius++) {
                for (BlockPos offset : BlockPos.spiralAround(BlockPos.ZERO, radius,
                        net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.SOUTH)) {
                    if (Math.max(Math.abs(offset.getX()), Math.abs(offset.getZ())) != radius) continue;
                    var pos = new ChunkPos(center.x + offset.getX(), center.z + offset.getZ());
                    var candidate = structure.generate(registries, generator, source, sampler, templates,
                            seed, pos, 0, level, structure.biomes()::contains);
                    if (!candidate.isValid()) continue;
                    boolean intersects = intersectsPelagic(candidate, generator, sampler);
                    if (intersects ? rejected : allowed) continue;
                    var chunk = new ProtoChunk(pos, UpgradeData.EMPTY, level, biomes, null);
                    generator.createStructures(registries, state, level.structureManager(), chunk, templates);
                    var actual = chunk.getStartForStructure(structure);
                    test.assertTrue((actual != null && actual.isValid()) == !intersects,
                            "Unexpected natural structure start for " + key.location() + " at " + pos);
                    rejected |= intersects;
                    allowed |= !intersects;
                }
            }
            test.assertTrue(allowed && rejected, "Missing ordinary or overlapping fixture for " + key.location());
        }
        test.succeed();
    }

    private static boolean intersectsPelagic(StructureStart start, NoiseBasedChunkGenerator generator, RandomState state) {
        for (var piece : start.getPieces()) {
            var bounds = piece.getBoundingBox();
            for (int z = QuartPos.fromBlock(bounds.minZ()); z <= QuartPos.fromBlock(bounds.maxZ()); z++) {
                for (int x = QuartPos.fromBlock(bounds.minX()); x <= QuartPos.fromBlock(bounds.maxX()); x++) {
                    if (generator.getBiomeSource().getNoiseBiome(x, -1, z, state.sampler()).is(PelagicBiomes.MIDNIGHT_ZONE)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
