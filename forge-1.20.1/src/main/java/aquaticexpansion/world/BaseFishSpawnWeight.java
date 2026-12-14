package aquaticexpansion.world;

import aquaticexpansion.AquaticExpansion;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.ModifiableBiomeInfo.BiomeInfo;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

public final class BaseFishSpawnWeight implements BiomeModifier {
    private static final Codec<BaseFishSpawnWeight> COD_CODEC = codecFor(EntityType.COD);
    private static final Codec<BaseFishSpawnWeight> PUFFERFISH_CODEC = codecFor(EntityType.PUFFERFISH);
    private static final Codec<BaseFishSpawnWeight> TROPICAL_FISH_CODEC = codecFor(EntityType.TROPICAL_FISH);
    private static final DeferredRegister<Codec<? extends BiomeModifier>> SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, AquaticExpansion.MOD_ID);

    private final EntityType<?> fish;
    private final HolderSet<Biome> biomes;
    private final int weight;

    private BaseFishSpawnWeight(EntityType<?> fish, HolderSet<Biome> biomes, int weight) {
        this.fish = fish;
        this.biomes = biomes;
        this.weight = weight;
    }

    private static Codec<BaseFishSpawnWeight> codecFor(EntityType<?> fish) {
        return RecordCodecBuilder.create(instance -> instance.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(modifier -> modifier.biomes),
                Codec.intRange(1, Integer.MAX_VALUE).fieldOf("weight").forGetter(modifier -> modifier.weight)
        ).apply(instance, (biomes, weight) -> new BaseFishSpawnWeight(fish, biomes, weight)));
    }

    public static void register(IEventBus bus) {
        SERIALIZERS.register("cod_spawn_weight", () -> COD_CODEC);
        SERIALIZERS.register("pufferfish_spawn_weight", () -> PUFFERFISH_CODEC);
        SERIALIZERS.register("tropical_fish_spawn_weight", () -> TROPICAL_FISH_CODEC);
        SERIALIZERS.register(bus);
    }

    @Override
    public void modify(Holder<Biome> biome, Phase phase, BiomeInfo.Builder builder) {
        if (phase != Phase.BEFORE_EVERYTHING || !biomes.contains(biome)) {
            return;
        }

        // Replace the base entry before normal Forge additions and removals run.
        builder.getMobSpawnSettings().getSpawner(fish.getCategory()).replaceAll(spawn ->
                spawn.type == fish
                        ? new SpawnerData(spawn.type, weight, spawn.minCount, spawn.maxCount)
                        : spawn);
    }

    @Override
    public Codec<BaseFishSpawnWeight> codec() {
        if (fish == EntityType.COD) {
            return COD_CODEC;
        }
        return fish == EntityType.TROPICAL_FISH ? TROPICAL_FISH_CODEC : PUFFERFISH_CODEC;
    }
}
