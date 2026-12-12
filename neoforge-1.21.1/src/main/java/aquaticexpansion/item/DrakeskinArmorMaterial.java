package aquaticexpansion.item;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class DrakeskinArmorMaterial {
    private static final DeferredRegister<ArmorMaterial> MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, AquaticExpansion.MOD_ID);

    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> INSTANCE = MATERIALS.register("drakeskin",
            () -> new ArmorMaterial(
                    ArmorMaterials.IRON.value().defense(),
                    ArmorMaterials.IRON.value().enchantmentValue(), SoundEvents.ARMOR_EQUIP_LEATHER, () -> Ingredient.of(ModItems.SEA_DRAKE_HIDE.get()),
                    List.of(new ArmorMaterial.Layer(ResourceLocation.fromNamespaceAndPath(
                            AquaticExpansion.MOD_ID, "drakeskin"))), 0.0F, 0.0F));

    private DrakeskinArmorMaterial() {
    }

    public static int durability(ArmorItem.Type type) {
        return type.getDurability(15);
    }

    public static void register(IEventBus bus) {
        MATERIALS.register(bus);
    }
}
