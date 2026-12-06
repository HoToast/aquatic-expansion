package aquaticexpansion.mixin;

import aquaticexpansion.effect.Paralysis;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class ParalysisLivingMixin implements Paralysis.Access {
    @Shadow public float xxa;
    @Shadow public float yya;
    @Shadow public float zza;
    @Shadow protected boolean jumping;

    @Unique @Nullable private Paralysis.State aquaticExpansion$paralysis;
    @Unique private long aquaticExpansion$paralysisClientEnd;

    @Override
    @Nullable
    public Paralysis.State aquaticExpansion$paralysisState() {
        return aquaticExpansion$paralysis;
    }

    @Override
    public void aquaticExpansion$setParalysisState(@Nullable Paralysis.State state) {
        aquaticExpansion$paralysis = state;
    }

    @Override
    public long aquaticExpansion$paralysisClientEnd() {
        return aquaticExpansion$paralysisClientEnd;
    }

    @Override
    public void aquaticExpansion$setParalysisClientEnd(long end) {
        aquaticExpansion$paralysisClientEnd = end;
    }

    @Inject(method = "onEffectAdded", at = @At("TAIL"))
    private void aquaticExpansion$effectAdded(MobEffectInstance effect, @Nullable Entity source, CallbackInfo ci) {
        Paralysis.effectAdded((LivingEntity) (Object) this, effect);
    }

    @Inject(method = "onEffectRemoved", at = @At("TAIL"))
    private void aquaticExpansion$effectRemoved(MobEffectInstance effect, CallbackInfo ci) {
        Paralysis.effectRemoved((LivingEntity) (Object) this, effect);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void aquaticExpansion$saveParalysis(CompoundTag tag, CallbackInfo ci) {
        Paralysis.save((LivingEntity) (Object) this, tag);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void aquaticExpansion$loadParalysis(CompoundTag tag, CallbackInfo ci) {
        Paralysis.load((LivingEntity) (Object) this, tag);
    }

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void aquaticExpansion$clearActiveMovement(CallbackInfo ci) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (Paralysis.isActive(entity)) {
            xxa = 0.0F;
            yya = 0.0F;
            zza = 0.0F;
            jumping = false;
            if (entity instanceof Player) {
                entity.setSwimming(false);
            }
        }
    }

    @ModifyVariable(method = "travel", at = @At("HEAD"), argsOnly = true)
    private Vec3 aquaticExpansion$blockTravelInput(Vec3 input) {
        return Paralysis.isActive((LivingEntity) (Object) this) ? Vec3.ZERO : input;
    }

    @Inject(method = "jumpFromGround", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$blockJump(CallbackInfo ci) {
        if (Paralysis.isActive((LivingEntity) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Z)V", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$blockSwing(InteractionHand hand, boolean showToOwner, CallbackInfo ci) {
        if (Paralysis.isActive((LivingEntity) (Object) this)) {
            ci.cancel();
        }
    }
}
