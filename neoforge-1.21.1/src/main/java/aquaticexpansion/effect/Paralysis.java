package aquaticexpansion.effect;

import net.neoforged.neoforge.event.tick.EntityTickEvent;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.network.ParalysisNetwork;
import aquaticexpansion.registry.ModEffects;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class Paralysis {
    public static final int MIN_TRIGGER_INTERVAL = 20;
    private static final String SAVE_KEY = "AquaticExpansionParalysis";
    private static final int MIN_BOUT_TICKS = 10;
    private static final int MAX_BOUT_TICKS = 24;
    private static final int[] MIN_DELAYS = {80, 60, 40, 20};
    private static final int[] MAX_DELAYS = {200, 120, 80, 60};

    private Paralysis() {
    }

    public static boolean isActive(LivingEntity entity) {
        if (!entity.isAlive()) {
            return false;
        }
        var access = (Access) entity;
        if (entity.level().isClientSide) {
            return entity.level().getGameTime() < access.aquaticExpansion$paralysisClientEnd();
        }
        State state = access.aquaticExpansion$paralysisState();
        return state != null && state.remaining() > 0 && entity.hasEffect(ModEffects.PARALYSIS);
    }

    public static int clampAmplifier(int amplifier) {
        return Mth.clamp(amplifier, 0, MIN_DELAYS.length - 1);
    }

    static int rollBout(RandomSource random) {
        return Mth.nextInt(random, MIN_BOUT_TICKS, MAX_BOUT_TICKS);
    }

    static int rollDelay(RandomSource random, int amplifier) {
        int level = clampAmplifier(amplifier);
        return Mth.nextInt(random, MIN_DELAYS[level], MAX_DELAYS[level]);
    }

    public static void effectAdded(LivingEntity entity, MobEffectInstance effect) {
        if (entity.level().isClientSide || !entity.isAlive() || !(effect.getEffect().value() instanceof ParalysisEffect)) {
            return;
        }
        var access = (Access) entity;
        State state = access.aquaticExpansion$paralysisState();
        if (state == null) {
            state = new State();
            access.aquaticExpansion$setParalysisState(state);
        }
        if (state.next < 0) {
            if (state.elapsed >= MIN_TRIGGER_INTERVAL) {
                start(entity, state, effect.getAmplifier());
            } else {
                state.next = MIN_TRIGGER_INTERVAL;
                state.amplifier = effect.getAmplifier();
            }
        }
    }

    public static void effectRemoved(LivingEntity entity, MobEffectInstance effect) {
        if (!entity.level().isClientSide && effect.getEffect().value() instanceof ParalysisEffect) {
            clear(entity, false);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void tick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        if (entity.level().isClientSide) {
            return;
        }
        var access = (Access) entity;
        State state = access.aquaticExpansion$paralysisState();
        if (!entity.isAlive()) {
            if (state != null) {
                clear(entity, true);
            }
            return;
        }
        MobEffectInstance effect = entity.getEffect(ModEffects.PARALYSIS);
        if (effect == null) {
            if (state != null) {
                state.elapsed++;
                clear(entity, false);
            }
            return;
        }
        if (state == null || state.next < 0) {
            effectAdded(entity, effect);
            return;
        }
        boolean wasActive = state.remaining() > 0;
        state.elapsed++;
        int amplifier = clampAmplifier(effect.getAmplifier());
        if (state.amplifier != amplifier) {
            state.amplifier = amplifier;
            if (state.length > 0) {
                state.next = rollDelay(entity.getRandom(), amplifier);
            }
        }
        if (state.remaining() == 0) {
            // Both the deadline and the bout length are measured from the previous onset.
            if (state.elapsed >= Math.max(MIN_TRIGGER_INTERVAL, state.next)
                    && (effect.isInfiniteDuration() || effect.getDuration() > 1)) {
                start(entity, state, amplifier);
            } else if (wasActive) {
                ParalysisNetwork.broadcast(entity, 0);
            }
        }
    }

    private static void start(LivingEntity entity, State state, int amplifier) {
        state.elapsed = 0;
        state.amplifier = clampAmplifier(amplifier);
        state.length = rollBout(entity.getRandom());
        state.next = rollDelay(entity.getRandom(), state.amplifier);
        interrupt(entity);
        ParalysisNetwork.broadcast(entity, state.length);
    }

    public static void interrupt(LivingEntity entity) {
        if (entity.isUsingItem()) {
            entity.stopUsingItem();
        }
        entity.swinging = false;
        entity.swingTime = 0;
        entity.attackAnim = 0.0F;
        entity.oAttackAnim = 0.0F;
        entity.setSprinting(false);
        entity.setJumping(false);
        if (entity instanceof Player player) {
            player.setShiftKeyDown(false);
            player.stopFallFlying();
            if (!player.isSpectator() && player.getAbilities().flying) {
                player.getAbilities().flying = false;
                if (!(player instanceof ServerPlayer serverPlayer) || serverPlayer.connection != null) {
                    player.onUpdateAbilities();
                }
            }
        }
        if (entity instanceof ServerPlayer player) {
            if (player.getControlledVehicle() instanceof Boat boat) {
                boat.setPaddleState(false, false);
            }
            ((Mining) player.gameMode).aquaticExpansion$stopMining();
        } else if (entity instanceof Mob mob && !entity.level().isClientSide) {
            ((MobActions) mob).aquaticExpansion$stopGoals();
            mob.getNavigation().stop();
            mob.getJumpControl().tick();
            mob.setJumping(false);
        }
    }

    private static void clear(LivingEntity entity, boolean dead) {
        var access = (Access) entity;
        State state = access.aquaticExpansion$paralysisState();
        if (state == null) {
            return;
        }
        if (state.remaining() > 0) {
            ParalysisNetwork.broadcast(entity, 0);
        }
        if (dead || state.elapsed >= MIN_TRIGGER_INTERVAL) {
            access.aquaticExpansion$setParalysisState(null);
        } else {
            // Retain only the short start-to-start guard across a clear and immediate reapplication.
            state.length = 0;
            state.next = -1;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void death(LivingDeathEvent event) {
        if (!event.getEntity().level().isClientSide) {
            clear(event.getEntity(), true);
        }
    }

    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) {
            var saved = new CompoundTag();
            save(event.getOriginal(), saved);
            load(event.getEntity(), saved);
        }
    }

    public static int remaining(LivingEntity entity) {
        State state = ((Access) entity).aquaticExpansion$paralysisState();
        return state != null && entity.hasEffect(ModEffects.PARALYSIS) && entity.isAlive()
                ? state.remaining() : 0;
    }

    public static void save(LivingEntity entity, CompoundTag tag) {
        State state = ((Access) entity).aquaticExpansion$paralysisState();
        if (state != null && entity.isAlive()) {
            var data = new CompoundTag();
            data.putInt("Elapsed", state.elapsed);
            data.putInt("Length", state.length);
            data.putInt("Next", state.next);
            data.putInt("Amplifier", state.amplifier);
            tag.put(SAVE_KEY, data);
        }
    }

    public static void load(LivingEntity entity, CompoundTag tag) {
        State state = null;
        if (tag.contains(SAVE_KEY, Tag.TAG_COMPOUND)) {
            var data = tag.getCompound(SAVE_KEY);
            state = new State();
            state.elapsed = Mth.clamp(data.getInt("Elapsed"), 0, MAX_DELAYS[0]);
            state.length = Mth.clamp(data.getInt("Length"), 0, MAX_BOUT_TICKS);
            state.next = Mth.clamp(data.getInt("Next"), -1, MAX_DELAYS[0]);
            state.amplifier = clampAmplifier(data.getInt("Amplifier"));
        }
        ((Access) entity).aquaticExpansion$setParalysisState(state);
    }

    public interface Access {
        @Nullable State aquaticExpansion$paralysisState();
        void aquaticExpansion$setParalysisState(@Nullable State state);
        long aquaticExpansion$paralysisClientEnd();
        void aquaticExpansion$setParalysisClientEnd(long end);
    }

    public interface Mining {
        void aquaticExpansion$stopMining();
    }

    public interface MobActions {
        void aquaticExpansion$stopGoals();
    }

    public static final class State {
        private int elapsed = MIN_TRIGGER_INTERVAL;
        private int length;
        private int next = -1;
        private int amplifier;

        private int remaining() {
            return Math.max(0, length - elapsed);
        }
    }
}
