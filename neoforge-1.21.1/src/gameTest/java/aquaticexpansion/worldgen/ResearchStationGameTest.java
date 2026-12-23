package aquaticexpansion.worldgen;

import aquaticexpansion.gametest.TestSupport;

import aquaticexpansion.AquaticExpansion;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ResearchStationGameTest {
    @GameTest(template = "sea_platinum_test")
    public static void stationLampsHavePowerOnlyInIntactLayout(GameTestHelper test) {
        var level = test.getLevel();
        var target = test.absolutePos(new BlockPos(1, 2, 1));
        for (String layout : List.of("intact", "abandoned", "abandoned_crown", "abandoned_gallery",
                "abandoned_windows", "abandoned_shear", "abandoned_ribcage")) {
            boolean powered = layout.equals("intact");
            var id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "research_station/" + layout);
            var template = level.getServer().getStructureManager().get(id).orElseThrow();
            for (int x : List.of(14, 42)) {
                var first = new BlockPos(x, 1, 14);
                var origin = target.subtract(first);
                var settings = ResearchStationPiece.settings(Rotation.NONE).setBoundingBox(
                        BoundingBox.fromCorners(target, target.south(3)));
                template.placeInWorld(level, origin, origin, settings, level.random, 2);
                var supply = powered ? Blocks.REDSTONE_BLOCK : Blocks.WATER;
                test.assertTrue(level.getBlockState(target).is(supply) && level.getBlockState(target.south(3)).is(supply),
                        "Incorrect power supply in " + layout + " at " + first);
                for (int offset : List.of(1, 2)) {
                    var pos = target.south(offset);
                    var lamp = level.getBlockState(pos);
                    test.assertTrue(lamp.is(Blocks.REDSTONE_LAMP) && lamp.getValue(BlockStateProperties.LIT) == powered
                                    && level.hasNeighborSignal(pos) == powered,
                            "Incorrect lamp state or actual power in " + layout + " at " + first.south(offset));
                }
            }
        }
        test.succeed();
    }

    @GameTest(template = "sea_platinum_test", batch = "pelagic_worldgen", timeoutTicks = 400)
    public static void naturalRuinsKeepTheirLayoutAndRotationAfterLoading(GameTestHelper test) {
        record Site(int x, int z, String layout, Rotation rotation, BlockPos breach) {}
        // Natural starts from seed 42. Each witness is an opening specific to that layout.
        var sites = List.of(
                new Site(1958, -2530, "abandoned", Rotation.NONE, new BlockPos(27, 14, 6)),
                new Site(220, -91, "abandoned_crown", Rotation.CLOCKWISE_180, new BlockPos(31, 17, 13)),
                new Site(242, 81, "abandoned_gallery", Rotation.COUNTERCLOCKWISE_90, new BlockPos(15, 8, 17)),
                new Site(656, 656, "abandoned_windows", Rotation.NONE, new BlockPos(26, 3, 2)),
                new Site(1765, -609, "abandoned_shear", Rotation.CLOCKWISE_180, new BlockPos(42, 8, 14)),
                new Site(-1767, -909, "abandoned_ribcage", Rotation.CLOCKWISE_90, new BlockPos(30, 10, 2)));
        var level = test.getLevel();
        var world = NaturalStations.forSeed(level, 42);
        var ruined = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(
                Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "abandoned_research_station")));
        var templates = level.getServer().getStructureManager();
        var serialization = StructurePieceSerializationContext.fromLevel(level);
        for (var site : sites) {
            var pos = new ChunkPos(site.x(), site.z());
            var start = world.generate(pos).getStartForStructure(ruined);
            test.assertTrue(start != null && start.isValid(), "Missing natural ruin at " + pos);
            var piece = (ResearchStationPiece) start.getPieces().get(0);
            var loaded = (ResearchStationPiece) piece.getType().load(serialization, piece.createTag(serialization));
            var expected = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "research_station/" + site.layout());
            test.assertTrue(loaded.template() == templates.get(expected).orElseThrow()
                    && loaded.getRotation() == site.rotation() && loaded.templatePosition().equals(piece.templatePosition()),
                    "Unexpected saved layout or orientation at " + pos);
            var water = loaded.template().filterBlocks(loaded.templatePosition(), ResearchStationPiece.settings(site.rotation()), Blocks.WATER);
            for (var other : sites) {
                var witness = loaded.templatePosition().offset(other.breach().rotate(site.rotation()));
                test.assertTrue(water.stream().anyMatch(block -> block.pos().equals(witness)) == other.equals(site),
                        "Wrong rotated breach at " + witness + " in " + site.layout());
            }
        }
        test.succeed();
    }

    @GameTest(template = "sea_platinum_test", batch = "pelagic_worldgen", timeoutTicks = 400)
    public static void midnightAndDeepStationOdds(GameTestHelper test) {
        long seed = 42;
        var world = NaturalStations.forSeed(test.getLevel(), seed);
        // A ridge now crosses this formerly level midnight site.
        var steep = world.generate(new ChunkPos(-659, -2987));
        test.assertTrue(steep.getAllStarts().values().stream().noneMatch(StructureStart::isValid),
                "Neither station variant should cut through a ridge");
        // This natural midnight site used to produce a window-breached ruin at the 50% rate.
        var oldSite = world.generate(new ChunkPos(924, -287));
        test.assertTrue(oldSite.getAllStarts().values().stream().noneMatch(StructureStart::isValid),
                "Both station variants must reject the same excluded midnight site");
        var biomes = test.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        var spread = (RandomSpreadStructurePlacement) world.state().possibleStructureSets().get(0).value().placement();
        var sites = world.state().randomState().getOrCreateRandomFactory(
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "research_station_site"));
        for (var biome : List.of(PelagicBiomes.MIDNIGHT_ZONE, Biomes.DEEP_OCEAN)) {
            var fixture = world.withFlatSeabed(biomes.getHolderOrThrow(biome), -40);
            int total = 0;
            for (int z = -16; z < 16; z++) for (int x = -16; x < 16; x++) {
                var pos = spread.getPotentialStructureChunk(seed, x * spread.spacing(), z * spread.spacing());
                int centerX = pos.getMiddleBlockX(), centerZ = pos.getMiddleBlockZ();
                boolean biomePass = biome.equals(PelagicBiomes.MIDNIGHT_ZONE)
                        ? sites.at(centerX, 1, centerZ).nextBoolean() : sites.at(centerX, 0, centerZ).nextInt(8) == 0;
                boolean expected = biomePass && spread.isStructureChunk(fixture.state(), pos.x, pos.z);
                long starts = fixture.generate(pos).getAllStarts().values().stream().filter(StructureStart::isValid).count();
                test.assertTrue(starts == (expected ? 1 : 0), "Incorrect station placement in " + biome.location() + " at " + pos);
                if (starts == 1) total++;
            }
            test.assertTrue(total > 0 && total < 1024, "Expected accepted and rejected station sites in " + biome.location());
            LogUtils.getLogger().info("Research station starts on a flat seabed in {}: {}/1024", biome.location(), total);
        }
        test.succeed();
    }

    @GameTest(template = "sea_platinum_test", batch = "pelagic_worldgen", timeoutTicks = 400)
    public static void shallowStationOddsApplyInAllFiveOceans(GameTestHelper test) {
        long seed = 42;
        var level = test.getLevel();
        var world = NaturalStations.forSeed(level, seed);
        var noise = world.state().randomState();
        var spread = (RandomSpreadStructurePlacement) world.state().possibleStructureSets().get(0).value().placement();
        var expectedSpread = new RandomSpreadStructurePlacement(Vec3i.ZERO, StructurePlacement.FrequencyReductionMethod.DEFAULT,
                0.5F, 17321607, Optional.empty(), 24, 8, RandomSpreadType.LINEAR);
        var sites = noise.getOrCreateRandomFactory(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "research_station_site"));
        record Site(ChunkPos pos, boolean expected) {}
        var checks = new ArrayList<Site>();
        for (int z = -64; z < 64; z++) for (int x = -64; x < 64; x++) {
            var pos = expectedSpread.getPotentialStructureChunk(seed, x * 24, z * 24);
            boolean selected = expectedSpread.isStructureChunk(world.state(), pos.x, pos.z);
            test.assertTrue(spread.isStructureChunk(world.state(), pos.x, pos.z) == selected, "Wrong station grid or frequency at " + pos);
            int roll = sites.at(pos.getMiddleBlockX(), 0, pos.getMiddleBlockZ()).nextInt(512);
            if (roll <= 1) checks.add(new Site(pos, selected && roll == 0));
        }
        test.assertTrue(checks.stream().anyMatch(Site::expected) && checks.stream().anyMatch(s -> !s.expected()),
                "Sample needs both accepted and rejected station candidates");

        // Use identical submerged terrain to isolate the biome tag and the rare roll.
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        for (var biome : List.of(Biomes.OCEAN, Biomes.LUKEWARM_OCEAN, Biomes.WARM_OCEAN, Biomes.COLD_OCEAN, Biomes.FROZEN_OCEAN, Biomes.RIVER)) {
            var fixture = world.withFlatSeabed(biomes.getHolderOrThrow(biome), 32);
            for (var check : checks) {
                var starts = fixture.generate(check.pos()).getAllStarts().values();
                boolean expected = !biome.equals(Biomes.RIVER) && check.expected();
                test.assertTrue(starts.stream().filter(StructureStart::isValid).count() == (expected ? 1 : 0),
                        "Wrong station roll in " + biome.location() + " at " + check.pos());
            }
        }
        var highShelf = world.withFlatSeabed(biomes.getHolderOrThrow(Biomes.OCEAN), 47);
        var accepted = checks.stream().filter(Site::expected).findFirst().orElseThrow();
        test.assertTrue(highShelf.generate(accepted.pos()).getAllStarts().values().stream().noneMatch(StructureStart::isValid),
                "A shallow station would bury its entrance in the flat shelf");
        test.succeed();
    }

    @GameTest(template = "sea_platinum_test", batch = "pelagic_worldgen", timeoutTicks = 400)
    public static void naturalShallowStationsHaveSubmergedRoofsAndOpenDoors(GameTestHelper test) {
        record Site(ResourceKey<Biome> biome, int chunkX, int chunkZ) {}
        var sites = List.of(new Site(Biomes.OCEAN, -15305, 7225), new Site(Biomes.LUKEWARM_OCEAN, 14821, 12805),
                new Site(Biomes.WARM_OCEAN, -744, -2007), new Site(Biomes.COLD_OCEAN, 18457, 33111),
                new Site(Biomes.FROZEN_OCEAN, 43659, -21494));
        var level = test.getLevel();
        var world = NaturalStations.forSeed(level, 42);
        var generator = world.generator();
        var noise = world.state().randomState();
        int sea = generator.getSeaLevel();
        var layout = level.getServer().getStructureManager().get(ResourceLocation.fromNamespaceAndPath(
                AquaticExpansion.MOD_ID, "research_station/intact")).orElseThrow();
        for (var site : sites) {
            var pos = new ChunkPos(site.chunkX(), site.chunkZ());
            var biome = generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(pos.getMiddleBlockX()),
                    QuartPos.fromBlock(sea - 1), QuartPos.fromBlock(pos.getMiddleBlockZ()), noise.sampler());
            test.assertTrue(biome.is(site.biome()), "Wrong natural shallow biome at " + pos);
            var starts = world.generate(pos).getAllStarts().values().stream().filter(StructureStart::isValid).toList();
            test.assertTrue(starts.size() == 1, "Missing or overlapping natural stations at " + pos);
            var piece = (ResearchStationPiece) starts.get(0).getPieces().get(0);
            test.assertTrue(piece.getBoundingBox().maxY() < sea - 1, "Exposed station roof at " + pos);
            var doors = layout.filterBlocks(piece.templatePosition(), ResearchStationPiece.settings(piece.getRotation()), Blocks.SPRUCE_DOOR);
            test.assertTrue(doors.size() == 4, "Expected both halves of two doors in the shared entrance layout");
            for (var door : doors) {
                var outward = door.state().getValue(DoorBlock.FACING).getOpposite();
                for (int distance = 1; distance <= 2; distance++) {
                    var at = door.pos().relative(outward, distance);
                    var column = generator.getBaseColumn(at.getX(), at.getZ(), level, noise);
                    test.assertTrue(column.getBlock(at.getY()).getFluidState().is(FluidTags.WATER), "Buried entrance at " + at);
                }
            }
        }
        test.succeed();
    }

    private record NaturalStations(ServerLevel level, ChunkGenerator generator, ChunkGeneratorStructureState state) {
        static NaturalStations forSeed(ServerLevel level, long seed) {
            var registries = level.registryAccess();
            var settings = registries.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD);
            var preset = registries.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                    .getHolderOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD);
            var source = MultiNoiseBiomeSource.createFromPreset(preset);
            var generator = new NoiseBasedChunkGenerator(source, settings);
            PelagicBiomes.bindOverworld(generator, registries, seed);
            var noise = RandomState.create(settings.value(), registries.lookupOrThrow(Registries.NOISE), seed);
            var set = registries.registryOrThrow(Registries.STRUCTURE_SET).getHolderOrThrow(ResourceKey.create(
                    Registries.STRUCTURE_SET, ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "deep_sea_research_stations")));
            return new NaturalStations(level, generator, ChunkGeneratorStructureState.createForFlat(noise, seed, source, Stream.of(set)));
        }

        ProtoChunk generate(ChunkPos pos) {
            var registries = level.registryAccess();
            var chunk = new ProtoChunk(pos, UpgradeData.EMPTY, level, registries.registryOrThrow(Registries.BIOME), null);
            generator.createStructures(registries, state, level.structureManager(), chunk, level.getServer().getStructureManager());
            return chunk;
        }

        NaturalStations withFlatSeabed(Holder<Biome> biome, int firstWaterY) {
            var flat = new FlatLevelGeneratorSettings(Optional.empty(), biome, List.of());
            flat.getLayersInfo().add(new FlatLayerInfo(firstWaterY - level.getMinBuildHeight(), Blocks.STONE));
            flat.getLayersInfo().add(new FlatLayerInfo(63 - firstWaterY, Blocks.WATER));
            flat.updateLayers();
            var ocean = new FlatLevelSource(flat) {
                @Override public int getSeaLevel() { return 63; }
            };
            var placement = ChunkGeneratorStructureState.createForFlat(state.randomState(), state.getLevelSeed(),
                    ocean.getBiomeSource(), state.possibleStructureSets().stream());
            return new NaturalStations(level, ocean, placement);
        }
    }

    @GameTest(template = "sea_platinum_test", batch = "pelagic_worldgen")
    public static void stationSupportsLooseGravelAndKeepsAuthoredPlants(GameTestHelper test) {
        var level = test.getLevel();
        var chunkPos = new ChunkPos(1, 0);
        var chunk = new ProtoChunk(chunkPos, UpgradeData.EMPTY, level, level.registryAccess().registryOrThrow(Registries.BIOME), null);
        var region = TestSupport.worldGenRegion(level, chunk);
        var origin = new BlockPos(0, -40, 0);
        var id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "research_station/abandoned");
        var station = new ResearchStationPiece(level.getServer().getStructureManager(), id, Rotation.NONE, origin);
        var clip = new BoundingBox(16, -63, 0, 31, 318, 15);

        for (int x = clip.minX(); x <= clip.maxX(); x++) {
            for (int z = clip.minZ(); z <= clip.maxZ(); z++) {
                chunk.setBlockState(new BlockPos(x, -47, z), Blocks.DEEPSLATE.defaultBlockState(), false);
                for (int y = -46; y <= -18; y++) {
                    chunk.setBlockState(new BlockPos(x, y, z), Blocks.WATER.defaultBlockState(), false);
                }
            }
        }
        var pier = new BlockPos(28, -42, 13);
        chunk.setBlockState(pier, Blocks.GRAVEL.defaultBlockState(), false);
        station.postProcess(region, level.structureManager(), level.getChunkSource().getGenerator(),
                RandomSource.create(42), clip, chunkPos, origin);

        test.assertTrue(chunk.getBlockState(pier).is(Blocks.GRAVEL), "Foundation replaced existing gravel");
        for (int y = -46; y <= -40; y++) {
            if (y != pier.getY()) test.assertTrue(chunk.getBlockState(pier.atY(y)).is(Blocks.OXIDIZED_COPPER), "Gap under floor at Y=" + y);
        }
        test.assertTrue(chunk.getBlockState(pier.atY(-47)).is(Blocks.DEEPSLATE), "Foundation cut into the solid bed");
        // A gravel vein generated after the station can undermine the original footing.
        chunk.setBlockState(pier.atY(-44), Blocks.GRAVEL.defaultBlockState(), false);
        chunk.setBlockState(pier.atY(-45), Blocks.AIR.defaultBlockState(), false);
        station.finishFoundation(chunk);
        test.assertTrue(chunk.getBlockState(pier.atY(-45)).is(Blocks.OXIDIZED_COPPER)
                && chunk.getBlockState(pier.atY(-44)).is(Blocks.GRAVEL), "Late gravel left the pier unsupported");
        var outside = new BlockPos(16, -40, 0);
        test.assertTrue(chunk.getBlockState(outside).is(Blocks.WATER), "Foundation extended beyond the actual floor");
        test.assertTrue(chunk.getBlockState(origin.offset(30, 2, 13)).is(Blocks.KELP)
                && chunk.getBlockState(origin.offset(17, 3, 11)).is(Blocks.SEAGRASS), "Template lost its deep-water plants");
        region.setBlock(outside, Blocks.SEAGRASS.defaultBlockState(), 2);
        test.assertTrue(chunk.getBlockState(outside).is(Blocks.WATER), "Wild seagrass inherited the station exception");

        var hall = origin.offset(29, 6, 15);
        chunk.setBlockState(hall, Blocks.PACKED_ICE.defaultBlockState(), false);
        chunk.setBlockState(outside, Blocks.PACKED_ICE.defaultBlockState(), false);
        station.restoreAirAndWater(chunk);
        test.assertTrue(chunk.getBlockState(hall).is(Blocks.WATER), "Neighbouring iceberg entered the flooded hall");
        test.assertTrue(chunk.getBlockState(outside).is(Blocks.PACKED_ICE), "Station removed ice outside its template");
        test.succeed();
    }
}
