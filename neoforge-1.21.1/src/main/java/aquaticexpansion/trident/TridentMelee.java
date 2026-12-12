package aquaticexpansion.trident;

import aquaticexpansion.AquaticExpansion;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class TridentMelee {
    private static final AttributeModifier REACH = new AttributeModifier(
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "trident_reach"), 1, AttributeModifier.Operation.ADD_VALUE);

    private TridentMelee() {}

    @SubscribeEvent
    public static void addReach(ItemAttributeModifierEvent event) {
        if (event.getItemStack().is(Items.TRIDENT)) {
            event.addModifier(Attributes.ENTITY_INTERACTION_RANGE, REACH, EquipmentSlotGroup.MAINHAND);
        }
    }

    public static boolean canAttack(Player player, Entity target) {
        var eye = player.getEyePosition();
        var bounds = target.getBoundingBox().inflate(target.getPickRadius());
        double reach = player.entityInteractionRange();
        if (reach <= 0 || bounds.distanceToSqr(eye) > reach * reach) return false;
        var end = eye.add(player.getLookAngle().scale(reach));
        // Attack packets identify the entity. A turn may arrive after the attack, so fall back to its closest point.
        var hit = bounds.clip(eye, end).orElseGet(() -> TridentGeometry.nearest(bounds, eye));
        return eye.equals(hit) || player.level().clip(new ClipContext(eye, hit, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }
}
