package aquaticexpansion.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ArmorItem;
import net.minecraftforge.common.ForgeMod;

public final class DrakeskinArmorItem extends ArmorItem {
    private static final double SWIM_BONUS_PER_PIECE = 0.15;

    private final Multimap<Attribute, AttributeModifier> attributes;

    public DrakeskinArmorItem(Type type) {
        super(DrakeskinArmorMaterial.INSTANCE, type, new Properties());
        UUID id = UUID.nameUUIDFromBytes(("aquatic_expansion:drakeskin_swim/" + type.getSlot().getName())
                .getBytes(StandardCharsets.UTF_8));
        attributes = ImmutableMultimap.<Attribute, AttributeModifier>builder()
                .putAll(super.getDefaultAttributeModifiers(type.getSlot()))
                .put(ForgeMod.SWIM_SPEED.get(),
                        new AttributeModifier(id, "Drakeskin swim speed", SWIM_BONUS_PER_PIECE, AttributeModifier.Operation.ADDITION))
                .build();
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        return slot == getEquipmentSlot() ? attributes : super.getDefaultAttributeModifiers(slot);
    }
}
