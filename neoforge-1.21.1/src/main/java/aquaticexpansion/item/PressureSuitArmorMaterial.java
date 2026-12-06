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

public final class PressureSuitArmorMaterial {
    private static final DeferredRegister<ArmorMaterial> MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, AquaticExpansion.MOD_ID);

    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> INSTANCE = MATERIALS.register("pressure_suit",
            () -> new ArmorMaterial(
                    Map.of(ArmorItem.Type.CHESTPLATE, 7),
                    12, SoundEvents.ARMOR_EQUIP_IRON, () -> Ingredient.of(ModItems.SEA_PLATINUM_INGOT.get()),
                    List.of(new ArmorMaterial.Layer(ResourceLocation.fromNamespaceAndPath(
                            AquaticExpansion.MOD_ID, "pressure_suit"))), 1.0F, 0.0F));

    private PressureSuitArmorMaterial() {
    }

    public static void register(IEventBus bus) {
        MATERIALS.register(bus);
    }
}
