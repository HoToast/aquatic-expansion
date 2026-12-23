package aquaticexpansion.mako;

import aquaticexpansion.mako.MakoModule.Arm.Context;
import aquaticexpansion.registry.ModEntityTypes;
import java.util.*;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.ProjectileImpactEvent.ImpactResult;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

/** Ballistic steel round. No pickup item, enchantments, drag, embedded state or explosion. */
public final class SteelHarpoon extends Projectile {
    static final double LIMIT = 128, SPEED = 3, GRAVITY = .015, SPREAD = .5;
    static final float VOLUME = .35F, PITCH = 1.3F;
    private final Set<UUID> pierced = new LinkedHashSet<>();
    private UUID hull;
    private double distance;

    public SteelHarpoon(EntityType<? extends SteelHarpoon> type, Level level) { super(type, level); }

    static boolean fire(Context c) {
        var m = c.chassis();
        var level = c.pilot().serverLevel();
        var bay = m.bay();
        int slot = bay.findAmmo(MakoBay::isAmmo);
        if (slot < 0 || bay.fuel() == 0) return false;
        var shot = prepare(c, ArmAim.trace(c, LIMIT, true, false));
        if (shot == null || !level.addFreshEntity(shot)) return false;
        // The spawn event can veto the shot or change the inventory. Recheck before committing.
        if (shot.isRemoved() || m.pilot() != c.pilot() || bay.arm(c.side()) != c.component() || bay.fuel() < 1
                || bay.consumeAmmo(m, slot, bay.getItem(slot), 1).isEmpty()) {
            shot.discard();
            return false;
        }
        bay.spend(m);
        ArmCombat.sound(c, SoundEvents.GENERIC_EXPLODE, VOLUME, PITCH);
        return true;
    }

    static SteelHarpoon prepare(Context c, ArmAim aim) {
        if (!aim.unobstructed()) return null;
        Vec3 direction = aim.hit().getLocation().subtract(aim.origin()).normalize();
        if (direction.dot(aim.axis()) <= 0) return null;
        var level = c.pilot().serverLevel();
        var shot = new SteelHarpoon(ModEntityTypes.STEEL_HARPOON.get(), level);
        shot.setOwner(c.pilot());
        shot.hull = c.chassis().getUUID();
        shot.setPos(aim.origin());
        double azimuth = level.random.nextDouble() * Math.PI * 2;
        double angle = Math.toRadians(level.random.nextDouble() * SPREAD);
        Vec3 tangent = direction.cross(Math.abs(direction.y) < .9 ? new Vec3(0,1,0) : new Vec3(1,0,0)).normalize();
        Vec3 radial = tangent.scale(Math.cos(azimuth)).add(direction.cross(tangent).scale(Math.sin(azimuth)));
        shot.setDeltaMovement(direction.scale(Math.cos(angle)).add(radial.scale(Math.sin(angle))).scale(SPEED));
        shot.updateRotation();
        return shot;
    }

    @Override protected void defineSynchedData() {}

    @Override public void tick() {
        super.tick();
        if (isRemoved()) return;
        Vec3 velocity = getDeltaMovement();
        double step = Math.min(velocity.length(), LIMIT - distance);
        if (!(step > 1e-7) || !Double.isFinite(step)) { discard(); return; }
        Vec3 from = position(), end = from.add(velocity.normalize().scale(step));
        if (!level().isClientSide) {
            if (!(getOwner() instanceof ServerPlayer pilot) || !level().hasChunkAt(BlockPos.containing(end))) {
                discard();
                return;
            }
            var block = level().clip(new ClipContext(from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            var hits = new ArrayList<EntityHitResult>();
            Vec3 stop = block.getLocation();
            for (var e : level().getEntitiesOfClass(LivingEntity.class, new AABB(from, stop).inflate(.1))) {
                if (!e.isPickable() || e.getUUID().equals(hull) || pierced.contains(e.getUUID())
                        || !ArmCombat.eligible(pilot, e)) continue;
                var box = e.getBoundingBox();
                Vec3 at = box.contains(from) ? from : box.clip(from, stop).orElse(null);
                if (at != null) hits.add(new EntityHitResult(e, at));
            }
            hits.sort(Comparator.comparingDouble(h -> from.distanceToSqr(h.getLocation())));
            for (var h : hits) {
                var target = (LivingEntity)h.getEntity();
                var decision = ForgeEventFactory.onProjectileImpactResultNullable(this, h);
                if (decision == null || decision == ImpactResult.SKIP_ENTITY) continue;
                if (decision == ImpactResult.STOP_AT_CURRENT_NO_DAMAGE) { discard(); return; }
                boolean terminate = decision != ImpactResult.DEFAULT;
                if (!pierced.add(target.getUUID())) continue;
                ArmCombat.hit(pilot, this, target, ArmCombat.STEEL, 12, 0);
                impact(h);
                if (pierced.size() >= 3 || terminate || isRemoved()) { discard(); return; }
            }
            if (block.getType() == HitResult.Type.BLOCK) {
                setPos(stop);
                if (ForgeEventFactory.onProjectileImpactResultNullable(this, block) == ImpactResult.DEFAULT) {
                    var state = level().getBlockState(block.getBlockPos());
                    onHitBlock(block);
                    impact(block);
                    if (state == level().getBlockState(block.getBlockPos())) {
                        DriveInput.impact(this, new HarpoonImpact(block.getBlockPos(), block.getDirection(), stop));
                    }
                }
                discard();
                return;
            }
        }
        setPos(end);
        updateRotation();
        setDeltaMovement(velocity.add(0, -GRAVITY, 0));
        distance += step;
        if (distance >= LIMIT) discard();
    }

    private void impact(HitResult hit) {
        Vec3 point = hit.getLocation();
        level().playSound(null, point.x, point.y, point.z, SoundEvents.ARROW_HIT, SoundSource.PLAYERS, .5F, .85F);
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (hull != null) tag.putUUID("Hull", hull);
        tag.putDouble("Travel", distance);
        int i = 0;
        for (UUID id : pierced) tag.putUUID("Hit" + i++, id);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        hull = tag.hasUUID("Hull") ? tag.getUUID("Hull") : null;
        distance = Math.max(0, tag.getDouble("Travel"));
        pierced.clear();
        for (int i = 0; i < 3; i++) if (tag.hasUUID("Hit" + i)) pierced.add(tag.getUUID("Hit" + i));
    }
}
