package aquaticexpansion.mixin;

import aquaticexpansion.trident.TridentAttacks;
import aquaticexpansion.trident.TridentGeometry;
import aquaticexpansion.trident.VanillaTridentAccess;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ThrownTrident.class)
abstract class ThrownTridentMixin implements VanillaTridentAccess {
    @Shadow private ItemStack tridentItem;
    @Shadow private boolean dealtDamage;
    @Unique @Nullable private UUID aquaticExpansion$batchId;
    @Unique private boolean aquaticExpansion$waveSpent;
    @Unique @Nullable private Vec3 aquaticExpansion$launchHeading;

    @Override
    public ItemStack aquaticExpansion$stack() {
        return tridentItem;
    }

    @Override
    public UUID aquaticExpansion$batch() {
        return aquaticExpansion$batchId;
    }

    @Override
    public void aquaticExpansion$batch(@Nullable UUID batch) {
        aquaticExpansion$batchId = batch;
    }

    @Override
    public boolean aquaticExpansion$spentWave() {
        return aquaticExpansion$waveSpent || dealtDamage;
    }

    @Override
    public void aquaticExpansion$spendWave() {
        aquaticExpansion$waveSpent = true;
    }

    @Override
    public Vec3 aquaticExpansion$launchHeading() {
        return aquaticExpansion$launchHeading;
    }

    @Override
    public void aquaticExpansion$launchHeading(Vec3 heading) {
        aquaticExpansion$launchHeading = heading;
    }

    @Redirect(method = "onHitEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;isThundering()Z"))
    private boolean aquaticExpansion$allowChannelingInRain(Level level) {
        return TridentAttacks.canChannelInWeather(level);
    }

    @Inject(method = "onHitEntity", at = @At("HEAD"))
    private void aquaticExpansion$waveOnEntity(EntityHitResult hit, CallbackInfo callback) {
        var trident = (ThrownTrident) (Object) this;
        if (trident.level().isClientSide || aquaticExpansion$spentWave() || TridentAttacks.waveLevel(tridentItem) == 0) return;
        var start = trident.position();
        var stop = TridentGeometry.clip(trident.level(), start, start.add(trident.getDeltaMovement()), trident).getLocation();
        var point = TridentGeometry.bodyHit(hit.getEntity(), start, stop);
        TridentAttacks.nativeImpact(trident, point, point.y, hit.getEntity());
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void aquaticExpansion$writeWaveState(CompoundTag tag, CallbackInfo callback) {
        if (aquaticExpansion$batchId != null) tag.putUUID("AquaticExpansionTridentBatch", aquaticExpansion$batchId);
        if (aquaticExpansion$waveSpent) tag.putBoolean("AquaticExpansionWaveSpent", true);
        if (aquaticExpansion$launchHeading != null) {
            tag.putDouble("AquaticExpansionWaveHeadingX", aquaticExpansion$launchHeading.x);
            tag.putDouble("AquaticExpansionWaveHeadingZ", aquaticExpansion$launchHeading.z);
        }
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void aquaticExpansion$readWaveState(CompoundTag tag, CallbackInfo callback) {
        aquaticExpansion$batchId = tag.hasUUID("AquaticExpansionTridentBatch") ? tag.getUUID("AquaticExpansionTridentBatch") : null;
        aquaticExpansion$waveSpent = tag.getBoolean("AquaticExpansionWaveSpent");
        aquaticExpansion$launchHeading = tag.contains("AquaticExpansionWaveHeadingX")
                ? new Vec3(tag.getDouble("AquaticExpansionWaveHeadingX"), 0, tag.getDouble("AquaticExpansionWaveHeadingZ")) : null;
    }
}
