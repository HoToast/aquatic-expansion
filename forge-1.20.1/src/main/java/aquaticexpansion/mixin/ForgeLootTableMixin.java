package aquaticexpansion.mixin;

import aquaticexpansion.AquaticExpansion;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraftforge.common.ForgeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ForgeHooks.class, remap = false)
abstract class ForgeLootTableMixin {
    @Unique
    private static final String AQUATIC_EXPANSION_NUGGET = AquaticExpansion.MOD_ID + ":sea_platinum_nugget";

    @Inject(method = "loadLootTable", at = @At("HEAD"))
    private static void aquaticExpansion$addSeaPlatinumNuggets(Gson gson, ResourceLocation tableId, JsonElement table,
            boolean custom, CallbackInfoReturnable<LootTable> callback) {
        boolean buriedTreasure = BuiltInLootTables.BURIED_TREASURE.equals(tableId);
        if (!buriedTreasure && !BuiltInLootTables.SHIPWRECK_TREASURE.equals(tableId)) {
            return;
        }
        if (!table.isJsonObject() || !GsonHelper.isArrayNode(table.getAsJsonObject(), "pools")) {
            return;
        }
        // Reuse the active resource's rolls, pool conditions and other entries.
        for (JsonElement pool : table.getAsJsonObject().getAsJsonArray("pools")) {
            if (pool.isJsonObject() && GsonHelper.isArrayNode(pool.getAsJsonObject(), "entries")) {
                aquaticExpansion$extendDiamondPool(pool.getAsJsonObject().getAsJsonArray("entries"),
                        buriedTreasure ? 2 : 1, buriedTreasure ? 5 : 4);
            }
        }
    }

    @Unique
    private static void aquaticExpansion$extendDiamondPool(JsonArray entries, int min, int max) {
        JsonObject diamond = null;
        for (JsonElement element : entries) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject entry = element.getAsJsonObject();
            String type = GsonHelper.getAsString(entry, "type", "");
            if (!type.equals("minecraft:item") && !type.equals("item")) {
                continue;
            }
            String item = GsonHelper.getAsString(entry, "name", "");
            if (item.equals(AQUATIC_EXPANSION_NUGGET)) {
                return;
            }
            if (diamond == null && (item.equals("minecraft:diamond") || item.equals("diamond"))) {
                diamond = entry;
            }
        }
        if (diamond == null) {
            return;
        }

        JsonObject nugget = new JsonObject();
        nugget.addProperty("type", "minecraft:item");
        nugget.addProperty("name", AQUATIC_EXPANSION_NUGGET);
        for (String property : new String[]{"weight", "quality", "conditions"}) {
            if (diamond.has(property)) {
                nugget.add(property, diamond.get(property).deepCopy());
            }
        }
        JsonObject count = new JsonObject();
        count.addProperty("type", "minecraft:uniform");
        count.addProperty("min", min);
        count.addProperty("max", max);
        JsonObject setCount = new JsonObject();
        setCount.addProperty("function", "minecraft:set_count");
        setCount.add("count", count);
        JsonArray functions = new JsonArray();
        functions.add(setCount);
        nugget.add("functions", functions);
        entries.add(nugget);
    }
}
