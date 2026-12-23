package aquaticexpansion.mako;

import aquaticexpansion.AquaticExpansion;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.Event;

/** One synchronous, breadth-first settlement per initial hull failure. No world block pass. */
public final class MakoBlast extends DamageSource {
    public static final ResourceKey<DamageType> TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "mako_01_blast"));
    static final double RADIUS = 6, HEIGHT = 2.5;
    static final float MAX_DAMAGE = 30;

    public record Report(UUID id, Optional<UUID> driver, Set<UUID> kills, int hostiles) {}

    /** Server game bus, once per hull, after its final direct hit. No live driver required. */
    public static final class Resolved extends Event {
        public final ServerLevel level;
        public final Report result;

        private Resolved(ServerLevel level, Report result) {
            this.level = level;
            this.result = result;
        }
    }

    private record Wreck(MakoEntity hull, Player driver) {}
    private final ArrayList<Wreck> chain;

    private MakoBlast(ServerLevel level, Vec3 center, ArrayList<Wreck> chain) {
        super(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(TYPE), center);
        this.chain = chain;
    }

    static void enqueue(MakoEntity hull, Player driver, DamageSource cause) {
        var wreck = new Wreck(hull, driver);
        if (cause instanceof MakoBlast parent && !parent.chain.isEmpty()) {
            parent.chain.add(wreck);
            return;
        }
        var queue = new ArrayList<Wreck>();
        queue.add(wreck);
        for (int i = 0; i < queue.size(); i++) {
            Wreck next = queue.get(i);
            ServerLevel level = (ServerLevel)next.hull.level();
            Vec3 center = next.hull.position().add(0, HEIGHT, 0);
            new MakoBlast(level, center, queue).detonate(level, center, next);
        }
        // Even the first hull's inventory must survive its neighbours' secondary blasts.
        for (var entry : queue) entry.hull.dropAndRemove(true);
        queue.clear();
    }

    private void detonate(ServerLevel level, Vec3 center, Wreck wreck) {
        var kills = new HashSet<UUID>();
        int hostiles = 0;
        // Snapshot occupants before damage can eject them. Occupied hulls handle their own damage.
        var targets = level.getEntities(wreck.hull, new AABB(center, center).inflate(RADIUS),
                e -> e.isAlive() && !e.isSpectator() && !(e.getVehicle() instanceof MakoEntity));
        var explosion = new Explosion(level, wreck.hull, center.x, center.y, center.z,
                (float)(RADIUS / 2), false, Explosion.BlockInteraction.KEEP);
        for (Entity target : targets) {
            if (!target.isAlive() || target.ignoreExplosion(explosion)) continue;
            Vec3 delta = target.getBoundingBox().getCenter().subtract(center);
            double distance = delta.length();
            if (distance >= RADIUS) continue;
            double impact = (1 - distance / RADIUS) * Explosion.getSeenPercent(center, target);
            if (impact <= 0) continue;
            boolean hit = target.hurt(this, (float)(MAX_DAMAGE * impact));
            if (hit && target instanceof LivingEntity victim && victim.isDeadOrDying()
                    && victim.getLastDamageSource() == this && kills.add(victim.getUUID()) && hostile(victim)) {
                hostiles++;
            }
            if (target.isAlive() && !(target instanceof Player p && p.getAbilities().flying)) {
                Vec3 direction = distance < 1.0e-5 ? new Vec3(0, 1, 0) : delta.scale(1 / distance);
                double impulse = target instanceof LivingEntity living
                        ? impact * (1 - living.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.EXPLOSION_KNOCKBACK_RESISTANCE))
                        : impact;
                target.push(direction.x * impulse, direction.y * impulse, direction.z * impulse);
                target.hurtMarked = true;
            }
        }
        var result = new Report(UUID.randomUUID(), Optional.ofNullable(wreck.driver).map(Entity::getUUID),
                Set.copyOf(kills), hostiles);
        NeoForge.EVENT_BUS.post(new Resolved(level, result));
        level.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.NEUTRAL, 2F, .78F);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y, center.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, center.x, center.y, center.z, 18, .8, .65, .8, .12);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z, 36, .8, .7, .8, .4);
        if (level.getFluidState(BlockPos.containing(center)).is(FluidTags.WATER)) {
            level.sendParticles(ParticleTypes.BUBBLE, center.x, center.y, center.z, 60, 1.3, 1.2, 1.3, .22);
        }
    }

    static boolean hostile(LivingEntity victim) {
        return victim instanceof Enemy && !(victim instanceof NeutralMob)
                && !(victim instanceof Spider) && !(victim instanceof Piglin);
    }
}
