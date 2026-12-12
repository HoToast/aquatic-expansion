package aquaticexpansion.entity.projectile;

import aquaticexpansion.advancement.OceanAdvancements;
import aquaticexpansion.entity.projectile.FlintlockCombat.DrowningMode;
import aquaticexpansion.item.FlintlockType;
import aquaticexpansion.registry.ModEntityTypes;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.ProjectileImpactEvent.ImpactResult;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.network.NetworkHooks;

public final class FlintlockPellet extends Projectile implements IEntityAdditionalSpawnData {
    public static final String GRAPESHOT_ID = "grapeshot_projectile";
    public static final String BARNACLE_ID = "barnacle_shot";
    public static final double MAX_DISTANCE = 64.0;
    private static final double SLUG_RANGE = 256.0;
    private static final double SLUG_WATER_SPEED_MULTIPLIER = 0.8;
    private static final float HEADSHOT_MULTIPLIER = 1.5F;
    // Match the vanilla arrow's water speed multiplier.
    private static final double GRAPESHOT_WATER_SPEED_MULTIPLIER = 0.6;
    private static final int EMBED_TICKS = 200;
    private static final int FADE_TICKS = 20;
    private static final EntityDataAccessor<CompoundTag> BLOCK_IMPACT =
            SynchedEntityData.defineId(FlintlockPellet.class, EntityDataSerializers.COMPOUND_TAG);
    private double traveled;
    private float physical;
    private DrowningMode drowning = DrowningMode.NONE;
    private UUID batch;
    private boolean slugEnteredWater;
    private final Set<UUID> pierced;
    @Nullable private FlintlockCombat.CaptainVolley captainVolley;
    @Nullable private RifleShot rifleShot;
    @Nullable private Vec3 damageContact;

    private record RifleShot(FlintlockType type, Vec3 origin, boolean scopeAimed) {}

    void recordRifleShot(FlintlockType type, Vec3 origin, boolean scopeAimed) {
        rifleShot = new RifleShot(type, origin, scopeAimed);
    }

    public void recordAdvancementKill(LivingEntity victim, DamageSource source) {
        if (rifleShot != null && damageContact != null && !rifleShot.scopeAimed()
                && source.is(FlintlockCombat.PHYSICAL) && victim instanceof Enemy
                && source.getEntity() instanceof ServerPlayer shooter
                && rifleShot.origin().distanceToSqr(damageContact) > 80.0 * 80.0) {
            OceanAdvancements.unscopedRifleKill(shooter);
        }
    }

    public FlintlockPellet(EntityType<? extends FlintlockPellet> type, Level level) {
        super(type, level);
        pierced = type == ModEntityTypes.SLUG_PROJECTILE.get() ? new HashSet<>() : null;
    }

    FlintlockPellet(EntityType<? extends FlintlockPellet> type, Level level, LivingEntity owner, Vec3 position, Vec3 velocity,
                   float physical, DrowningMode drowning, UUID batch) {
        this(type, level);
        setOwner(owner);
        setPos(position.x, position.y, position.z);
        setDeltaMovement(velocity);
        this.physical = physical;
        this.drowning = drowning;
        this.batch = batch;
    }

    void trackCaptainVolley(FlintlockCombat.CaptainVolley volley) {
        captainVolley = volley;
        volley.addPellet();
    }

    void recordShieldBlock(Player player, ShieldBlockEvent event) {
        if (captainVolley != null) {
            captainVolley.recordBlock(player, event);
        }
    }

    @Override
    public void onRemovedFromWorld() {
        super.onRemovedFromWorld();
        finishCaptainVolley();
    }

    private void finishCaptainVolley() {
        if (captainVolley != null) {
            var volley = captainVolley;
            captainVolley = null;
            volley.resolvePellet();
        }
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(BLOCK_IMPACT, new CompoundTag());
    }

    public boolean isEmbedded() {
        return !entityData.get(BLOCK_IMPACT).isEmpty();
    }

