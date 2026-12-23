package aquaticexpansion.client.renderer;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.renderer.SwimPitch.Profile;
import aquaticexpansion.entity.fish.AbstractMarinePredator;
import aquaticexpansion.entity.fish.AbstractMarinePredator.Motion;
import aquaticexpansion.entity.fish.Chimaera;
import aquaticexpansion.entity.fish.FlashlightFish;
import aquaticexpansion.entity.fish.LeopardShark;
import aquaticexpansion.entity.fish.Mackerel;
import aquaticexpansion.entity.fish.ShortfinMakoShark;
import aquaticexpansion.entity.fish.SkipjackTuna;
import aquaticexpansion.entity.fish.Tuna;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import aquaticexpansion.entity.fish.AbstractMarineFish;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
public final class MarineSwimRenderPose {
    private static final float MAX_SWIM_PITCH = 45.0F;

    // Values never hold the entity. Sample once per client tick even at low or variable FPS.
    private static final Map<AbstractMarineFish, SwimPitch> POSES = new WeakHashMap<>();

    private static Profile profile(AbstractMarineFish fish) {
        if (fish instanceof Mackerel) return Profile.MACKEREL;
        if (fish instanceof SkipjackTuna) return Profile.SKIPJACK_TUNA;
        if (fish instanceof Tuna) return Profile.BLUEFIN_TUNA;
        if (fish instanceof ShortfinMakoShark) return Profile.SHORTFIN_MAKO_SHARK;
        if (fish instanceof LeopardShark) return Profile.LEOPARD_SHARK;
        if (fish instanceof Chimaera) return Profile.CHIMAERA;
        if (fish instanceof FlashlightFish) return Profile.FLASHLIGHT_FISH;
        return null;
    }

    private static boolean fast(AbstractMarineFish fish) {
        if (fish instanceof Mackerel m) return m.fleeAnimationBlend(1) > 0.5F;
        if (fish instanceof SkipjackTuna s) return s.isFleeing();
        if (fish instanceof Chimaera c) return c.isFleeing();
        if (fish instanceof FlashlightFish f) return f.isFleeing();
        return fish instanceof AbstractMarinePredator p && (p.motion() == Motion.FLEE || p.motion() == Motion.PREDATE);
    }

    private static boolean swimming(AbstractMarineFish fish) {
        return fish.isAlive() && fish.isInWater() && !fish.isStranded() && !fish.isNoAi()
                && !(fish instanceof ShortfinMakoShark shark && shark.motion() == Motion.BREACH);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft client = Minecraft.getInstance();
        if (client.isPaused() || POSES.isEmpty()) return;
        var entries = POSES.entrySet().iterator();
        while (entries.hasNext()) {
            var entry = entries.next();
            var fish = entry.getKey();
            if (fish.level() != client.level || fish.isRemoved() || !swimming(fish)) {
                entries.remove();
                continue;
            }
            entry.getValue().tick(fish.tickCount, fish.getX() - fish.xo, fish.getY() - fish.yo,
                    fish.getZ() - fish.zo, true, fast(fish));
        }
    }

    private MarineSwimRenderPose() {}

    static void applyPitch(AbstractMarineFish fish, PoseStack stack, float partialTick) {
        applyPitch(fish, stack, partialTick, MAX_SWIM_PITCH);
    }

    static void applyPitch(AbstractMarineFish fish, PoseStack stack, float partialTick, float maxPitch) {
        if (!swimming(fish)) return;
        Profile selected = profile(fish);
        if (selected != null) {
            SwimPitch pose = POSES.computeIfAbsent(fish, ignored -> new SwimPitch(selected));
            stack.mulPose(Axis.XP.rotationDegrees(pose.render(partialTick)));
        } else {
            float pitch = Mth.lerp(partialTick, fish.xRotO, fish.getXRot());
            stack.mulPose(Axis.XP.rotationDegrees(-Mth.clamp(pitch, -maxPitch, maxPitch)));
        }
    }
}
