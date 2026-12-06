package aquaticexpansion.item;

import net.minecraft.world.item.component.ItemAttributeModifiers;

import net.minecraft.world.entity.EquipmentSlotGroup;

import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;

public final class CutlassItem extends SwordItem {
    public static final float SWEEP_BONUS = 0.15F;
    public static final int RUSTED_DURABILITY = 83;
    private static final double ATTACK_SPEED_MODIFIER = -2.2;
    private static final int SWORD_DAMAGE_MODIFIER = 3;
    private final float damageModifier;
    private final boolean materialRepair;

    public CutlassItem(Tier tier, Properties properties) {
        this(tier, tier.getAttackDamageBonus(), properties, true);
    }

    public static CutlassItem rusted() {
        return new CutlassItem(Tiers.IRON, Tiers.STONE.getAttackDamageBonus(), new Properties(), false);
    }

    private CutlassItem(Tier tier, float tierDamage, Properties properties, boolean materialRepair) {
        super(tier, properties.attributes(ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_ID,
                        SWORD_DAMAGE_MODIFIER + tierDamage - 0.5F, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_ID,
                        ATTACK_SPEED_MODIFIER, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .build()));
        this.materialRepair = materialRepair;
        damageModifier = SWORD_DAMAGE_MODIFIER + tierDamage - 0.5F;
    }

    public float getDamage() {
        return damageModifier;
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack ingredient) {
        // Rusted cutlasses can use vanilla item combination and Mending while their material is undecided.
        return materialRepair && super.isValidRepairItem(stack, ingredient);
    }
}
