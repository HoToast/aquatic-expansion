package aquaticexpansion.loot;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import java.util.Locale;
import java.util.Set;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;

record OceanTreasureCondition(OceanFishing.Species species) implements LootItemCondition {
    @Override
    public LootItemConditionType getType() {
        return OceanFishing.TREASURE_TYPE.get();
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        return Set.of(LootContextParams.THIS_ENTITY);
    }

    @Override
    public boolean test(LootContext context) {
        if (!(context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof FishingHook hook)
                || !hook.isOpenWaterFishing()) {
            return false;
        }
        var biome = context.getLevel().getBiome(hook.blockPosition());
        return OceanFishing.isOcean(biome) && species.scaledWeight(biome.value()) > 0;
    }

    static final class Serializer implements net.minecraft.world.level.storage.loot.Serializer<OceanTreasureCondition> {
        @Override
        public void serialize(JsonObject json, OceanTreasureCondition condition, JsonSerializationContext context) {
            json.addProperty("species", condition.species().name().toLowerCase(Locale.ROOT));
        }

        @Override
        public OceanTreasureCondition deserialize(JsonObject json, JsonDeserializationContext context) {
            return switch (GsonHelper.getAsString(json, "species")) {
                case "anglerfish" -> new OceanTreasureCondition(OceanFishing.Species.ANGLERFISH);
                case "cuttlefish" -> new OceanTreasureCondition(OceanFishing.Species.CUTTLEFISH);
                default -> throw new JsonParseException("Unknown ocean fishing treasure species");
            };
        }
    }
}
