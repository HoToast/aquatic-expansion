package aquaticexpansion.mixin;

import aquaticexpansion.item.FlintlockItem;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class FlintlockReloadDamageMixin implements FlintlockItem.ReloadState {
    @Unique
    private static final EntityDataAccessor<Long> aquaticExpansion$reloadTick =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.LONG);

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void aquaticExpansion$defineReloadTick(SynchedEntityData.Builder builder, CallbackInfo callback) {
        builder.define(aquaticExpansion$reloadTick, -1L);
    }

    @Override
    public long aquaticExpansion$reloadStart() {
        return ((Player) (Object) this).getEntityData().get(aquaticExpansion$reloadTick);
    }

    @Override
    public void aquaticExpansion$reloadStart(long tick) {
        ((Player) (Object) this).getEntityData().set(aquaticExpansion$reloadTick, tick);
    }
}
