package aquaticexpansion.trident;

import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModSoundEvents;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.network.NetworkHooks;

public final class Wavefront extends Entity implements IEntityAdditionalSpawnData {
    public enum Medium { AIR, SURFACE, SUBMERGED }

    private static final Vec3 SOUTH = new Vec3(0, 0, 1);
    private static final double VERTICAL_LIMIT_SQR = Math.pow(Math.sin(Math.toRadians(2)), 2);
    private final Set<UUID> contacted = new HashSet<>();
    @Nullable private UUID ownerId;
    @Nullable private UUID primaryId;
    @Nullable private UUID batchId;
    private Vec3 incoming = SOUTH;
    private Vec3 heading = SOUTH;
    private int enchantmentLevel = 1;
    private boolean ghost;
    private Medium medium = Medium.AIR;
    private long started;
    private int processedAge;
    private int clientStartAge;

    public Wavefront(EntityType<? extends Wavefront> type, Level level) {
        super(type, level);
        noPhysics = true;
        noCulling = true;
    }

    @Nullable
    public static Wavefront spawn(ServerLevel level, Vec3 center, Vec3 incoming, @Nullable UUID ownerId,
                                  @Nullable Entity primary, UUID batch, int enchantmentLevel, boolean ghost) {
        return spawn(level, center, center.y, incoming, ownerId, primary, batch, enchantmentLevel, ghost);
    }

    @Nullable
    static Wavefront spawn(ServerLevel level, Vec3 center, double impactY, Vec3 incoming, @Nullable UUID ownerId,
                           @Nullable Entity primary, UUID batch, int enchantmentLevel, boolean ghost) {
        return spawn(level, center, impactY, incoming, null, ownerId, primary, batch, enchantmentLevel, ghost);
    }

    @Nullable
    static Wavefront spawn(ServerLevel level, Vec3 center, double impactY, Vec3 incoming, @Nullable Vec3 launchHeading,
                           @Nullable UUID ownerId, @Nullable Entity primary, UUID batch, int enchantmentLevel, boolean ghost) {
        var wave = new Wavefront(ModEntityTypes.WAVEBREAKER_WAVE.get(), level);
        wave.setPos(center);
        wave.incoming = incoming.lengthSqr() > 1.0E-8 ? incoming.normalize() : SOUTH;
        wave.heading = horizontalHeading(incoming, launchHeading);
        wave.ownerId = ownerId;
        wave.primaryId = primary == null ? null : primary.getUUID();
        wave.batchId = batch;
        wave.enchantmentLevel = Mth.clamp(enchantmentLevel, 1, 2);
        wave.ghost = ghost;
        wave.medium = mediumAt(level, BlockPos.containing(center), impactY, primary);
        wave.started = level.getGameTime();
        if (!level.addFreshEntity(wave)) return null;
        var batches = TridentBatches.get(level);
        batches.retain(batch, wave.getUUID(), level.getGameTime());
        if (!ghost || batches.playGhostSound(batch, level.getGameTime(), true)) {
            var sound = wave.medium == Medium.AIR ? ModSoundEvents.AIR_IMPACT
                    : ghost ? ModSoundEvents.GHOST_WAVE
                    : wave.medium == Medium.SURFACE ? ModSoundEvents.WAVE_RAIN : ModSoundEvents.WAVE_SUBMERGED;
            level.playSound(null, center.x, center.y, center.z, sound.get(), SoundSource.PLAYERS, ghost ? 0.44F : 1, 1);
        }
        return wave;
    }

    static Vec3 horizontalHeading(Vec3 motion, @Nullable Vec3 launchHeading) {
        double horizontal = motion.horizontalDistanceSqr();
        if (launchHeading != null && horizontal < Math.max(1.0E-6, motion.lengthSqr() * VERTICAL_LIMIT_SQR)) {
            return launchHeading;
        }
        return horizontal > 1.0E-8 ? new Vec3(motion.x, 0, motion.z).normalize() : SOUTH;
    }

    public boolean inKnockbackSector(Vec3 offset) {
        // Include both 135° boundaries. The vertical component never narrows the wave.
        double forward = offset.x * heading.x + offset.z * heading.z;
        double lateral = offset.z * heading.x - offset.x * heading.z;
        return forward + Math.abs(lateral) >= -1.0E-9;
    }

