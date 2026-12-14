package aquaticexpansion.loot;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntry;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryType;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntries;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

final class OceanCatchEntry extends LootPoolEntryContainer {
    static final MapCodec<OceanCatchEntry> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            LootPoolEntries.CODEC.listOf().fieldOf("children").forGetter(entry -> entry.originalEntries),
            LootItemCondition.DIRECT_CODEC.listOf().optionalFieldOf("conditions", List.of())
                    .forGetter(entry -> entry.conditions)).apply(instance, OceanCatchEntry::new));

    private final List<LootPoolEntryContainer> originalEntries;

    OceanCatchEntry(List<LootPoolEntryContainer> originalEntries, List<LootItemCondition> conditions) {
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
        for (int i = 0; i < originalEntries.size(); i++) {
            originalEntries.get(i).validate(context.forChild(".children[" + i + "]"));
        }
    }
}
