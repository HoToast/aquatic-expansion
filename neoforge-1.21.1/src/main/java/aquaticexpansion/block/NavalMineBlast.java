package aquaticexpansion.block;

import aquaticexpansion.registry.ModSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class NavalMineBlast {
    private static final double TNT_ENTITY_RADIUS = 8.0;
    private static final double RADIUS_MULTIPLIER = 2.0 / 3.0;
    private static final float DAMAGE_MULTIPLIER = 2.0F / 3.0F;
    private static final double RADIUS = TNT_ENTITY_RADIUS * RADIUS_MULTIPLIER;

    private NavalMineBlast() {}

    static void explode(ServerLevel level, BlockPos pos) {
        Vec3 center = Vec3.atCenterOf(pos);
        var damageType = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.EXPLOSION);
        DamageSource source = new DamageSource(damageType, center);
        var explosion = new Explosion(level, null, center.x, center.y, center.z,
                (float) (RADIUS / 2.0), false, Explosion.BlockInteraction.KEEP);
        AABB bounds = new AABB(center, center).inflate(RADIUS);
        for (Entity target : level.getEntities((Entity) null, bounds, Entity::isAlive)) {
            double distance = Math.sqrt(target.distanceToSqr(center));
            if (distance > RADIUS || target.ignoreExplosion(explosion) || target.isSpectator()) {
                continue;
            }
            float exposure = Explosion.getSeenPercent(center, target);
            if (exposure <= 0.0F) {
                continue;
            }
            double impact = (1.0 - distance / RADIUS) * exposure;
            // Use the vanilla TNT curve at the equivalent relative distance, with independent damage scaling.
            float tntDamage = (float) ((impact * impact + impact) / 2.0 * 7.0 * TNT_ENTITY_RADIUS + 1.0);
            target.hurt(source, tntDamage * DAMAGE_MULTIPLIER);
        }

        int span = (int) RADIUS;
        for (BlockPos candidate : BlockPos.betweenClosed(pos.offset(-span, -span, -span), pos.offset(span, span, span))) {
            if (candidate.distSqr(pos) <= RADIUS * RADIUS && level.hasChunkAt(candidate)
                    && level.getBlockState(candidate).getBlock() instanceof NavalMineBlock) {
                NavalMineBlock.trigger(level, candidate);
            }
        }

        level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y, center.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.BUBBLE, center.x, center.y, center.z, 28, 0.7, 0.55, 0.7, 0.1);
        level.playSound(null, pos, ModSoundEvents.NAVAL_MINE_EXPLODE.get(), SoundSource.BLOCKS, 1.3F, 0.85F);
    }
}