    static Medium mediumAt(Level level, BlockPos cell, double impactY, @Nullable Entity primary) {
        double surface = waterSurface(level, cell);
        if (impactY <= surface) {
            var above = cell.above();
            // Only the next cell is needed to check one block of continuous water above the impact.
            if (surface >= above.getY() && waterSurface(level, above) - impactY > 1.0) return Medium.SUBMERGED;
            return Medium.SURFACE;
        }
        if (impactY == cell.getY() && waterSurface(level, cell.below()) == impactY) return Medium.SURFACE;
        if (level.isRainingAt(cell) || (primary != null && touchesWater(level, primary.getBoundingBox()))) {
            return Medium.SURFACE;
        }
        return Medium.AIR;
    }

    private static double waterSurface(Level level, BlockPos cell) {
        var fluid = level.getFluidState(cell);
        return fluid.is(FluidTags.WATER) ? cell.getY() + (double) fluid.getHeight(level, cell) : Double.NEGATIVE_INFINITY;
    }

    private static boolean touchesWater(Level level, AABB body) {
        // Resolve this at impact so the result also covers an entity that just moved into or out of water.
        for (var cell : BlockPos.betweenClosed(Mth.floor(body.minX), Mth.floor(body.minY), Mth.floor(body.minZ),
                Mth.ceil(body.maxX) - 1, Mth.ceil(body.maxY) - 1, Mth.ceil(body.maxZ) - 1)) {
            if (waterSurface(level, cell) > body.minY) return true;
        }
        return false;
    }

    public Medium medium() {
        return medium;
    }

    public boolean ghost() {
        return ghost;
    }

    @Nullable
    public UUID batchId() {
        return batchId;
    }

    public double maximumRadius() {
        return TridentParameters.wave(enchantmentLevel, ghost).radius();
    }

