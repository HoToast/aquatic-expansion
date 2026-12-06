package aquaticexpansion.loot;

import aquaticexpansion.AquaticExpansion;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class UniformLootingBonus extends LootItemConditionalFunction {
    private static final DeferredRegister<LootItemFunctionType> FUNCTIONS =
            DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, AquaticExpansion.MOD_ID);
    private static final RegistryObject<LootItemFunctionType> TYPE =
            FUNCTIONS.register("uniform_looting_bonus", () -> new LootItemFunctionType(new Serializer()));

    private UniformLootingBonus(LootItemCondition[] conditions) {
        super(conditions);
    }

    public static void register(IEventBus modEventBus) {
        FUNCTIONS.register(modEventBus);
    }

    @Override
    public LootItemFunctionType getType() {
        return TYPE.get();
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        return Set.of(LootContextParams.THIS_ENTITY, LootContextParams.KILLER_ENTITY, LootContextParams.DAMAGE_SOURCE);
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        int level = context.getLootingModifier();
        if (level > 0) {
            stack.grow(context.getRandom().nextInt(level + 1));
        }
        return stack;
    }

    private static final class Serializer extends LootItemConditionalFunction.Serializer<UniformLootingBonus> {
        @Override
        public UniformLootingBonus deserialize(JsonObject json, JsonDeserializationContext context,
                                              LootItemCondition[] conditions) {
            return new UniformLootingBonus(conditions);
        }
    }
}
