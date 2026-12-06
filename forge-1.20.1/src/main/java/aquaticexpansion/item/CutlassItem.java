package aquaticexpansion.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;

public final class CutlassItem extends SwordItem {
    public static final float SWEEP_BONUS = 0.15F;
    private static final double ATTACK_SPEED_MODIFIER = -2.2;
    private static final int SWORD_DAMAGE_MODIFIER = 3;
    private final float damageModifier;
    private final Multimap<Attribute, AttributeModifier> mainHandModifiers;
    private final boolean materialRepair;

    public CutlassItem(Tier tier, Properties properties) {
        this(tier, tier.getAttackDamageBonus(), properties, true);
    }

    public static CutlassItem rusted() {
        return new CutlassItem(Tiers.IRON, Tiers.STONE.getAttackDamageBonus(), new Properties().durability(83), false);
    }

    private CutlassItem(Tier tier, float tierDamage, Properties properties, boolean materialRepair) {
        super(tier, SWORD_DAMAGE_MODIFIER, (float) ATTACK_SPEED_MODIFIER, properties);
        this.materialRepair = materialRepair;
        damageModifier = SWORD_DAMAGE_MODIFIER + tierDamage - 0.5F;
        mainHandModifiers = ImmutableMultimap.of(
                Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_UUID, "Weapon modifier",
                        damageModifier, AttributeModifier.Operation.ADDITION),
                Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_UUID, "Weapon modifier",
                        ATTACK_SPEED_MODIFIER, AttributeModifier.Operation.ADDITION));
    }

    @Override
    public float getDamage() {
        return damageModifier;
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        return slot == EquipmentSlot.MAINHAND ? mainHandModifiers : super.getDefaultAttributeModifiers(slot);
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack ingredient) {
        // Rusted cutlasses can use vanilla item combination and Mending while their material is undecided.
        return materialRepair && super.isValidRepairItem(stack, ingredient);
    }
}