    public float visualAge(float partial) {
        return Math.max(0, clientStartAge + tickCount - 1 + partial);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) return;
        int age = (int) (server.getGameTime() - started);
        if (age >= TridentParameters.WAVE_LIFETIME || batchId == null) {
            discard();
            return;
        }
        if (age > processedAge && processedAge < TridentParameters.WAVE_EXPANSION && age <= TridentParameters.WAVE_EXPANSION) {
            expand(server, Math.max(processedAge, age - 1), age);
        }
        processedAge = Math.max(processedAge, age);
    }

    private void expand(ServerLevel level, int fromAge, int toAge) {
        var stats = TridentParameters.wave(enchantmentLevel, ghost);
        double inner = stats.radius() * TridentParameters.WAVE_PROGRESS.at(fromAge);
        double outer = stats.radius() * TridentParameters.WAVE_PROGRESS.at(toAge);
        var owner = ownerId == null ? null : level.getEntity(ownerId);
        var source = TridentDamage.source(level, TridentDamage.WAVE, this, owner);
        float damage = medium == Medium.AIR ? stats.airDamage() : stats.waterDamage();
        if (primaryId != null) {
            var primary = level.getEntity(primaryId);
            if (primary != null && TridentGeometry.canAffect(owner, ownerId, primary)) {
                contact(level, primary, position(), stats, source, damage);
            }
            primaryId = null;
        }
        var area = new AABB(position(), position()).inflate(outer + TridentParameters.FACE_EPSILON);
        for (var target : level.getEntities(this, area, entity -> (entity instanceof LivingEntity || entity.isPickable())
                && !contacted.contains(entity.getUUID()) && TridentGeometry.canAffect(owner, ownerId, entity))) {
            Vec3 point = exposedContact(target.getBoundingBox(), inner, outer);
            if (point != null) contact(level, target, point, stats, source, damage);
        }
    }

    @Nullable
    private Vec3 exposedContact(AABB box, double inner, double outer) {
        Vec3 center = position();
        Vec3 near = TridentGeometry.nearest(box, center);
        double farX = Math.max(Math.abs(box.minX - center.x), Math.abs(box.maxX - center.x));
        double farY = Math.max(Math.abs(box.minY - center.y), Math.abs(box.maxY - center.y));
        double farZ = Math.max(Math.abs(box.minZ - center.z), Math.abs(box.maxZ - center.z));
        double outerSquare = outer * outer;
        if (near.distanceToSqr(center) > outerSquare || farX * farX + farY * farY + farZ * farZ < inner * inner) return null;
        if (TridentGeometry.exposed(level(), center, near, this)) return near;

        // The closest point can be behind cover even when another side of a large hitbox is exposed.
        for (int i = 0; i < 8; i++) {
            var corner = new Vec3((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY,
                    (i & 4) == 0 ? box.minZ : box.maxZ);
            Vec3 sample = near.lerp(corner, 0.72);
            if (sample.distanceToSqr(center) <= outerSquare && TridentGeometry.exposed(level(), center, sample, this)) return sample;
        }
        Vec3 sample = box.getCenter();
        return sample.distanceToSqr(center) <= outerSquare && TridentGeometry.exposed(level(), center, sample, this) ? sample : null;
    }

    private void contact(ServerLevel level, Entity target, Vec3 point, TridentParameters.WaveStats stats,
                         net.minecraft.world.damagesource.DamageSource source, float damage) {
        UUID targetId = target.getUUID();
        if (!contacted.add(targetId)) return;
        var batches = TridentBatches.get(level);
        if (ghost && batches.hasGhostWaveHit(batchId, targetId)) {
            // Later fronts can still push from their own direction, without another hurt call.
            if (target.isInvulnerableTo(source)
                    || target instanceof LivingEntity living && living.isDamageSourceBlocked(source)) return;
        } else {
            if (!target.hurt(source, damage)) return;
            if (ghost) batches.recordGhostWaveHit(batchId, targetId);
            if (!target.isAlive()) return;
        }
        // TridentDamageMixin suppresses the vanilla hurt impulse for this damage source.
        Vec3 direction = target.getBoundingBox().getCenter().subtract(position());
        if (!inKnockbackSector(direction)) return;
        double resistance = target instanceof LivingEntity living ? living.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) : 0;
        double requested = stats.knockback() * (1 - Math.min(position().distanceTo(point) / stats.radius(), 1))
                * (1 - Mth.clamp(resistance, 0, 1));
        double force = batches.reserveImpulse(batchId, targetId, requested,
                TridentParameters.batchKnockbackLimit(enchantmentLevel));
        if (force <= 0) return;
        direction = direction.lengthSqr() < 1.0E-6 ? incoming : direction.normalize();
        target.setDeltaMovement(target.getDeltaMovement().add(direction.scale(force)));
        target.hasImpulse = true;
        target.hurtMarked = true;
    }

    @Override
    protected void defineSynchedData() {}

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 96 * 96;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void writeSpawnData(FriendlyByteBuf buffer) {
        buffer.writeEnum(medium);
        buffer.writeVarInt(enchantmentLevel);
        buffer.writeBoolean(ghost);
        buffer.writeVarInt((int) (level().getGameTime() - started));
        buffer.writeDouble(heading.x);
        buffer.writeDouble(heading.z);
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buffer) {
        medium = buffer.readEnum(Medium.class);
        enchantmentLevel = buffer.readVarInt();
        ghost = buffer.readBoolean();
        clientStartAge = buffer.readVarInt();
        heading = new Vec3(buffer.readDouble(), 0, buffer.readDouble());
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (ownerId != null) tag.putUUID("Owner", ownerId);
        if (primaryId != null) tag.putUUID("Primary", primaryId);
        if (batchId != null) tag.putUUID("Batch", batchId);
        tag.putLong("Started", started);
        tag.putInt("Age", processedAge);
        tag.putInt("WaveLevel", enchantmentLevel);
        tag.putBoolean("Ghost", ghost);
        tag.putInt("Medium", medium.ordinal());
        tag.putDouble("IncomingX", incoming.x);
        tag.putDouble("IncomingY", incoming.y);
        tag.putDouble("IncomingZ", incoming.z);
        tag.putDouble("HeadingX", heading.x);
        tag.putDouble("HeadingZ", heading.z);
        var hits = new ListTag();
        contacted.forEach(id -> hits.add(NbtUtils.createUUID(id)));
        tag.put("Contacted", hits);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        ownerId = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        primaryId = tag.hasUUID("Primary") ? tag.getUUID("Primary") : null;
        batchId = tag.hasUUID("Batch") ? tag.getUUID("Batch") : null;
        started = tag.getLong("Started");
        processedAge = tag.getInt("Age");
        enchantmentLevel = Mth.clamp(tag.getInt("WaveLevel"), 1, 2);
        ghost = tag.getBoolean("Ghost");
        medium = Medium.values()[Mth.clamp(tag.getInt("Medium"), 0, Medium.values().length - 1)];
        incoming = new Vec3(tag.getDouble("IncomingX"), tag.getDouble("IncomingY"), tag.getDouble("IncomingZ"));
        heading = tag.contains("HeadingX") ? horizontalHeading(new Vec3(tag.getDouble("HeadingX"), 0, tag.getDouble("HeadingZ")), null)
                : horizontalHeading(incoming, null);
        contacted.clear();
        for (var hit : tag.getList("Contacted", Tag.TAG_INT_ARRAY)) contacted.add(NbtUtils.loadUUID(hit));
    }
}
