package aquaticexpansion.loot;

import aquaticexpansion.AquaticExpansion;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class UniformLootingBonus extends LootItemConditionalFunction {
    private static final MapCodec<UniformLootingBonus> CODEC =
            RecordCodecBuilder.mapCodec(instance -> commonFields(instance).apply(instance, UniformLootingBonus::new));
    private static final DeferredRegister<LootItemFunctionType<?>> FUNCTIONS =
            DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, AquaticExpansion.MOD_ID);
    private static final DeferredHolder<LootItemFunctionType<?>, LootItemFunctionType<UniformLootingBonus>> TYPE =
            FUNCTIONS.register("uniform_looting_bonus", () -> new LootItemFunctionType<>(CODEC));

    private UniformLootingBonus(List<LootItemCondition> conditions) {
        super(conditions);
    }

    public static void register(IEventBus modEventBus) {
        FUNCTIONS.register(modEventBus);
    }

    @Override
    public LootItemFunctionType<UniformLootingBonus> getType() {
        return TYPE.get();
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        return Set.of(LootContextParams.ATTACKING_ENTITY);
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        var looting = context.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(Enchantments.LOOTING);
        int level = context.getParamOrNull(LootContextParams.ATTACKING_ENTITY) instanceof LivingEntity attacker
                ? EnchantmentHelper.getEnchantmentLevel(looting, attacker) : 0;
        level = EventHooks.getEntityLootEnchantmentLevel(looting, level, context);
        if (level > 0) {
            stack.grow(context.getRandom().nextInt(level + 1));
        }
        return stack;
    }

}
