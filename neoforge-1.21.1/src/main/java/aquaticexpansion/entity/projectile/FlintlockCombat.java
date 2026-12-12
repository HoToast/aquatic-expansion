package aquaticexpansion.entity.projectile;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.effect.Paralysis;
import aquaticexpansion.entity.monster.DrownedCaptain;
import aquaticexpansion.item.FlintlockItem;
import aquaticexpansion.item.FlintlockType;
import aquaticexpansion.network.FlintlockNetwork;
import aquaticexpansion.registry.ModSoundEvents;
import aquaticexpansion.registry.ModEntityTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;




@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class FlintlockCombat {
    // Vanilla 1.20.1 CrossbowItem uses 3.15 for arrows. AbstractArrow subtracts 0.05 per tick.
    public static final float PELLET_SPEED = 2.0F * 3.15F;
    public static final double PELLET_GRAVITY = 0.5 * 0.05;
    static final ResourceKey<DamageType> PHYSICAL = damageKey("grapeshot");
    private static final ResourceKey<DamageType> DROWNING = damageKey("barnacle_drowning");
    private static final String HIT_BATCHES = "aquatic_expansion:flintlock_hits";
    private static final String CAPTAIN_READY_TICK = "aquatic_expansion:barnacle_ready_tick";
    private static final ThreadLocal<Entity> SUPPRESS_KNOCKBACK = new ThreadLocal<>();

    public enum DrowningMode {
        NONE,
        PER_PELLET,
        ONCE_PER_TARGET
    }

    private FlintlockCombat() {
    }

    private static ResourceKey<DamageType> damageKey(String path) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path));
    }

    public static boolean fire(ServerLevel level, LivingEntity shooter, InteractionHand hand, Vec3 muzzle, Vec3 aim,
                               FlintlockType type, float damage, int pelletCount, DrowningMode drowning, UUID batch) {
        return fire(level, shooter, hand, muzzle, aim, type, damage, pelletCount, drowning, batch, null);
    }

    private static boolean fire(ServerLevel level, LivingEntity shooter, InteractionHand hand, Vec3 muzzle, Vec3 aim,
                                FlintlockType type, float damage, int pelletCount, DrowningMode drowning, UUID batch,
                                @Nullable CaptainVolley volley) {
        Vec3 forward = aim.normalize();
        if (forward.lengthSqr() == 0.0 || !shooter.isAlive() || shooter.level() != level || Paralysis.isActive(shooter)
                || pelletCount <= 0 || !Float.isFinite(damage) || damage <= 0.0F) {
            return false;
        }
        Vec3 reference = Math.abs(forward.y) < 0.999 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 across = reference.cross(forward).normalize();
        Vec3 up = forward.cross(across);
        boolean fired = false;
        for (int pellet = 0; pellet < pelletCount; pellet++) {
            Vec3 direction = type.rifle() ? forward : spread(shooter.getRandom(), forward, across, up, type.spreadCosine());
            var entityType = switch (type) {
                case BARNACLE -> ModEntityTypes.BARNACLE_SHOT.get();
                case PISTOL, BLUNDERBUSS -> ModEntityTypes.GRAPESHOT_PROJECTILE.get();
                case RIFLE, SCOPED_RIFLE, BAYONET_RIFLE -> ModEntityTypes.SLUG_PROJECTILE.get();
            };
            var projectile = new FlintlockPellet(entityType, level, shooter, muzzle,
                    direction.scale(type.rifle() ? 2.0 * PELLET_SPEED : PELLET_SPEED), damage, drowning, batch);
            if (type.rifle() && shooter instanceof ServerPlayer) {
                projectile.recordRifleShot(type, muzzle,
                        type == FlintlockType.SCOPED_RIFLE && FlintlockItem.isAiming(shooter));
            }
            if (level.addFreshEntity(projectile)) {
                fired = true;
                if (volley != null && !projectile.isRemoved()) {
                    projectile.trackCaptainVolley(volley);
                }
            }
        }
        if (!fired) {
            return false;
        }
        var sound = switch (type) {
            case PISTOL -> ModSoundEvents.FLINTLOCK_FIRE;
            case RIFLE, SCOPED_RIFLE, BAYONET_RIFLE -> ModSoundEvents.FLINTLOCK_RIFLE_FIRE;
            case BLUNDERBUSS -> ModSoundEvents.BLUNDERBUSS_FIRE;
            case BARNACLE -> ModSoundEvents.BARNACLE_FIRE;
        };
        level.playSound(null, muzzle.x, muzzle.y, muzzle.z, sound.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        FlintlockNetwork.broadcastShot(shooter, hand, type, muzzle, forward);
        return true;
    }

    private static Vec3 spread(RandomSource random, Vec3 forward, Vec3 across, Vec3 up, double limit) {
        double cosine = 1.0 - (1.0 - limit) * random.nextDouble();
        double azimuth = 2.0 * Math.PI * random.nextDouble();
        double radial = Math.sqrt(1.0 - cosine * cosine);
        return forward.scale(cosine)
                .add(across.scale(radial * Math.cos(azimuth)))
                .add(up.scale(radial * Math.sin(azimuth)));
    }

    public static boolean fireCaptain(LivingEntity captain, InteractionHand hand, Vec3 muzzle, Vec3 aim) {
        if (!(captain.level() instanceof ServerLevel level) || captainRegenerationRemaining(captain) > 0) {
            return false;
        }
        float physical = switch (level.getDifficulty()) {
            case EASY -> 2.0F;
            case HARD -> 4.0F;
            default -> 3.0F;
        };
        if (!fire(level, captain, hand, muzzle, aim, FlintlockType.BARNACLE, physical,
                FlintlockType.BARNACLE.pellets(), DrowningMode.ONCE_PER_TARGET, UUID.randomUUID(),
                captain instanceof DrownedCaptain ? new CaptainVolley() : null)) {
            return false;
        }
        captain.getPersistentData().putLong(CAPTAIN_READY_TICK, level.getGameTime() + FlintlockItem.REGENERATION_TICKS);
        return true;
    }

    public static int captainRegenerationRemaining(LivingEntity entity) {
        long remaining = entity.getPersistentData().getLong(CAPTAIN_READY_TICK) - entity.level().getGameTime();
        return (int) Math.max(0L, Math.min(remaining, FlintlockItem.REGENERATION_TICKS));
    }

    static boolean hit(FlintlockPellet pellet, Entity target, float physical, DrowningMode drowning, UUID batch) {
        CompoundTag persistent = target.getPersistentData();
        CompoundTag batches = persistent.getCompound(HIT_BATCHES);
        String shot = batch.toString();
        boolean subsequent = batches.contains(shot, Tag.TAG_LONG);
        if (!hurt(pellet, target, PHYSICAL, physical, subsequent)) {
            return false; // Includes full shield blocks and damage immunity.
        }
        if (!subsequent) {
            if (batches.size() >= 64) {
                batches.getAllKeys().stream().min(Comparator.comparingLong(batches::getLong)).ifPresent(batches::remove);
            }
            batches.putLong(shot, pellet.level().getGameTime() << 1);
            persistent.put(HIT_BATCHES, batches);
        }
        long stamp = batches.getLong(shot);
        if (target instanceof LivingEntity living && living.isAlive() && !living.hasEffect(MobEffects.WATER_BREATHING)
                && (drowning == DrowningMode.PER_PELLET || drowning == DrowningMode.ONCE_PER_TARGET && (stamp & 1L) == 0)) {
            if (drowning == DrowningMode.ONCE_PER_TARGET) {
                batches.putLong(shot, stamp | 1L);
            }
            hurt(pellet, target, DROWNING, 2.0F, true);
        }
        return true;
    }

    private static boolean hurt(FlintlockPellet pellet, Entity target, ResourceKey<DamageType> key,
                                float amount, boolean suppressKnockback) {
        DamageSource source = damageSource(pellet, key);
        if (!suppressKnockback) {
            return target.hurt(source, amount);
        }
        Entity previous = SUPPRESS_KNOCKBACK.get();
        SUPPRESS_KNOCKBACK.set(target);
        try {
            return target.hurt(source, amount);
        } finally {
            if (previous == null) {
                SUPPRESS_KNOCKBACK.remove();
            } else {
                SUPPRESS_KNOCKBACK.set(previous);
            }
        }
    }

    static boolean shieldFacesPellet(FlintlockPellet pellet, Entity target) {
        return target instanceof LivingEntity living && living.isDamageSourceBlocked(damageSource(pellet, PHYSICAL));
    }

    private static DamageSource damageSource(FlintlockPellet pellet, ResourceKey<DamageType> key) {
        var holder = pellet.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(key);
        return new DamageSource(holder, pellet, pellet.getOwner());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void trackCaptainShieldBlocks(LivingShieldBlockEvent event) {
        var source = event.getDamageSource();
        if (event.getEntity() instanceof Player player && !player.level().isClientSide
                && source.is(PHYSICAL) && source.getDirectEntity() instanceof FlintlockPellet pellet) {
            pellet.recordShieldBlock(player, event);
        }
    }

    static final class CaptainVolley {
        private final ArrayList<ShieldBlock> blocks = new ArrayList<>();
        private int remainingPellets;

        void addPellet() {
            remainingPellets++;
        }

        void recordBlock(Player player, LivingShieldBlockEvent event) {
            blocks.add(new ShieldBlock(player, player.getUseItem().getItem(), event));
        }

        void resolvePellet() {
            // Let every pellet in the volley resolve against the original vanilla shield state.
            if (--remainingPellets != 0) {
                return;
            }
            for (var block : blocks) {
                var player = block.player();
                if (player.isAlive() && !block.event().isCanceled() && block.event().getBlocked()
                        && block.event().getDamageContainer().getBlockedDamage() > 0.0F) {
                    if (player.isUsingItem() && player.getUseItem().is(block.shield())) {
                        player.disableShield();
                    } else {
                        // The shield may have been lowered or switched since the impact.
                        player.getCooldowns().addCooldown(block.shield(), 100);
                        player.level().broadcastEntityEvent(player, (byte) 30);
                    }
                    break;
                }
            }
        }

        private record ShieldBlock(Player player, Item shield, LivingShieldBlockEvent event) {
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void suppressRepeatKnockback(LivingKnockBackEvent event) {
        if (event.getEntity() == SUPPRESS_KNOCKBACK.get()) {
            event.setCanceled(true);
        }
    }
}
