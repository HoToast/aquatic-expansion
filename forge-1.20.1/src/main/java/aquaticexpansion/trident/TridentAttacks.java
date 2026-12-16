package aquaticexpansion.trident;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.mixin.TridentProjectileOwnerAccess;
import aquaticexpansion.registry.ModEnchantments;
import aquaticexpansion.registry.ModSoundEvents;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class TridentAttacks {
    private TridentAttacks() {}

    public static int spiritLevel(ItemStack stack) {
        return ModEnchantments.supportsTridentEnchantments(stack)
                ? Mth.clamp(stack.getEnchantmentLevel(ModEnchantments.SPIRIT_CONJURATION.get()), 0, 3) : 0;
    }

    public static int waveLevel(ItemStack stack) {
        return ModEnchantments.supportsTridentEnchantments(stack)
                ? Mth.clamp(stack.getEnchantmentLevel(ModEnchantments.WAVEBREAKER.get()), 0, 2) : 0;
    }

    public static boolean canChannelInWeather(Level level) {
        return level.isThundering() || level.isRaining();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void startedCharging(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof Player player && player.level() instanceof ServerLevel level
                && spiritLevel(event.getItem()) > 0) {
            level.playSound(null, player, ModSoundEvents.SPIRIT_SUMMON.get(), SoundSource.PLAYERS, 0.75F, 1);
        }
    }

    public static void onNativeThrow(ServerLevel level, Player owner, ThrownTrident trident) {
        var access = (VanillaTridentAccess) trident;
        var stack = access.aquaticExpansion$stack();
        int wave = waveLevel(stack);
        if (wave > 0) access.aquaticExpansion$launchHeading(Vec3.directionFromRotation(0, owner.getYRot()));
        int spirit = spiritLevel(stack);
        if (spirit == 0) return;
        UUID batch = UUID.randomUUID();
        if (wave > 0) {
            access.aquaticExpansion$batch(batch);
            TridentBatches.get(level).retain(batch, trident.getUUID(), level.getGameTime());
        }
        Vec3 motion = trident.getDeltaMovement();
        launch(level, owner, trident, stack, batch, spirit, wave, trident.position(), motion);
    }

    public static void onRiptide(Player player, ItemStack stack) {
        if (!(player.level() instanceof ServerLevel level) || !ModEnchantments.supportsTridentEnchantments(stack)
                || EnchantmentHelper.getRiptide(stack) <= 0) return;
        int wave = waveLevel(stack);
        int spirit = spiritLevel(stack);
        RiptideWave.end(player);
        if (wave == 0 && spirit == 0) return;
        UUID batch = UUID.randomUUID();
        Vec3 aim = player.getLookAngle();
        if (wave > 0) RiptideWave.begin(level, player, batch, aim, wave);
        if (spirit > 0) {
            launch(level, player, player, stack, batch, spirit, wave, player.getEyePosition(), aim.scale(TridentItem.SHOOT_POWER));
        }
    }

    private static void launch(ServerLevel level, Player owner, Entity context, ItemStack stack, UUID batch,
                               int spirit, int wave, Vec3 origin, Vec3 movement) {
        Vec3 aim = owner.getLookAngle();
        Vec3 shoulder = TridentGeometry.shoulder(owner, 1);
        double speed = movement.length();
        if (speed < 1.0E-6) return;
        var convergence = SpiritBallistics.forecast(level, owner, context, origin, movement);
        var batches = TridentBatches.get(level);
        int impaling = Mth.clamp(EnchantmentHelper.getItemEnchantmentLevel(Enchantments.IMPALING, stack), 0,
                Enchantments.IMPALING.getMaxLevel());
        boolean channeling = EnchantmentHelper.hasChanneling(stack);
        boolean launched = false;
        int count = TridentParameters.spiritCount(spirit);
        for (int i = 0; i < count; i++) {
            int slot = TridentParameters.spiritSlot(i, count);
            Vec3 socket = TridentGeometry.spiritSocket(owner, shoulder, aim, owner.getYRot(), owner.getTicksUsingItem(), slot);
            var obstruction = TridentGeometry.clip(level, shoulder, socket, owner);
            boolean blocked = obstruction.getType() == HitResult.Type.BLOCK;
            Vec3 start = blocked ? TridentGeometry.outside(obstruction) : socket;
            Vec3 idealVelocity = SpiritBallistics.velocityTo(start, convergence, speed);
            Vec3 velocity = SpiritBallistics.withLaunchDeviation(idealVelocity, owner.getRandom());
            var ghost = new SpiritTrident(level, owner, batch, start, velocity, spirit, wave, impaling, channeling);
            if (!level.addFreshEntity(ghost)) continue;
            batches.retain(batch, ghost.getUUID(), level.getGameTime());
            if (blocked) ghost.dissipate(level, start);
            launched = true;
        }
        if (launched) level.playSound(null, owner, ModSoundEvents.SPIRIT_RELEASE.get(), SoundSource.PLAYERS, 0.8F, 1);
    }

    public static void nativeImpact(ThrownTrident trident, Vec3 center, double impactY, @Nullable Entity primary) {
        if (!(trident.level() instanceof ServerLevel level) || trident.isNoPhysics()) return;
        var access = (VanillaTridentAccess) trident;
        int waveLevel = waveLevel(access.aquaticExpansion$stack());
        if (waveLevel == 0 || access.aquaticExpansion$spentWave()) return;
        access.aquaticExpansion$spendWave();
        UUID id = access.aquaticExpansion$batch();
        Wavefront.spawn(level, center, impactY, trident.getDeltaMovement(), access.aquaticExpansion$launchHeading(),
                ((TridentProjectileOwnerAccess) trident).aquaticExpansion$ownerId(), primary,
                id == null ? UUID.randomUUID() : id, waveLevel, false);
        if (id != null) {
            TridentBatches.get(level).release(id, trident.getUUID());
            access.aquaticExpansion$batch(null);
        }
    }

    @SubscribeEvent
    public static void releaseRemovedEntity(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var entity = event.getEntity();
        if (entity instanceof Player player) RiptideWave.end(player);
        var reason = entity.getRemovalReason();
        if (reason == null || reason == Entity.RemovalReason.UNLOADED_TO_CHUNK || reason == Entity.RemovalReason.UNLOADED_WITH_PLAYER) return;
        UUID batch = null;
        if (entity instanceof SpiritTrident spirit) batch = spirit.batchId();
        else if (entity instanceof Wavefront wave) batch = wave.batchId();
        else if (entity instanceof VanillaTridentAccess arrow) batch = arrow.aquaticExpansion$batch();
        if (batch != null) TridentBatches.get(level).release(batch, entity.getUUID());
    }

    @SubscribeEvent
    public static void stopDashOnDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player && player.level() instanceof ServerLevel) RiptideWave.end(player);
    }

    @SubscribeEvent
    public static void prune(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level && level.getGameTime() % 100 == 0) {
            TridentBatches.get(level).prune(level);
        }
    }
}
