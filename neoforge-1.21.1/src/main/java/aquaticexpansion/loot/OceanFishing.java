package aquaticexpansion.loot;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.worldgen.HairtailSpawns;
import aquaticexpansion.worldgen.PelagicBiomes;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.ObjIntConsumer;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntry;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryType;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class OceanFishing {
    public static final String CATCH_ENTRY = AquaticExpansion.MOD_ID + ":ocean_catch";
    public static final String TREASURE_CONDITION = AquaticExpansion.MOD_ID + ":ocean_treasure";

    private static final DeferredRegister<LootPoolEntryType> ENTRY_TYPES =
            DeferredRegister.create(Registries.LOOT_POOL_ENTRY_TYPE, AquaticExpansion.MOD_ID);
    private static final DeferredRegister<LootItemConditionType> CONDITION_TYPES =
            DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, AquaticExpansion.MOD_ID);
    static final DeferredHolder<LootPoolEntryType, LootPoolEntryType> CATCH_TYPE = ENTRY_TYPES.register("ocean_catch",
            () -> new LootPoolEntryType(OceanCatchEntry.CODEC));
    static final DeferredHolder<LootItemConditionType, LootItemConditionType> TREASURE_TYPE = CONDITION_TYPES.register("ocean_treasure",
            () -> new LootItemConditionType(OceanTreasureCondition.CODEC));

    private static final Set<ResourceKey<Biome>> OCEANS = Set.of(
            Biomes.OCEAN, Biomes.DEEP_OCEAN, Biomes.WARM_OCEAN, Biomes.LUKEWARM_OCEAN,
            Biomes.DEEP_LUKEWARM_OCEAN, Biomes.COLD_OCEAN, Biomes.DEEP_COLD_OCEAN,
            Biomes.FROZEN_OCEAN, Biomes.DEEP_FROZEN_OCEAN);

    private OceanFishing() {
    }

    public static void register(IEventBus bus) {
        ENTRY_TYPES.register(bus);
        CONDITION_TYPES.register(bus);
    }

    static List<WeightedCatch> catchPool(LootContext context, List<LootPoolEntry> original) {
        if (!(context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof FishingHook hook)) {
            return List.of();
        }
        Holder<Biome> biome = context.getLevel().getBiome(hook.blockPosition());
        List<WeightedCatch> candidates = new ArrayList<>();
        if (biome.is(PelagicBiomes.PELAGIC_OCEAN)) {
            // Pelagic fishing previously used the original fish table. Keep its weights and functions.
            for (LootPoolEntry entry : original) {
                candidates.add(new WeightedCatch(entry.getWeight(context.getLuck()) * 10, entry::createItemStack));
            }
        }
        forEachRegionalCatch(biome, (species, weight) ->
                candidates.add(new WeightedCatch(species.catchItem.get(), weight)));
        return candidates;
    }

    // Keep the resolved pool and the documentation export on the same selection rules.
    static void forEachRegionalCatch(Holder<Biome> biome, ObjIntConsumer<Species> add) {
        if (biome.is(PelagicBiomes.PELAGIC_OCEAN)) {
            add.accept(Species.HAIRTAIL, Species.HAIRTAIL.scaledWeight(biome));
            return;
        }
        boolean frozenRiver = biome.is(Biomes.FROZEN_RIVER);
        if (!isOcean(biome) && !biome.is(Biomes.RIVER) && !frozenRiver) {
            return;
        }

        for (Species species : Species.values()) {
            if (species == Species.STURGEON && !frozenRiver) {
                continue;
            }
            int weight = species.scaledWeight(biome);
            if (weight > 0) {
                add.accept(species, weight);
            }
        }
    }

    static boolean isOcean(Holder<Biome> biome) {
        return biome.unwrapKey().map(OCEANS::contains).orElse(false);
    }

    static WeightedCatch chooseCatch(List<WeightedCatch> candidates, RandomSource random) {
        int pick = random.nextInt(candidates.stream().mapToInt(WeightedCatch::weight).sum());
        for (WeightedCatch candidate : candidates) {
            pick -= candidate.weight();
            if (pick < 0) {
                return candidate;
            }
        }
        throw new IllegalStateException("Ocean fishing draw is outside its total weight");
    }

    record WeightedCatch(int weight, BiConsumer<Consumer<ItemStack>, LootContext> drop) {
        WeightedCatch(Item item, int weight) {
            this(weight, (output, context) -> output.accept(new ItemStack(item)));
        }
    }

    enum Species {
        COD(() -> EntityType.COD, () -> Items.COD),
        SALMON(() -> EntityType.SALMON, () -> Items.SALMON),
        TROPICAL_FISH(() -> EntityType.TROPICAL_FISH, () -> Items.TROPICAL_FISH, 2),
        PUFFERFISH(() -> EntityType.PUFFERFISH, () -> Items.PUFFERFISH),
        CATFISH(ModEntityTypes.CATFISH, ModItems.RAW_CATFISH),
        STURGEON(ModEntityTypes.STURGEON, ModItems.RAW_STURGEON, 5),
        MACKEREL(ModEntityTypes.MACKEREL, ModItems.RAW_MACKEREL),
        SKIPJACK_TUNA(ModEntityTypes.SKIPJACK_TUNA, ModItems.RAW_SKIPJACK_TUNA),
        CUTTLEFISH(ModEntityTypes.CUTTLEFISH, ModItems.RAW_CUTTLEFISH),
        MARINE_ANGELFISH(ModEntityTypes.MARINE_ANGELFISH, ModItems.RAW_MARINE_ANGELFISH, 6),
        SEA_BREAM(ModEntityTypes.SEA_BREAM, ModItems.RAW_SEA_BREAM),
        GROUPER(ModEntityTypes.GROUPER, ModItems.RAW_GROUPER),
        BARRACUDA(ModEntityTypes.BARRACUDA, ModItems.RAW_BARRACUDA),
        SEA_URCHIN(ModEntityTypes.SEA_URCHIN, ModItems.RAW_SEA_URCHIN),
        LIONFISH(ModEntityTypes.LIONFISH, ModItems.RAW_LIONFISH),
        HAIRTAIL(ModEntityTypes.HAIRTAIL, ModItems.RAW_HAIRTAIL, 7);

        private final Supplier<? extends EntityType<?>> entityType;
        private final Supplier<? extends Item> catchItem;
        private final int weightTenths;

        Species(Supplier<? extends EntityType<?>> entityType, Supplier<? extends Item> catchItem) {
            this(entityType, catchItem, 10);
        }

        // Tenths preserve fractional catch weights without rounding low-weight species away.
        Species(Supplier<? extends EntityType<?>> entityType, Supplier<? extends Item> catchItem,
                int weightTenths) {
            this.entityType = entityType;
            this.catchItem = catchItem;
            this.weightTenths = weightTenths;
        }

        int scaledWeight(Holder<Biome> holder) {
            if (this == HAIRTAIL) {
                return HairtailSpawns.baseWeight(holder) * weightTenths;
            }
            Biome biome = holder.value();
            EntityType<?> type = entityType.get();
            var settings = EntityType.getKey(type).getNamespace().equals("minecraft")
                    ? biome.modifiableBiomeInfo().getOriginalBiomeInfo().mobSpawnSettings()
                    : biome.getMobSettings();
            return settings.getMobs(type.getCategory()).unwrap().stream()
                    .filter(spawner -> spawner.type == type)
                    .mapToInt(spawner -> spawner.getWeight().asInt() * weightTenths)
                    .sum();
        }
    }
}
