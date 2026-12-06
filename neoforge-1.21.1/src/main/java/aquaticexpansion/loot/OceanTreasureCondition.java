package aquaticexpansion.loot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import java.util.Locale;
import java.util.Set;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;

record OceanTreasureCondition(OceanFishing.Species species) implements LootItemCondition {
    static final MapCodec<OceanTreasureCondition> CODEC = Codec.STRING.comapFlatMap(value -> switch (value) {
        case "anglerfish" -> DataResult.success(new OceanTreasureCondition(OceanFishing.Species.ANGLERFISH));
        case "cuttlefish" -> DataResult.success(new OceanTreasureCondition(OceanFishing.Species.CUTTLEFISH));
        default -> DataResult.error(() -> "Unknown ocean fishing treasure species: " + value);
    }, condition -> condition.species.name().toLowerCase(Locale.ROOT)).fieldOf("species");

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

}
