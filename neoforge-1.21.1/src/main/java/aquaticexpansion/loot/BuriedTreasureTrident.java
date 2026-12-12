package aquaticexpansion.loot;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class BuriedTreasureTrident {
    private static final String POOL_NAME = AquaticExpansion.MOD_ID + ":buried_treasure_trident";

    private BuriedTreasureTrident() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void addPool(LootTableLoadEvent event) {
        if (!BuiltInLootTables.BURIED_TREASURE.equals(event.getName())) return;
        var table = event.getTable();
        if (table.getPool(POOL_NAME) != null) return;
        table.addPool(LootPool.lootPool().name(POOL_NAME)
                .setRolls(ConstantValue.exactly(1))
                .when(LootItemRandomChanceCondition.randomChance(0.10F))
                .add(LootItem.lootTableItem(Items.TRIDENT))
                .build());
    }
}
