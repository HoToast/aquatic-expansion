package aquaticexpansion.entity.projectile;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.living.LootingLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class CoralBubbleProjectile extends Projectile implements IEntityAdditionalSpawnData {
    public static final String ID = "coral_bubble_column";
    public static final double RADIUS = 1.25;
    public static final int FLIGHT_TICKS = 40;
    public static final ResourceKey<DamageType> DAMAGE_TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, ID));
    private static final float DAMAGE = 10.0F;
    private final Set<UUID> hitTargets = new HashSet<>();
    private int flightTicks;
    private InteractionHand hand = InteractionHand.MAIN_HAND;

    public CoralBubbleProjectile(EntityType<? extends CoralBubbleProjectile> type, Level level) {
        super(type, level);
    }

    public CoralBubbleProjectile(Level level, Player owner, InteractionHand hand) {
        this(ModEntityTypes.CORAL_BUBBLE_COLUMN.get(), level);
        setOwner(owner);
        setPos(owner.getEyePosition());
        setDeltaMovement(owner.getLookAngle().normalize());
        this.hand = hand;
    }

    public InteractionHand releaseHand() {
        return hand;
    }

    public int flightTicks() {
        return flightTicks;
    }

    @Override
    protected void defineSynchedData() {}

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distanceSquared) {
        // The tiny tracking box would otherwise hide the column long before its final tick.
        double visibleRange = (FLIGHT_TICKS + RADIUS) * getViewScale();
        return distanceSquared < visibleRange * visibleRange;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            flightTicks++;
            return;
        }
        Vec3 start = position();
        Vec3 step = getDeltaMovement().normalize();
        if (flightTicks >= FLIGHT_TICKS || step.lengthSqr() == 0 || !CoralWater.isWet(level(), start)) {
            discard();
            return;
        }

        Vec3 intended = start.add(step);
        var block = level().clip(new ClipContext(start, intended, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        Vec3 stop = block.getType() == HitResult.Type.BLOCK ? block.getLocation() : intended;
        double wet = CoralWater.wetFraction(level(), start, stop);
        Vec3 end = start.lerp(stop, wet);
        hitAlong(start, end);
        setPos(end);
        if (++flightTicks >= FLIGHT_TICKS || block.getType() == HitResult.Type.BLOCK || wet < 1 || !CoralWater.isWet(level(), end)) {
            discard();
        }
    }

    private void hitAlong(Vec3 start, Vec3 end) {
        var contacts = level().getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(RADIUS),
                        target -> canHitEntity(target) && !(target instanceof ArmorStand) && !hitTargets.contains(target.getUUID()))
                .stream().map(target -> findContact(target, start, end)).filter(contact -> contact != null)
                .sorted(Comparator.comparingDouble(Contact::fraction)).toList();
        var owner = getOwner();
        var damageType = level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE_TYPE);
        var source = new DamageSource(damageType, this, owner);
        for (var contact : contacts) {
            if (hitTargets.add(contact.target().getUUID())
                    && !ForgeEventFactory.onProjectileImpact(this, new EntityHitResult(contact.target(), contact.point()))) {
                contact.target().hurt(source, DAMAGE);
            }
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        var owner = getOwner();
        if (target == owner || !super.canHitEntity(target)) return false;
        if (owner instanceof Player attacker && target instanceof Player defender) return attacker.canHarmPlayer(defender);
        return owner == null || !owner.isAlliedTo(target) || !(owner.getTeam() instanceof PlayerTeam team)
                || team.isAllowFriendlyFire();
    }

    @Nullable
    private Contact findContact(LivingEntity target, Vec3 start, Vec3 end) {
        AABB box = target.getBoundingBox();
        // Distance squared from a point on the segment to the box is convex. Find the nearest
        // point, then the first contact with the swept sphere. Expanding the AABB alone hits corners.
        double lo = 0;
        double hi = 1;
        for (int i = 0; i < 24; i++) {
            double a = (2 * lo + hi) / 3;
            double b = (lo + 2 * hi) / 3;
            if (distanceSquared(box, start.lerp(end, a)) <= distanceSquared(box, start.lerp(end, b))) hi = b;
            else lo = a;
        }
        double nearest = (lo + hi) * 0.5;
        if (distanceSquared(box, end) < distanceSquared(box, start.lerp(end, nearest))) nearest = 1;
        if (distanceSquared(box, start.lerp(end, nearest)) > RADIUS * RADIUS) return null;
        lo = 0;
        hi = nearest;
        for (int i = 0; i < 20; i++) {
            double middle = (lo + hi) * 0.5;
            if (distanceSquared(box, start.lerp(end, middle)) <= RADIUS * RADIUS) hi = middle;
            else lo = middle;
        }
        // A partially wet target may have a dry leading edge and a wet contact farther along.
        for (double fraction : new double[]{hi, (hi + nearest) * 0.5, nearest, 1.0}) {
            Vec3 center = start.lerp(end, fraction);
            Vec3 point = closest(box, center);
            if (point.distanceToSqr(center) <= RADIUS * RADIUS && CoralWater.isWet(level(), point)
                    && CoralWater.wetFraction(level(), center, point) == 1
                    && level().clip(new ClipContext(center, point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this))
                        .getType() == HitResult.Type.MISS) {
                return new Contact(target, point, fraction);
            }
        }
        return null;
    }

    private static double distanceSquared(AABB box, Vec3 center) {
        return closest(box, center).distanceToSqr(center);
    }

    private static Vec3 closest(AABB box, Vec3 p) {
        return new Vec3(Mth.clamp(p.x, box.minX, box.maxX), Mth.clamp(p.y, box.minY, box.maxY),
                Mth.clamp(p.z, box.minZ, box.maxZ));
    }

    private record Contact(LivingEntity target, Vec3 point, double fraction) {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void ignoreWeaponLooting(LootingLevelEvent event) {
        if (event.getDamageSource() != null && event.getDamageSource().is(DAMAGE_TYPE)) event.setLootingLevel(0);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void writeSpawnData(FriendlyByteBuf buffer) {
        var owner = getOwner();
        buffer.writeVarInt(owner == null ? 0 : owner.getId()).writeEnum(hand).writeVarInt(flightTicks);
        var aim = getDeltaMovement();
        buffer.writeDouble(aim.x).writeDouble(aim.y).writeDouble(aim.z);
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buffer) {
        setOwner(level().getEntity(buffer.readVarInt()));
        hand = buffer.readEnum(InteractionHand.class);
        flightTicks = buffer.readVarInt();
        setDeltaMovement(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("FlightTicks", flightTicks);
        tag.putBoolean("OffHand", hand == InteractionHand.OFF_HAND);
        var hits = new ListTag();
        hitTargets.forEach(id -> hits.add(NbtUtils.createUUID(id)));
        tag.put("HitTargets", hits);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        flightTicks = Mth.clamp(tag.getInt("FlightTicks"), 0, FLIGHT_TICKS);
        hand = tag.getBoolean("OffHand") ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        hitTargets.clear();
        for (var hit : tag.getList("HitTargets", Tag.TAG_INT_ARRAY)) {
            hitTargets.add(NbtUtils.loadUUID(hit));
        }
    }
}