    public float opacity(float partialTick) {
        if (!isEmbedded()) {
            return 1.0F;
        }
        long age = level().getGameTime() - entityData.get(BLOCK_IMPACT).getLong("GameTime");
        return 1.0F - Mth.clamp((age - EMBED_TICKS + partialTick) / FADE_TICKS, 0.0F, 1.0F);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (BLOCK_IMPACT.equals(accessor) && isEmbedded()) {
            var impact = entityData.get(BLOCK_IMPACT);
            // Snap to the exact hit across clients, even if a client has predicted farther ahead.
            setPos(impact.getDouble("X"), impact.getDouble("Y"), impact.getDouble("Z"));
            setYRot(impact.getFloat("Yaw"));
            setXRot(impact.getFloat("Pitch"));
            setDeltaMovement(Vec3.ZERO);
            setOldPosAndRot();
        }
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps, boolean teleport) {
        if (!isEmbedded()) {
            super.lerpTo(x, y, z, yaw, pitch, steps, teleport);
        }
    }

    @Override
    public Vec3 getLightProbePosition(float partialTick) {
        if (isEmbedded()) {
            var face = Direction.from3DDataValue(entityData.get(BLOCK_IMPACT).getByte("Face"));
            return position().relative(face, 0.01);
        }
        return super.getLightProbePosition(partialTick);
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return entity != getOwner() && super.canHitEntity(entity)
                && (pierced == null || !pierced.contains(entity.getUUID()) && !pierced.contains(piercingTargetId(entity)))
                && (!(entity instanceof Player defender) || !(getOwner() instanceof Player attacker)
                || attacker.canHarmPlayer(defender));
    }

    @Override
    public void tick() {
        if (isRemoved()) {
            return;
        }
        super.tick();
        if (isEmbedded()) {
            if (!level().isClientSide && opacity(0.0F) <= 0.0F) {
                discard();
            }
            return;
        }
        Vec3 velocity = getDeltaMovement();
        double speed = velocity.length();
        boolean slug = pierced != null;
        double range = slug ? SLUG_RANGE : MAX_DISTANCE;
        if (!Double.isFinite(speed) || speed < 1.0E-8 || traveled >= range) {
            if (!level().isClientSide) {
                discard();
            }
            return;
        }
        Vec3 start = position();
        double remaining = range - traveled;
        Vec3 displacement = velocity.scale(Math.min(speed, remaining) / speed);
        if (getType() == ModEntityTypes.GRAPESHOT_PROJECTILE.get()) {
            Vec3 waterEntry = waterEntry(start, start.add(displacement));
            if (waterEntry != null) {
                double airDistance = start.distanceTo(waterEntry);
                double distance = airDistance + (speed - airDistance) * GRAPESHOT_WATER_SPEED_MULTIPLIER;
                displacement = velocity.scale(Math.min(distance, remaining) / speed);
                velocity = velocity.scale(GRAPESHOT_WATER_SPEED_MULTIPLIER);
            }
        }
        double gravity = FlintlockCombat.PELLET_GRAVITY;
        if (slug) {
            Vec3 water = waterEntry(start, start.add(displacement));
            if (water != null) {
                slugEnteredWater = true;
                velocity = velocity.scale(SLUG_WATER_SPEED_MULTIPLIER);
            } else if (!slugEnteredWater) {
                // Only the fraction of this tick past the straight-flight boundary contributes gravity.
                gravity *= Mth.clamp((traveled + displacement.length() - MAX_DISTANCE) / speed, 0.0, 1.0);
            }
        }
        Vec3 end = start.add(displacement);
        if (!level().isClientSide) {
            var block = level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            Vec3 searchEnd = block.getLocation();
            var sweep = getBoundingBox().expandTowards(searchEnd.subtract(start)).inflate(0.3);
            if (slug) {
                EntityHitResult hit;
                while ((hit = ProjectileUtil.getEntityHitResult(this, start, searchEnd, sweep, this::canHitEntity,
                        start.distanceToSqr(searchEnd))) != null) {
                    if (pierce(hit, searchEnd)) return;
                }
            } else {
                var entity = ProjectileUtil.getEntityHitResult(this, start, searchEnd, sweep, this::canHitEntity,
                        start.distanceToSqr(searchEnd));
                if (entity != null && impact(entity, searchEnd)) return;
            }
            if (block.getType() != HitResult.Type.MISS && impact(block, searchEnd)) {
                return;
            }
        }
        setPos(end.x, end.y, end.z);
        traveled += displacement.length();
        setDeltaMovement(velocity.subtract(0.0, gravity, 0.0));
        if (!level().isClientSide && traveled >= range - 1.0E-8) {
            discard();
        }
    }

