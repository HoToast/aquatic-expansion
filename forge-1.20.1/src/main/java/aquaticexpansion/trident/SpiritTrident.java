package aquaticexpansion.trident;

import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModSoundEvents;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.network.NetworkHooks;

public final class SpiritTrident extends Projectile implements IEntityAdditionalSpawnData {
    private static final EntityDataAccessor<Boolean> IMPACT = SynchedEntityData.defineId(SpiritTrident.class, EntityDataSerializers.BOOLEAN);
    @Nullable private UUID ownerId;
    @Nullable private UUID batchId;
    @Nullable private Vec3 launchHeading;
    private int spiritLevel;
    private int waveLevel;
    private int impaling;
    private boolean channeling;
    private long expires;
    private long impactStarted;
    private int clientImpactTick;
    private int spawnOwnerId;
    private int spawnAge;

    public SpiritTrident(EntityType<? extends SpiritTrident> type, Level level) {
        super(type, level);
    }

    SpiritTrident(ServerLevel level, Player owner, UUID batch, Vec3 position, Vec3 velocity,
                  int spiritLevel, int waveLevel, int impaling, boolean channeling) {
        this(ModEntityTypes.SPIRIT_TRIDENT.get(), level);
        setOwner(owner);
        ownerId = owner.getUUID();
        batchId = batch;
        setPos(position);
        setDeltaMovement(velocity);
        setFacing(velocity);
        this.spiritLevel = spiritLevel;
        this.waveLevel = waveLevel;
        if (waveLevel > 0) launchHeading = Vec3.directionFromRotation(0, owner.getYRot());
        this.impaling = impaling;
        this.channeling = channeling;
        expires = level.getGameTime() + TridentParameters.SPIRIT_LIFETIME;
    }

    @Nullable
    public UUID batchId() {
        return batchId;
    }

    public int spawnOwnerId() {
        return spawnOwnerId;
    }

    public int spawnAge() {
        return spawnAge;
    }

    public boolean impacting() {
        return entityData.get(IMPACT);
    }

    public float impactAge(float partial) {
        return Math.max(0, tickCount - clientImpactTick + partial);
    }

    public Vec3 facing() {
        return Vec3.directionFromRotation(getXRot(), getYRot());
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(IMPACT, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> field) {
        super.onSyncedDataUpdated(field);
        if (IMPACT.equals(field) && level().isClientSide && impacting()) clientImpactTick = tickCount;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) return;
        if (batchId == null || server.getGameTime() >= expires
                || impacting() && server.getGameTime() - impactStarted >= TridentParameters.SPIRIT_IMPACT) {
            discard();
            return;
        }
        if (impacting()) return;

        Vec3 start = position();
        Vec3 velocity = getDeltaMovement();
        Vec3 end = start.add(velocity);
        if (velocity.lengthSqr() < 1.0E-8 || !TridentGeometry.loaded(server, start, end)) {
            discard();
            return;
        }
        setFacing(velocity);
        var block = TridentGeometry.clip(server, start, end, this);
        Vec3 stop = block.getLocation();
        var entity = TridentGeometry.firstEntity(server, this, start, stop, this::canHitEntity);
        if (entity != null && !ForgeEventFactory.onProjectileImpact(this, entity)) {
            impactEntity(server, entity, entity.getLocation(), velocity);
        } else if (block.getType() == HitResult.Type.BLOCK) {
            Vec3 outside = TridentGeometry.outside(block);
            if (!ForgeEventFactory.onProjectileImpact(this, block)) impactBlock(server, block, outside, velocity);
            else dissipate(server, outside);
        } else {
            setPos(end);
            setDeltaMovement(SpiritBallistics.advanceVelocity(velocity));
        }
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return super.canHitEntity(entity) && TridentGeometry.canAffect(getOwner(), ownerId, entity);
    }

    private void impactEntity(ServerLevel level, EntityHitResult hit, Vec3 point, Vec3 incoming) {
        var target = hit.getEntity();
        var owner = getOwner();
        float damage = TridentParameters.SPIRIT_DAMAGE;
        if (target instanceof LivingEntity living && impaling > 0) {
            damage += Enchantments.IMPALING.getDamageBonus(impaling, living.getMobType()) * TridentParameters.IMPALING_MULTIPLIER;
        }
        target.hurt(TridentDamage.source(level, TridentDamage.SPIRIT, this, owner), damage);
        ghostLightning(level, target.blockPosition(), target.blockPosition());
        if (waveLevel > 0) Wavefront.spawn(level, point, point.y, incoming, launchHeading, ownerId, target, batchId, waveLevel, true);
        dissipate(level, point);
    }

