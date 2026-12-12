package aquaticexpansion.loot;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class CursedCoralTreasure {
    private static final String POOL_NAME = AquaticExpansion.MOD_ID + ":cursed_coral_treasure";
    private static final float CHANCE = 0.05F;
    // Add only confirmed core treasure table IDs. Ordinary or shared tables are not eligible.
    private static final Set<ResourceLocation> CORE_TABLES = Set.of(BuiltInLootTables.UNDERWATER_RUIN_BIG.location());

    private CursedCoralTreasure() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void addPool(LootTableLoadEvent event) {
        if (!CORE_TABLES.contains(event.getName()) || event.getTable().getPool(POOL_NAME) != null) return;
        event.getTable().addPool(LootPool.lootPool().name(POOL_NAME)
                .setRolls(ConstantValue.exactly(1))
                .when(LootItemRandomChanceCondition.randomChance(CHANCE))
                .add(LootItem.lootTableItem(ModItems.CURSED_CORAL_SWORD.get()))
                .build());
    }
}