    private static UUID piercingTargetId(Entity target) {
        return target instanceof EnderDragonPart part ? part.parentMob.getUUID() : target.getUUID();
    }

    private boolean pierce(EntityHitResult hit, Vec3 searchEnd) {
        Entity target = hit.getEntity();
        pierced.add(target.getUUID());
        var decision = ForgeEventFactory.onProjectileImpactResultNullable(this, hit);
        if (decision == null || decision == ImpactResult.SKIP_ENTITY) return false;
        boolean shieldFacesPellet = FlintlockCombat.shieldFacesPellet(this, target);
        boolean accepted = decision != ImpactResult.STOP_AT_CURRENT_NO_DAMAGE && damageEntity(hit, searchEnd);
        if (accepted) {
            if (target instanceof EnderDragonPart) pierced.add(piercingTargetId(target));
            physical -= 10.0F;
        }
        if (physical <= 0.0F || decision != ImpactResult.DEFAULT
                || !accepted && shieldFacesPellet) {
            setPos(hit.getLocation());
            discard();
            return true;
        }
        return false;
    }

    private Vec3 waterEntry(Vec3 start, Vec3 end) {
        if (isInWater()) {
            return start;
        }
        // A fast pellet can cross an entire water block between position updates.
        var hit = BlockGetter.traverseBlocks(start, end, level(), (level, pos) -> {
            var fluid = level.getFluidState(pos);
            return fluid.is(FluidTags.WATER) ? fluid.getShape(level, pos).clip(start, end, pos) : null;
        }, level -> null);
        return hit == null ? null : hit.getLocation();
    }

    private boolean impact(HitResult hit, Vec3 searchEnd) {
        var decision = ForgeEventFactory.onProjectileImpactResultNullable(this, hit);
        if (decision == null || decision == ImpactResult.SKIP_ENTITY
                && hit.getType() == HitResult.Type.ENTITY) {
            return false;
        }
        // Shield facing uses the direction back to the projectile, so resolve damage before moving to contact.
        if (decision != ImpactResult.STOP_AT_CURRENT_NO_DAMAGE) {
            if (hit instanceof EntityHitResult entity) {
                damageEntity(entity, searchEnd);
            }
            onHit(hit);
        }
        var contact = hit.getLocation();
        if (hit instanceof BlockHitResult block) {
            var velocity = getDeltaMovement();
            var impact = new CompoundTag();
            // The model's center sits on the actual collision surface, including panes and slabs.
            impact.putDouble("X", contact.x);
            impact.putDouble("Y", contact.y);
            impact.putDouble("Z", contact.z);
            impact.putFloat("Yaw", (float) Math.toDegrees(Math.atan2(velocity.x, velocity.z)));
            impact.putFloat("Pitch", (float) Math.toDegrees(Math.atan2(velocity.y, velocity.horizontalDistance())));
            impact.putByte("Face", (byte) block.getDirection().get3DDataValue());
            impact.putLong("GameTime", level().getGameTime());
            entityData.set(BLOCK_IMPACT, impact);
            finishCaptainVolley();
        } else {
            setPos(contact.x, contact.y, contact.z);
        }
        if (hit.getType() == HitResult.Type.ENTITY) {
            discard();
        }
        return true;
    }

