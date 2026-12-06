package aquaticexpansion.worldgen;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class PelagicBiomes {
    public static final ResourceKey<Biome> PELAGIC_OCEAN = key("pelagic_ocean");
    public static final ResourceKey<Biome> MIDNIGHT_ZONE = key("midnight_zone");

    private PelagicBiomes() {}

    private static ResourceKey<Biome> key(String path) {
        return ResourceKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path));
    }

    public static boolean isLayer(Holder<Biome> biome) {
        return biome.is(PELAGIC_OCEAN) || biome.is(MIDNIGHT_ZONE);
    }

    public static boolean isVanillaDeepOcean(Holder<Biome> biome) {
        return biome.is(Biomes.DEEP_OCEAN) || biome.is(Biomes.DEEP_COLD_OCEAN)
                || biome.is(Biomes.DEEP_LUKEWARM_OCEAN) || biome.is(Biomes.DEEP_FROZEN_OCEAN);
    }

    public static boolean isVanillaLayerCandidate(Holder<Biome> biome) {
        return isVanillaDeepOcean(biome) || biome.is(Biomes.LUSH_CAVES)
                || biome.is(Biomes.DRIPSTONE_CAVES) || biome.is(Biomes.DEEP_DARK);
    }

    static boolean isVanillaShallowOcean(Holder<Biome> biome) {
        return biome.is(Biomes.OCEAN) || biome.is(Biomes.LUKEWARM_OCEAN) || biome.is(Biomes.WARM_OCEAN)
                || biome.is(Biomes.COLD_OCEAN) || biome.is(Biomes.FROZEN_OCEAN);
    }

    static boolean isVanillaOcean(Holder<Biome> biome) {
        return isVanillaDeepOcean(biome) || isVanillaShallowOcean(biome);
    }

    static boolean permitsSeafloorStructure(Structure.GenerationContext context, BoundingBox bounds, int bed,
                                           Predicate<Holder<Biome>> permittedBiome) {
        // BiomeManager can pick either neighbour of (block - 2) / 4. Include those
        // neighbours so the building does not protrude into an island, cave biome or upper ocean.
        int x0 = QuartPos.fromBlock(bounds.minX() - 2), x1 = QuartPos.fromBlock(bounds.maxX() - 2) + 1;
        int z0 = QuartPos.fromBlock(bounds.minZ() - 2), z1 = QuartPos.fromBlock(bounds.maxZ() - 2) + 1;
        int y0 = QuartPos.fromBlock(Math.min(bed, bounds.minY()) - 2);
        int y1 = QuartPos.fromBlock(bounds.maxY() - 2) + 1;
        var sampler = context.randomState().sampler();
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                for (int y = y0; y <= y1; y++) {
                    var biome = context.biomeSource().getNoiseBiome(x, y, z, sampler);
                    if (!permittedBiome.test(biome)) return false;
                }
            }
        }
        return true;
    }

    @SubscribeEvent
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        var server = event.getServer();
        var registries = server.registryAccess();
        var overworld = registries.registryOrThrow(Registries.LEVEL_STEM).getOrThrow(LevelStem.OVERWORLD);
        bindOverworld(overworld.generator(), registries, server.getWorldData().worldGenOptions().seed());
    }

    static void bindOverworld(ChunkGenerator generator, RegistryAccess registries, long seed) {
        if (!(generator instanceof NoiseBasedChunkGenerator noise) || !noise.stable(NoiseGeneratorSettings.OVERWORLD)
                || !(noise.getBiomeSource() instanceof MultiNoiseBiomeSource source)
                || !source.stable(MultiNoiseBiomeSourceParameterLists.OVERWORLD)) {
            return;
        }
        // Unlike the NoiseChunk sampler, this sampler is world-wide and safe to use from any generation worker.
        var state = RandomState.create(noise.generatorSettings().value(), registries.lookupOrThrow(Registries.NOISE), seed);
        var biomes = registries.registryOrThrow(Registries.BIOME);
        var upper = biomes.getHolderOrThrow(PELAGIC_OCEAN);
        ((Source) source).aquaticExpansion$bind(new PelagicRegion(source, state, noise.generatorSettings(), upper),
                upper, biomes.getHolderOrThrow(MIDNIGHT_ZONE));
    }

    public interface Source {
        void aquaticExpansion$bind(PelagicRegion region, Holder<Biome> upper, Holder<Biome> lower);

        @Nullable
        PelagicRegion aquaticExpansion$region();
    }
}
