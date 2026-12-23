package aquaticexpansion.mixin;

import aquaticexpansion.client.model.MakoCabMotion;
import aquaticexpansion.config.MakoClientConfig;
import aquaticexpansion.mako.MakoEntity;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Camera.class)
abstract class MakoCameraMixin {
    @Shadow protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "setup", at = @At("TAIL"))
    private void aquaticExpansion$seat(BlockGetter level, Entity viewer, boolean detached, boolean mirrored,
                                       float partial, CallbackInfo ci) {
        if (detached || !viewer.isAlive() || !(viewer.getVehicle() instanceof MakoEntity m) || m.pilot() != viewer) return;
        // Compress the visual seat suspension on foot contact. Player eye height, aim
        // and the server's oxygen sampling plane remain at the original position.
        var base = m.getPosition(partial);
        float strength = MakoClientConfig.MOTION.get().floatValue();
        var motion = MakoCabMotion.sample(m, partial, strength);
        setPosition(base.x, base.y + MakoEntity.EYES + motion.eyeOffset(), base.z);
    }

    // Increase the request before vanilla clips the eight camera rays against walls.
    @ModifyVariable(method = "getMaxZoom", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double aquaticExpansion$frameChassis(double zoom) {
        var rider = ((Camera)(Object)this).getEntity();
        return rider != null && rider.getVehicle() instanceof MakoEntity ? zoom * 1.8F : zoom;
    }
}
