package aquaticexpansion.mixin;

import aquaticexpansion.loot.OceanFishing;
import aquaticexpansion.registry.ModItems;
import com.mojang.serialization.DynamicOps;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.LootDataType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LootDataType.class)
abstract class FishingLootTablesMixin {
    @Unique
    private static final Set<String> AQUATIC_EXPANSION_VANILLA_FISH = Set.of(
            "cod", "salmon", "tropical_fish", "pufferfish");

    @Inject(method = "deserialize", at = @At("HEAD"))
    private void aquaticExpansion$extendFishingTables(ResourceLocation id, DynamicOps<?> ops, Object value, CallbackInfoReturnable<Optional<?>> callback) {
        if (!((LootDataType<?>)(Object)this).registryKey().equals(Registries.LOOT_TABLE)
                || !(value instanceof JsonElement table)) {
            return;
        }
        boolean fishing = BuiltInLootTables.FISHING_FISH.location().equals(id);
        if ((!fishing && !BuiltInLootTables.FISHING_TREASURE.location().equals(id))
                || !table.isJsonObject() || !GsonHelper.isArrayNode(table.getAsJsonObject(), "pools")) {
            return;
        }

        for (JsonElement element : table.getAsJsonObject().getAsJsonArray("pools")) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject pool = element.getAsJsonObject();
            if (!GsonHelper.isArrayNode(pool, "entries") || !aquaticExpansion$isSingleRoll(pool)) {
                continue;
            }
            boolean changed = fishing ? aquaticExpansion$wrapVanillaFish(pool)
                    : aquaticExpansion$extendTreasure(pool.getAsJsonArray("entries"));
            if (changed) {
                return;
            }
        }
    }

    @Unique
    private static boolean aquaticExpansion$isSingleRoll(JsonObject pool) {
        // The special roll is per catch. Leave pools with custom roll counts unchanged.
        return GsonHelper.isNumberValue(pool, "rolls") && pool.get("rolls").getAsDouble() == 1
                && (!pool.has("bonus_rolls") || GsonHelper.isNumberValue(pool, "bonus_rolls")
                && pool.get("bonus_rolls").getAsDouble() == 0);
    }

    @Unique
    private static boolean aquaticExpansion$wrapVanillaFish(JsonObject pool) {
        JsonArray entries = pool.getAsJsonArray("entries");
        var branches = new java.util.HashSet<String>();
        JsonArray original = new JsonArray();
        for (JsonElement element : entries) {
            if (aquaticExpansion$isVanillaFish(element)) {
                original.add(element);
                branches.add(aquaticExpansion$vanillaPath(element.getAsJsonObject(), "name"));
            }
        }
        if (!branches.equals(AQUATIC_EXPANSION_VANILLA_FISH) || original.size() != branches.size()) {
            return false;
        }
        JsonObject wrapper = new JsonObject();
        wrapper.addProperty("type", OceanFishing.CATCH_ENTRY);
        wrapper.add("children", original);

        JsonArray updated = new JsonArray();
        boolean inserted = false;
        for (JsonElement element : entries) {
            if (!aquaticExpansion$isVanillaFish(element)) {
                updated.add(element);
            } else if (!inserted) {
                updated.add(wrapper);
                inserted = true;
            }
        }
        pool.add("entries", updated);
        return true;
    }

    @Unique
    private static boolean aquaticExpansion$isVanillaFish(JsonElement element) {
        if (!element.isJsonObject()) {
            return false;
        }
        JsonObject entry = element.getAsJsonObject();
        return aquaticExpansion$vanillaPath(entry, "type").equals("item")
                && AQUATIC_EXPANSION_VANILLA_FISH.contains(aquaticExpansion$vanillaPath(entry, "name"))
                && !entry.has("conditions") && !entry.has("functions");
    }

    @Unique
    private static boolean aquaticExpansion$extendTreasure(JsonArray entries) {
        String liver = ModItems.ANGLERFISH_LIVER.getId().toString();
        String bone = ModItems.CUTTLEBONE.getId().toString();
        boolean vanillaPool = false;
        boolean hasLiver = false;
        boolean hasBone = false;
        for (JsonElement element : entries) {
            if (element.isJsonObject()) {
                JsonObject entry = element.getAsJsonObject();
                vanillaPool |= aquaticExpansion$vanillaPath(entry, "type").equals("item")
                        && aquaticExpansion$vanillaPath(entry, "name").equals("name_tag");
                String item = GsonHelper.getAsString(entry, "name", "");
                hasLiver |= item.equals(liver);
                hasBone |= item.equals(bone);
            }
        }
        if (vanillaPool && !hasLiver) {
            entries.add(aquaticExpansion$treasure(liver, "anglerfish", 1));
        }
        if (vanillaPool && !hasBone) {
            entries.add(aquaticExpansion$treasure(bone, "cuttlefish", 2));
        }
        return vanillaPool;
    }

    @Unique
    private static JsonObject aquaticExpansion$treasure(String item, String species, int weight) {
        JsonObject condition = new JsonObject();
        condition.addProperty("condition", OceanFishing.TREASURE_CONDITION);
        condition.addProperty("species", species);
        JsonArray conditions = new JsonArray();
        conditions.add(condition);

        JsonObject entry = new JsonObject();
        entry.addProperty("type", "minecraft:item");
        entry.addProperty("name", item);
        entry.addProperty("weight", weight);
        entry.add("conditions", conditions);
        return entry;
    }

    @Unique
    private static String aquaticExpansion$vanillaPath(JsonObject value, String key) {
        String name = GsonHelper.getAsString(value, key, "");
        return name.startsWith("minecraft:") ? name.substring("minecraft:".length()) : name;
    }
}

