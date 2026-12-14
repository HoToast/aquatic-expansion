package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class HairtailSpawns {
    public static final int MIN_PACK = 3;
    public static final int MAX_PACK = 6;
    private static final int ONE_IN = 10;
    private static final long SALT = 0x684149525441494CL;

    private HairtailSpawns() {}

    // Keep these constants stable across releases. No access to the level RNG or chunk storage.
    public static boolean isRibbonfishChunk(long seed, int chunkX, int chunkZ) {
        long hash = mix(mix(seed ^ SALT) ^ ChunkPos.asLong(chunkX, chunkZ));
        return Long.remainderUnsigned(hash, ONE_IN) == 0;
    }

    public static boolean isRibbonfishChunk(long seed, BlockPos pos) {
        return isRibbonfishChunk(seed, SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ()));
    }

    // SplitMix64 finalizer mixes both halves of the signed coordinate pair.
    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return value ^ (value >>> 31);
    }

    // Lazy initialization after EntityType registration. NaturalSpawner checks contains(entry)
    // again at every member's position, so pool lookups must reuse the same SpawnerData objects.
    private static final class Pools {
        private static final Map<ResourceKey<Biome>, SpawnerData> ENTRIES = Map.of(
                Biomes.DEEP_LUKEWARM_OCEAN, pack(12),
                Biomes.DEEP_OCEAN, pack(12),
                Biomes.DEEP_COLD_OCEAN, pack(5),
                Biomes.DEEP_FROZEN_OCEAN, pack(2),
                PelagicBiomes.PELAGIC_OCEAN, pack(10));

        private static SpawnerData pack(int weight) {
            return new SpawnerData(ModEntityTypes.HAIRTAIL.get(), weight, MIN_PACK, MAX_PACK);
        }
    }

    @Nullable
    private static SpawnerData biomeEntry(Holder<Biome> biome) {
        return biome.unwrapKey().map(Pools.ENTRIES::get).orElse(null);
    }

    // Fishing uses the regional weight even outside a ribbonfish chunk.
    public static int baseWeight(Holder<Biome> biome) {
        SpawnerData entry = biomeEntry(biome);
        return entry == null ? 0 : entry.getWeight().asInt();
    }

    @Nullable
    private static SpawnerData entryAt(ServerLevelAccessor level, BlockPos pos) {
        if (!isRibbonfishChunk(level.getLevel().getSeed(), pos) || !level.hasChunkAt(pos)) {
            return null;
        }
        var biome = level.getBiome(pos);
        if (pos.getY() <= 16 && biome.is(PelagicBiomes.PELAGIC_OCEAN)) {
            return null;
        }
        return biomeEntry(biome);
    }

    public static boolean allowsPosition(LevelAccessor level, BlockPos pos) {
        return level instanceof ServerLevelAccessor server && entryAt(server, pos) != null;
    }

    // Only extend NeoForge's position-specific natural spawn draw.
    @SubscribeEvent
    public static void addToNaturalPool(LevelEvent.PotentialSpawns event) {
        if (event.getMobCategory() != MobCategory.WATER_AMBIENT
                || !(event.getLevel() instanceof ServerLevel level) || event.getSpawnerDataList().isEmpty()) {
            return;
        }
        SpawnerData entry = entryAt(level, event.getPos());
        if (entry != null && event.getSpawnerDataList().stream().noneMatch(existing -> existing.type == entry.type)) {
            event.addSpawnerData(entry);
        }
    }
}
