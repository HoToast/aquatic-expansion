package aquaticexpansion.loot;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.worldgen.HairtailSpawns;
import aquaticexpansion.worldgen.PelagicBiomes;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biomes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Emit the resolved registry after biome modifiers, including the position-dependent hairtail pool. */
@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SpawnTableGameTest {
    private static final Set<String> VANILLA = Set.of("cod", "salmon", "tropical_fish", "pufferfish", "squid", "dolphin");

    @GameTest(template = "sea_platinum_test", batch = "ecology_export")
    public static void exportAquaticSpawnWeights(GameTestHelper test) {
        var rows = new TreeSet<String>();
        var registry = test.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        for (var holder : registry.holders().toList()) {
            var biome = holder.key().location();
            boolean regional = OceanFishing.isOcean(holder) || holder.is(Biomes.RIVER) || holder.is(Biomes.FROZEN_RIVER);
            boolean includeVanilla = regional || holder.is(Biomes.MANGROVE_SWAMP) || holder.is(PelagicBiomes.PELAGIC_OCEAN);
            for (var category : MobCategory.values()) {
                for (var entry : holder.value().getMobSettings().getMobs(category).unwrap()) {
                    var id = EntityType.getKey(entry.type);
                    if (!id.getNamespace().equals(AquaticExpansion.MOD_ID) && !(includeVanilla
                            && id.getNamespace().equals("minecraft") && VANILLA.contains(id.getPath()))) continue;
                    test.assertTrue(!id.toString().equals("aquatic_expansion:hairtail"), "Static hairtail entry in " + biome);
                    String row = "spawn|" + biome + "|" + id + "|" + category.name() + "|"
                            + entry.getWeight().asInt() + "|" + entry.minCount + "|" + entry.maxCount;
                    test.assertTrue(rows.add(row), "Duplicate spawn entry " + row);
                }
            }
            int weight = HairtailSpawns.baseWeight(holder);
            if (weight > 0) rows.add("spawn|" + biome + "|aquatic_expansion:hairtail|WATER_AMBIENT|"
                    + weight + "|" + HairtailSpawns.MIN_PACK + "|" + HairtailSpawns.MAX_PACK);
            OceanFishing.forEachRegionalCatch(holder, (fish, tenths) -> {
                String row = "fish|" + biome + "|" + fish.name() + "|" + tenths;
                test.assertTrue(tenths > 0 && rows.add(row), "Invalid or duplicate catch " + row);
            });
        }
        test.assertTrue(!rows.isEmpty(), "No spawns exported");
        rows.forEach(row -> System.out.println("AE_TABLE|" + row));
        System.out.println("AE_TABLE|total|" + rows.size());
        test.succeed();
    }
}
