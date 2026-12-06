package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class CuttlefishInk {
    private static final double RADIUS = 1.5;
    private static final int DURATION_TICKS = 60;
    private static final int BLINDNESS_TICKS = 200;
    private static final int BURST_TICK = 5;
    private static final Map<ServerLevel, List<Cloud>> CLOUDS = new IdentityHashMap<>();

    private CuttlefishInk() {
    }

    static void release(ServerLevel level, Cuttlefish source) {
        Cloud cloud = new Cloud(source.getUUID(), source.getBoundingBox().getCenter(), level.getGameTime());
        CLOUDS.computeIfAbsent(level, ignored -> new ArrayList<>()).add(cloud);
        cloud.sendParticles(level, 16);
    }

    @SubscribeEvent
    public static void tickLevel(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) {
            return;
        }
        List<Cloud> clouds = CLOUDS.get(level);
        if (clouds != null) {
            for (int i = clouds.size() - 1; i >= 0; i--) {
                if (!clouds.get(i).tick(level)) {
                    clouds.remove(i);
                }
            }
            if (clouds.isEmpty()) {
                CLOUDS.remove(level);
            }
        }
    }

    @SubscribeEvent
    public static void unloadLevel(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            CLOUDS.remove(level);
        }
    }

    private static final class Cloud {
        private final UUID source;
        private final Vec3 center;
        private final long bornAt;
        private final AABB bounds;
        private final Set<UUID> exposed = new HashSet<>();

        private Cloud(UUID source, Vec3 center, long bornAt) {
            this.source = source;
            this.center = center;
            this.bornAt = bornAt;
            bounds = AABB.ofSize(center, RADIUS * 2, RADIUS * 2, RADIUS * 2).inflate(1.0E-6);
        }

        private boolean tick(ServerLevel level) {
            long age = level.getGameTime() - bornAt;
            if (age >= DURATION_TICKS) {
                return false;
            }
            for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, bounds,
                    candidate -> candidate.isAlive() && !candidate.isSpectator()
                            && !candidate.getUUID().equals(source)
                            && candidate.getBoundingBox().distanceToSqr(center) <= RADIUS * RADIUS)) {
                if (exposed.add(entity.getUUID())) {
                    entity.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLINDNESS_TICKS));
                }
                // A predator can begin hunting the source after its first exposure.
                if (entity instanceof AbstractMarinePredator predator) {
                    predator.onCuttlefishInk(source);
                } else if (entity instanceof Barracuda barracuda) {
                    barracuda.onCuttlefishInk(source);
                } else if (entity instanceof Grouper grouper) {
                    grouper.onCuttlefishInk(source);
                }
            }
            if (age == BURST_TICK) {
                sendParticles(level, 24);
            } else if (age > BURST_TICK && age % 5 == 0) {
                sendParticles(level, 5);
            }
            return true;
        }

        private void sendParticles(ServerLevel level, int count) {
            var random = level.random;
            for (int i = 0; i < count; i++) {
                Vec3 offset;
                do {
                    offset = new Vec3(random.nextDouble() * 2 - 1, random.nextDouble() * 2 - 1,
                            random.nextDouble() * 2 - 1);
                } while (offset.lengthSqr() > 1.0);
                Vec3 point = center.add(offset.scale(RADIUS));
                level.sendParticles(ParticleTypes.SQUID_INK, point.x, point.y, point.z, 1, 0, 0, 0, 0);
            }
        }
    }
}
