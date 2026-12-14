package aquaticexpansion.loot;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntry;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryType;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

final class OceanCatchEntry extends LootPoolEntryContainer {
    private final LootPoolEntryContainer[] originalEntries;

    OceanCatchEntry(LootPoolEntryContainer[] originalEntries, LootItemCondition[] conditions) {
        super(conditions);
        this.originalEntries = originalEntries;
    }

    @Override
    public LootPoolEntryType getType() {
        return OceanFishing.CATCH_TYPE.get();
    }

    @Override
    public boolean expand(LootContext context, Consumer<LootPoolEntry> output) {
        if (!canRun(context)) {
            return false;
        }
        // Replace the four ordinary entries together. Other fish-table entries keep their share.
        List<LootPoolEntry> original = new ArrayList<>();
        boolean expanded = expandOriginal(context, original::add);
        var candidates = OceanFishing.catchPool(context, original);
        if (candidates.isEmpty()) {
            original.forEach(output);
            return expanded;
        }
        int weight = original.stream().mapToInt(entry -> entry.getWeight(context.getLuck())).sum();
        if (weight <= 0) {
            return expanded;
        }
        output.accept(new LootPoolEntry() {
            @Override
            public int getWeight(float luck) {
                return weight;
            }

            @Override
            public void createItemStack(Consumer<ItemStack> consumer, LootContext lootContext) {
                OceanFishing.chooseCatch(candidates, lootContext.getRandom()).drop().accept(consumer, lootContext);
            }
        });
        return true;
    }

    private boolean expandOriginal(LootContext context, Consumer<LootPoolEntry> output) {
        boolean expanded = false;
        for (LootPoolEntryContainer entry : originalEntries) {
            expanded |= entry.expand(context, output);
        }
        return expanded;
    }

    @Override
    public void validate(ValidationContext context) {
        super.validate(context);
        for (int i = 0; i < originalEntries.length; i++) {
            originalEntries[i].validate(context.forChild(".children[" + i + "]"));
        }
    }

    static final class Serializer extends LootPoolEntryContainer.Serializer<OceanCatchEntry> {
        @Override
        public void serializeCustom(JsonObject json, OceanCatchEntry entry, JsonSerializationContext context) {
            json.add("children", context.serialize(entry.originalEntries));
        }

        @Override
        public OceanCatchEntry deserializeCustom(JsonObject json, JsonDeserializationContext context,
                                                  LootItemCondition[] conditions) {
            return new OceanCatchEntry(GsonHelper.getAsObject(json, "children", context,
                    LootPoolEntryContainer[].class), conditions);
        }
    }
}
