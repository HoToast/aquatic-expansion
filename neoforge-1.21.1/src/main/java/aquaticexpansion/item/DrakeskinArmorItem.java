package aquaticexpansion.item;

import aquaticexpansion.AquaticExpansion;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.neoforge.common.NeoForgeMod;

public final class DrakeskinArmorItem extends ArmorItem {
    private static final double SWIM_BONUS_PER_PIECE = 0.10;

    public DrakeskinArmorItem(Type type) {
        super(DrakeskinArmorMaterial.INSTANCE, type, new Properties().durability(DrakeskinArmorMaterial.durability(type)));
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        var id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
                "drakeskin_swim/" + getEquipmentSlot().getName());
        var modifier = new AttributeModifier(id, SWIM_BONUS_PER_PIECE, AttributeModifier.Operation.ADD_VALUE);
        return super.getDefaultAttributeModifiers().withModifierAdded(NeoForgeMod.SWIM_SPEED, modifier,
                EquipmentSlotGroup.bySlot(getEquipmentSlot()));
    }
}