    private void impactBlock(ServerLevel level, BlockHitResult block, Vec3 point, Vec3 incoming) {
        BlockPos pos = block.getBlockPos();
        if (level.getBlockState(pos).is(Blocks.LIGHTNING_ROD)) ghostLightning(level, pos, pos.above());
        if (waveLevel > 0) Wavefront.spawn(level, point, block.getLocation().y, incoming, launchHeading, ownerId, null, batchId, waveLevel, true);
        dissipate(level, point);
    }

    private void ghostLightning(ServerLevel level, BlockPos skyTest, BlockPos position) {
        if (channeling && TridentAttacks.canChannelInWeather(level) && level.canSeeSky(skyTest)
                && random.nextFloat() < TridentParameters.LIGHTNING_CHANCE) {
            var batches = TridentBatches.get(level);
            if (!batches.lightningAvailable(batchId)) return;
            var bolt = EntityType.LIGHTNING_BOLT.create(level);
            if (bolt == null) return;
            bolt.moveTo(Vec3.atBottomCenterOf(position));
            if (getOwner() instanceof ServerPlayer owner) bolt.setCause(owner);
            if (level.addFreshEntity(bolt)) {
                batches.recordLightning(batchId);
                level.playSound(null, position, SoundEvents.TRIDENT_THUNDER, SoundSource.WEATHER, 3, 1);
            }
        }
    }

    void dissipate(ServerLevel level, Vec3 point) {
        setPos(point);
        setDeltaMovement(Vec3.ZERO);
        hasImpulse = true;
        entityData.set(IMPACT, true);
        impactStarted = level.getGameTime();
        if (TridentBatches.get(level).playGhostSound(batchId, level.getGameTime(), false)) {
            level.playSound(null, point.x, point.y, point.z, ModSoundEvents.SPIRIT_DISSOLVE.get(), SoundSource.PLAYERS, 0.55F, 1);
        }
    }

    private void setFacing(Vec3 direction) {
        setYRot((float) (Mth.atan2(-direction.x, direction.z) * Mth.RAD_TO_DEG));
        setXRot((float) (-Mth.atan2(direction.y, direction.horizontalDistance()) * Mth.RAD_TO_DEG));
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void writeSpawnData(FriendlyByteBuf buffer) {
        var owner = getOwner();
        buffer.writeVarInt(owner == null ? 0 : owner.getId());
        buffer.writeVarInt((int) (TridentParameters.SPIRIT_LIFETIME + level().getGameTime() - expires));
        buffer.writeBoolean(impacting());
        buffer.writeVarInt(impacting() ? (int) (level().getGameTime() - impactStarted) : 0);
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buffer) {
        spawnOwnerId = buffer.readVarInt();
        spawnAge = buffer.readVarInt();
        setOwner(level().getEntity(spawnOwnerId));
        entityData.set(IMPACT, buffer.readBoolean());
        clientImpactTick = tickCount - buffer.readVarInt();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (ownerId != null) tag.putUUID("Owner", ownerId);
        if (batchId != null) tag.putUUID("Batch", batchId);
        tag.putInt("Spirit", spiritLevel);
        tag.putInt("Wave", waveLevel);
        if (launchHeading != null) {
            tag.putDouble("LaunchHeadingX", launchHeading.x);
            tag.putDouble("LaunchHeadingZ", launchHeading.z);
        }
        tag.putInt("Impaling", impaling);
        tag.putBoolean("Channeling", channeling);
        tag.putBoolean("Impact", impacting());
        tag.putLong("ImpactStarted", impactStarted);
        tag.putLong("Expires", expires);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ownerId = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        batchId = tag.hasUUID("Batch") ? tag.getUUID("Batch") : null;
        spiritLevel = tag.getInt("Spirit");
        waveLevel = tag.getInt("Wave");
        launchHeading = tag.contains("LaunchHeadingX")
                ? new Vec3(tag.getDouble("LaunchHeadingX"), 0, tag.getDouble("LaunchHeadingZ")) : null;
        impaling = tag.getInt("Impaling");
        channeling = tag.getBoolean("Channeling");
        entityData.set(IMPACT, tag.getBoolean("Impact"));
        impactStarted = tag.getLong("ImpactStarted");
        expires = tag.getLong("Expires");
    }
}
