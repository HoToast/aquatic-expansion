package aquaticexpansion.mixin;

import net.minecraft.world.entity.projectile.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractArrow.class)
public interface HarpoonArrowAccess {
    @Invoker("setPierceLevel")
    void aquaticExpansion$setPierceLevel(byte pierceLevel);
}
