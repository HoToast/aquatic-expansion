package aquaticexpansion.mixin;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Projectile.class)
public interface TridentProjectileOwnerAccess {
    @Nullable
    @Accessor("ownerUUID")
    UUID aquaticExpansion$ownerId();
}
