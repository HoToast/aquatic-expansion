package aquaticexpansion.item;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class SeaPlatinumArmorMaterial {
    private static final DeferredRegister<ArmorMaterial> MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, AquaticExpansion.MOD_ID);

    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> INSTANCE = MATERIALS.register("sea_platinum",
            () -> new ArmorMaterial(
                    Map.of(ArmorItem.Type.HELMET, 4, ArmorItem.Type.CHESTPLATE, 9,
                            ArmorItem.Type.LEGGINGS, 7, ArmorItem.Type.BOOTS, 4),
                    12, SoundEvents.ARMOR_EQUIP_IRON, () -> Ingredient.of(ModItems.SEA_PLATINUM_INGOT.get()),
                    List.of(new ArmorMaterial.Layer(ResourceLocation.fromNamespaceAndPath(
                            AquaticExpansion.MOD_ID, "sea_platinum"))), 2.0F, 0.0F));

    private SeaPlatinumArmorMaterial() {
    }

    public static int durability(ArmorItem.Type type) {
        return switch (type) {
            case HELMET -> 309;
            case CHESTPLATE -> 449;
            case LEGGINGS -> 421;
            case BOOTS -> 365;
            case BODY -> throw new IllegalArgumentException("Sea platinum has no animal armor");
        };
    }

    public static void register(IEventBus bus) {
        MATERIALS.register(bus);
    }
}