    private boolean damageEntity(EntityHitResult hit, Vec3 searchEnd) {
        if (physical <= 0.0F || batch == null) {
            return false;
        }
        Entity target = hit.getEntity();
        boolean headshot = getType() != ModEntityTypes.BARNACLE_SHOT.get()
                && FlintlockHeadshots.hitsHead(target, position(), searchEnd);
        float damage = headshot ? physical * HEADSHOT_MULTIPLIER : physical;
        damageContact = hit.getLocation();
        try {
            return FlintlockCombat.hit(this, target, damage, drowning, batch);
        } finally {
            damageContact = null;
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putDouble("Traveled", traveled);
        tag.putFloat("Physical", physical);
        tag.putString("DrowningMode", drowning.name());
        if (pierced != null) {
            tag.putBoolean("SlugEnteredWater", slugEnteredWater);
            // Entity#load zeros Motion components above 10. Slugs can be faster than that.
            Vec3 velocity = getDeltaMovement();
            var motion = new ListTag();
            motion.add(DoubleTag.valueOf(velocity.x));
            motion.add(DoubleTag.valueOf(velocity.y));
            motion.add(DoubleTag.valueOf(velocity.z));
            tag.put("SlugMotion", motion);
            var victims = new ListTag();
            pierced.forEach(id -> victims.add(NbtUtils.createUUID(id)));
            tag.put("Pierced", victims);
        }
        if (batch != null) {
            tag.putUUID("Batch", batch);
        }
        if (rifleShot != null) {
            var shot = new CompoundTag();
            shot.putString("Type", rifleShot.type().id());
            shot.putDouble("X", rifleShot.origin().x);
            shot.putDouble("Y", rifleShot.origin().y);
            shot.putDouble("Z", rifleShot.origin().z);
            shot.putBoolean("ScopeAimed", rifleShot.scopeAimed());
            tag.put("AdvancementShot", shot);
        }
        if (isEmbedded()) {
            tag.put("BlockImpact", entityData.get(BLOCK_IMPACT).copy());
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        traveled = Math.max(0.0, tag.getDouble("Traveled"));
        physical = tag.getFloat("Physical");
        if (pierced != null) {
            slugEnteredWater = tag.getBoolean("SlugEnteredWater");
            var motion = tag.getList("SlugMotion", Tag.TAG_DOUBLE);
            if (motion.size() == 3) setDeltaMovement(motion.getDouble(0), motion.getDouble(1), motion.getDouble(2));
            pierced.clear();
            tag.getList("Pierced", Tag.TAG_INT_ARRAY).forEach(id -> pierced.add(NbtUtils.loadUUID(id)));
        }
        drowning = switch (tag.getString("DrowningMode")) {
            case "PER_PELLET" -> DrowningMode.PER_PELLET;
            case "ONCE_PER_TARGET" -> DrowningMode.ONCE_PER_TARGET;
            default -> DrowningMode.NONE;
        };
        batch = tag.hasUUID("Batch") ? tag.getUUID("Batch") : null;
        rifleShot = null;
        if (tag.contains("AdvancementShot", Tag.TAG_COMPOUND)) {
            var shot = tag.getCompound("AdvancementShot");
            for (FlintlockType type : FlintlockType.values()) {
                if (type.rifle() && type.id().equals(shot.getString("Type"))) {
                    recordRifleShot(type, new Vec3(shot.getDouble("X"), shot.getDouble("Y"), shot.getDouble("Z")),
                            shot.getBoolean("ScopeAimed"));
                    break;
                }
            }
        }
        if (tag.contains("BlockImpact", Tag.TAG_COMPOUND)) {
            entityData.set(BLOCK_IMPACT, tag.getCompound("BlockImpact").copy());
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void writeSpawnData(FriendlyByteBuf buffer) {
        // Vanilla spawn packets clamp each velocity component to 3.9.
        Vec3 velocity = getDeltaMovement();
        buffer.writeDouble(velocity.x).writeDouble(velocity.y).writeDouble(velocity.z).writeDouble(traveled);
        if (pierced != null) buffer.writeBoolean(slugEnteredWater);
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buffer) {
        setDeltaMovement(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
        traveled = buffer.readDouble();
        if (pierced != null) slugEnteredWater = buffer.readBoolean();
    }
}
