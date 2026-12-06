package aquaticexpansion.mixin;

import aquaticexpansion.effect.MerfolkEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LivingEntity.class)
abstract class MerfolkSwimmingMixin {
    @Shadow protected abstract float getWaterSlowDown();

    @Redirect(method = "travel", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/LivingEntity;moveRelative(FLnet/minecraft/world/phys/Vec3;)V"))
    private void aquaticExpansion$addHorizontalSwimThrust(LivingEntity entity, float acceleration, Vec3 input) {
        Vec3 before = entity.getDeltaMovement();
        entity.moveRelative(acceleration, input);
        if (!(entity instanceof Player player) || !player.isInWater() || player.getAbilities().flying
                || !MerfolkEffect.isActive(player)) {
            return;
        }

        // In steady swimming the displacement per tick is thrust / (1 - drag).
        // Compute Depth Strider I's ratio and apply it to the actual, already enchanted thrust.
        float depthBlend = (player.onGround() ? 1.0F : 0.5F) / 3.0F;
        float vanillaThrust = 0.02F;
        float enchantedThrust = vanillaThrust + (player.getSpeed() - vanillaThrust) * depthBlend;
        float dragRatio = 1.0F;
        if (!player.hasEffect(MobEffects.DOLPHINS_GRACE)) {
            float vanillaDrag = player.isSprinting() ? 0.9F : getWaterSlowDown();
            float enchantedDrag = vanillaDrag + (0.54600006F - vanillaDrag) * depthBlend;
            dragRatio = (1.0F - vanillaDrag) / (1.0F - enchantedDrag);
        }

        double extra = Math.max(1.0F, enchantedThrust / vanillaThrust * dragRatio) - 1.0D;
        Vec3 after = entity.getDeltaMovement();
        Vec3 thrust = after.subtract(before);
        entity.setDeltaMovement(after.add(thrust.x * extra, 0.0D, thrust.z * extra));
    }
}
