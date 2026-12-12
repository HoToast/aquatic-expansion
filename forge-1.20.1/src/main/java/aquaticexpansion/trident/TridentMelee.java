package aquaticexpansion.trident;

import aquaticexpansion.AquaticExpansion;
import java.util.UUID;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.ItemAttributeModifierEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class TridentMelee {
    private static final AttributeModifier REACH = new AttributeModifier(
            UUID.fromString("305e6ce8-cfd6-4e73-9b72-e1dfcfdaa823"), "Trident reach", 1, AttributeModifier.Operation.ADDITION);

    private TridentMelee() {}

    @SubscribeEvent
    public static void addReach(ItemAttributeModifierEvent event) {
        if (event.getSlotType() == EquipmentSlot.MAINHAND && event.getItemStack().is(Items.TRIDENT)) {
            event.addModifier(ForgeMod.ENTITY_REACH.get(), REACH);
        }
    }

    public static boolean canAttack(Player player, Entity target) {
        var eye = player.getEyePosition();
        var bounds = target.getBoundingBox().inflate(target.getPickRadius());
        double reach = player.getEntityReach();
        if (reach <= 0 || bounds.distanceToSqr(eye) > reach * reach) return false;
        var end = eye.add(player.getLookAngle().scale(reach));
        // Attack packets identify the entity. A turn may arrive after the attack, so fall back to its closest point.
        var hit = bounds.clip(eye, end).orElseGet(() -> TridentGeometry.nearest(bounds, eye));
        return eye.equals(hit) || player.level().clip(new ClipContext(eye, hit, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }
}
