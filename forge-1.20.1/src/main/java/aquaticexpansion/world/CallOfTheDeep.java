package aquaticexpansion.world;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.network.CallOfTheDeepNetwork;
import aquaticexpansion.worldgen.PelagicBiomes;
import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class CallOfTheDeep {
    static final int MIN_REST_TICKS = 36_000;
    static final int CHECK_TICKS = 1_200;
    static final float CHANCE = 0.10F;
    static final int COOLDOWN_TICKS = 24_000;
    static final int MESSAGE_DELAY = 40;
    private static final int SEARCH_RADIUS = 6_144;
    private static final int SEARCH_MOVEMENT_LIMIT = 128;
    private static final int WAITING_SEARCHES = 8;
    private static final int CALL_COLOR = 0xB39DDB;
    private static final int DIRECTION_COLOR = 0x80B4D0;
    private static final String MESSAGE = "event.aquatic_expansion.call_of_the_deep.";
    private static final String NEXT_CHECK_TAG = "aquatic_expansion:deep_call_next_check";
    // Accessed on the server thread. A worker receives only immutable coordinates and seeded biome data.
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static ThreadPoolExecutor searches;

    private CallOfTheDeep() {}

    @SubscribeEvent
    public static void start(ServerStartingEvent event) {
        searches = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(WAITING_SEARCHES), task -> {
                    var thread = new Thread(task, "Aquatic Expansion - Call of the Deep");
                    thread.setDaemon(true);
                    return thread;
                });
    }

    @SubscribeEvent
    public static void stop(ServerStoppingEvent event) {
        SESSIONS.values().forEach(Session::cancelSearch);
        SESSIONS.clear();
        if (searches != null) {
            searches.shutdownNow();
            searches = null;
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player instanceof FakePlayer || searches == null) return;
        var level = player.serverLevel();
        var source = level.getChunkSource().getGenerator().getBiomeSource();
        if (!player.isAlive() || !level.dimension().equals(Level.OVERWORLD)
                || !(source instanceof PelagicBiomes.Source layers) || layers.aquaticExpansion$region() == null) {
            clear(player);
            return;
        }

        long now = level.getGameTime();
        int rest = player.isSleeping() ? 0 : player.getStats().getValue(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
        var session = SESSIONS.get(player.getUUID());
        if (session != null && session.hint != null && now >= session.hintAt) {
            player.sendSystemMessage(colored(MESSAGE + "direction", DIRECTION_COLOR,
                    Component.translatable(MESSAGE + session.hint.key)), false);
            session.hint = null;
        }
        if (rest < MIN_REST_TICKS) {
            if (session != null) {
                session.cancelSearch();
                if (session.hint == null) SESSIONS.remove(player.getUUID());
            }
            return;
        }
        if (session == null) {
            session = new Session(player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getLong(NEXT_CHECK_TAG));
            SESSIONS.put(player.getUUID(), session);
        }
        if (session.finding != null) {
            var pos = player.blockPosition();
            long dx = pos.getX() - (long) session.origin.getX();
            long dz = pos.getZ() - (long) session.origin.getZ();
            if (dx * dx + dz * dz > SEARCH_MOVEMENT_LIMIT * SEARCH_MOVEMENT_LIMIT) session.cancelSearch();
            else if (session.finding.isDone()) finishSearch(player, session, now, pos);
            return;
        }
        long before = session.schedule.nextCheck;
        boolean hit = session.schedule.roll(now, rest, session.random);
        if (session.schedule.nextCheck != before) remember(player, session.schedule.nextCheck);
        if (!hit) return;
        var pos = player.blockPosition();
        var region = layers.aquaticExpansion$region();
        var border = level.getWorldBorder();
        int minX = Mth.ceil(border.getMinX()), minZ = Mth.ceil(border.getMinZ());
        int maxX = Mth.ceil(border.getMaxX()) - 1, maxZ = Mth.ceil(border.getMaxZ()) - 1;
        try {
            session.origin = pos;
            session.finding = searches.submit(() -> region.closestColumn(pos, SEARCH_RADIUS, minX, minZ, maxX, maxZ));
        } catch (RejectedExecutionException busy) {
            // Skip this attempt if the bounded worker queue is full.
        }
    }

    private static void finishSearch(ServerPlayer player, Session session, long now, BlockPos pos) {
        ColumnPos target;
        try {
            target = session.finding.get();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return;
        } catch (ExecutionException failed) {
            LogUtils.getLogger().warn("Call of the Deep biome search failed", failed.getCause());
            return;
        } finally {
            session.finding = null;
        }
        if (target == null) return;
        var direction = direction(target.x() - pos.getX(), target.z() - pos.getZ());
        if (direction == null || !player.serverLevel().getWorldBorder().isWithinBounds(new BlockPos(target.x(), 0, target.z()))) return;

        remember(player, session.schedule.triggered(now));
        session.hint = direction;
        session.hintAt = now + MESSAGE_DELAY;
        player.sendSystemMessage(colored(MESSAGE + "hear", CALL_COLOR), false);
        CallOfTheDeepNetwork.play(player);
    }

    private static void remember(ServerPlayer player, long nextCheck) {
        var persistent = player.getPersistentData();
        var data = persistent.getCompound(Player.PERSISTED_NBT_TAG);
        data.putLong(NEXT_CHECK_TAG, nextCheck);
        persistent.put(Player.PERSISTED_NBT_TAG, data);
    }

    private static Component colored(String key, int color, Object... arguments) {
        return Component.translatable(key, arguments).withStyle(style -> style.withColor(color).withBold(true));
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        clear(event.getEntity());
    }

    @SubscribeEvent
    public static void changeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        clear(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void die(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player);
    }

    private static void clear(Player player) {
        if (!(player instanceof ServerPlayer)) return;
        Session session = SESSIONS.remove(player.getUUID());
        if (session != null) session.cancelSearch();
    }

    @Nullable
    static Bearing direction(int dx, int dz) {
        if (dx == 0 && dz == 0) return null;
        // Positive X is east. Negative Z is north. Quantize clockwise in 45-degree sectors.
        int octant = Mth.floor(Math.atan2(dx, -dz) / (Math.PI / 4) + 0.5);
        return Bearing.values()[Math.floorMod(octant, 8)];
    }

    enum Bearing {
        NORTH("north"), NORTHEAST("northeast"), EAST("east"), SOUTHEAST("southeast"),
        SOUTH("south"), SOUTHWEST("southwest"), WEST("west"), NORTHWEST("northwest");

        final String key;
        Bearing(String key) {
            this.key = key;
        }
    }

    static final class Schedule {
        private long nextCheck;

        Schedule(long cooldownUntil) {
            nextCheck = cooldownUntil;
        }

        boolean roll(long now, int rest, RandomSource random) {
            if (rest < MIN_REST_TICKS || now < nextCheck) return false;
            nextCheck = now + CHECK_TICKS;
            return random.nextFloat() < CHANCE;
        }

        long triggered(long now) {
            nextCheck = now + COOLDOWN_TICKS;
            return nextCheck;
        }
    }

    private static final class Session {
        final Schedule schedule;
        final RandomSource random = RandomSource.create();
        Future<ColumnPos> finding;
        BlockPos origin;
        Bearing hint;
        long hintAt;

        Session(long cooldownUntil) {
            schedule = new Schedule(cooldownUntil);
        }

        void cancelSearch() {
            if (finding != null) {
                finding.cancel(true);
                if (searches != null && finding instanceof Runnable task) searches.remove(task);
                finding = null;
            }
        }
    }
}
