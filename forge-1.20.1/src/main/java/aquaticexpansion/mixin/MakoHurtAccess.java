package aquaticexpansion.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LivingEntity.class)
public interface MakoHurtAccess {
    @Accessor("lastHurt") float aquaticExpansion$previousDamage();
    @Accessor("lastHurt") void aquaticExpansion$previousDamage(float damage);
}
