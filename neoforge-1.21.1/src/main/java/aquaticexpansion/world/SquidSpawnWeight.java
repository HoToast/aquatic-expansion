package aquaticexpansion.world;

import aquaticexpansion.AquaticExpansion;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo.BiomeInfo;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public record SquidSpawnWeight(HolderSet<Biome> biomes, int weight, Optional<Integer> minCount) implements BiomeModifier {
    private static final MapCodec<SquidSpawnWeight> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Biome.LIST_CODEC.fieldOf("biomes").forGetter(SquidSpawnWeight::biomes),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("weight").forGetter(SquidSpawnWeight::weight),
            Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("min_count").forGetter(SquidSpawnWeight::minCount)
    ).apply(instance, SquidSpawnWeight::new));
    private static final DeferredRegister<MapCodec<? extends BiomeModifier>> SERIALIZERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, AquaticExpansion.MOD_ID);

    public static void register(IEventBus bus) {
        SERIALIZERS.register("squid_spawn_weight", () -> CODEC);
        SERIALIZERS.register(bus);
    }

    @Override
    public void modify(Holder<Biome> biome, Phase phase, BiomeInfo.Builder builder) {
        if (phase != Phase.AFTER_EVERYTHING || !biomes.contains(biome)) {
            return;
        }

        // Adjust the first squid entry after the usual biome modifier add/remove phases.
        var entries = builder.getMobSpawnSettings().getSpawner(EntityType.SQUID.getCategory()).listIterator();
        boolean found = false;
        while (entries.hasNext()) {
            var spawn = entries.next();
            if (spawn.type == EntityType.SQUID) {
                if (found) {
                    entries.remove();
                } else {
                    int min = Math.min(minCount.orElse(spawn.minCount), spawn.maxCount);
                    entries.set(new SpawnerData(spawn.type, weight, min, spawn.maxCount));
                    found = true;
                }
            }
        }
    }

    @Override
    public MapCodec<SquidSpawnWeight> codec() {
        return CODEC;
    }
}
