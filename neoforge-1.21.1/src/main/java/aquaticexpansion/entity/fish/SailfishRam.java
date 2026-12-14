package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class SailfishRam {
    private static final double MIN_SPEED_SQUARED = 0.30 * 0.30;
    private static final double HEAD_HEIGHT = 0.36;
    // Distances from the model origin in blocks. Overlapping volumes cover head through bill tip.
    private static final NosePart[] NOSE = {
        new NosePart(0.64, 0.15), new NosePart(0.82, 0.10), new NosePart(0.99, 0.085),
        new NosePart(1.14, 0.07), new NosePart(1.26, 0.065)
    };
    private static final double NOSE_REACH = 1.40;
    private static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "sailfish_ram"));

    private final Sailfish fish;
    private final Set<UUID> contacts = new HashSet<>();
    private final Set<UUID> hitThisTick = new HashSet<>();
    private long hitTick = Long.MIN_VALUE;
    private long biteTick = Long.MIN_VALUE;
    @Nullable private UUID biteTarget;

    SailfishRam(Sailfish fish) {
        this.fish = fish;
    }

    void recordBite(Entity target, long tick) {
        biteTick = tick;
        biteTarget = target.getUUID();
    }

    boolean hitThisTick(Entity target, long tick) {
        return hitTick == tick && hitThisTick.contains(target.getUUID());
    }

    void afterTravel(Vec3 start) {
        if (!(fish.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 end = fish.position();
        Vec3 movement = end.subtract(start);
        // Position subtraction at large world coordinates can lose a few nanoblocks.
        boolean fast = movement.lengthSqr() + 1.0E-8 >= MIN_SPEED_SQUARED;
        if (contacts.isEmpty() && (!fast || !fish.isInWater())) {
            return;
        }

        Vec3 forward = Vec3.directionFromRotation(0.0F, fish.getYRot());
        AABB body = fish.getBoundingBox();
        AABB startBody = body.move(movement.scale(-1));
        // Keep a hit recorded while any part of the fish still overlaps the target.
        contacts.removeIf(id -> {
            Entity entity = level.getEntity(id);
            if (entity == null || !entity.isAlive()) {
                return true;
            }
            AABB target = entity.getBoundingBox();
            return !touchesFish(target, startBody, start, forward) && !touchesFish(target, body, end, forward);
        });
        if (!fast || !fish.isInWater()) {
            return;
        }
        float damage = switch (level.getDifficulty()) {
            case PEACEFUL -> 0;
            case EASY -> 4;
            case NORMAL -> 6;
            case HARD -> 8;
        };
        if (damage == 0.0F) {
            return;
        }
        long now = level.getGameTime();
        if (now != hitTick) {
            hitTick = now;
            hitThisTick.clear();
        }
        AABB swept = new AABB(start, end).inflate(NOSE_REACH, 0.55, NOSE_REACH);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, swept, this::isValidTarget)) {
            UUID id = target.getUUID();
            if (contacts.contains(id) || hitThisTick.contains(id) || now == biteTick && id.equals(biteTarget)
                    || !noseIntersects(target.getBoundingBox(), start, end, forward)) {
                continue;
            }
            var type = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE);
            if (target.hurt(new RamDamageSource(type, fish), damage)) {
                contacts.add(id);
                hitThisTick.add(id);
                fish.recordPredationHit(target);
            }
        }
    }

    private boolean isValidTarget(LivingEntity target) {
        return target != fish && target.isAlive() && target.isAttackable() && !target.isSpectator()
                && !fish.isAlliedTo(target) && (!(target instanceof Player player) || !player.isCreative());
    }

    private static boolean touchesFish(AABB target, AABB body, Vec3 position, Vec3 forward) {
        if (body.intersects(target) || noseIntersects(target, position, position, forward)) {
            return true;
        }
        // The model's tail extends past the navigation hitbox. It only keeps an existing contact alive.
        Vec3 tailBase = position.add(0.0, HEAD_HEIGHT, 0.0).subtract(forward.scale(0.5));
        Vec3 tailTip = tailBase.subtract(forward.scale(0.70));
        AABB expanded = target.inflate(0.13, 0.22, 0.13);
        return expanded.contains(tailBase) || expanded.contains(tailTip) || expanded.clip(tailBase, tailTip).isPresent();
    }

    private static boolean noseIntersects(AABB target, Vec3 start, Vec3 end, Vec3 forward) {
        for (NosePart part : NOSE) {
            Vec3 offset = forward.scale(part.distance()).add(0.0, HEAD_HEIGHT, 0.0);
            Vec3 from = start.add(offset);
            Vec3 to = end.add(offset);
            AABB expanded = target.inflate(part.radius());
            if (expanded.contains(from) || expanded.contains(to) || expanded.clip(from, to).isPresent()) {
                return true;
            }
        }
        return false;
    }

    private static final class RamDamageSource extends DamageSource {
        private RamDamageSource(Holder<DamageType> type, Sailfish fish) {
            super(type, fish);
        }

        @Override
        public Component getLocalizedDeathMessage(LivingEntity victim) {
            // Vanilla's ".player" suffix denotes kill credit, not the victim's type.
            if (victim instanceof Player) {
                return Component.translatable("death.attack.sailfish_ram.player_victim", victim.getDisplayName());
            }
            return super.getLocalizedDeathMessage(victim);
        }
    }

    private record NosePart(double distance, double radius) {
    }
}
