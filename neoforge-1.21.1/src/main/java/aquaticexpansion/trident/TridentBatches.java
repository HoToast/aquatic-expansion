package aquaticexpansion.trident;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

public final class TridentBatches extends SavedData {
    // Keep unloaded members long enough to survive ordinary unload/reload; live members renew the lease.
    private static final int ORPHAN_TIMEOUT = 1200;
    private static final int SOUND_INTERVAL = 3;
    private final Map<UUID, Batch> batches = new HashMap<>();

    public static TridentBatches get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(TridentBatches::new, TridentBatches::load),
                "aquatic_expansion_trident_batches");
    }

    public void retain(UUID id, UUID entity, long now) {
        var batch = batches.computeIfAbsent(id, key -> new Batch());
        batch.members.add(entity);
        batch.expiry = now + ORPHAN_TIMEOUT;
        setDirty();
    }

    public void release(UUID id, UUID entity) {
        var batch = batches.get(id);
        if (batch != null && batch.members.remove(entity)) {
            if (batch.members.isEmpty()) batches.remove(id);
            setDirty();
        }
    }

    boolean hasGhostWaveHit(UUID id, UUID target) {
        var batch = batches.get(id);
        return batch != null && batch.ghostWaveHits.contains(target);
    }

    void recordGhostWaveHit(UUID id, UUID target) {
        var batch = batches.get(id);
        if (batch != null && batch.ghostWaveHits.add(target)) setDirty();
    }

    double reserveImpulse(UUID id, UUID target, double requested, double limit) {
        var batch = batches.get(id);
        if (batch == null || requested <= 0) return 0;
        double used = batch.impulses.getOrDefault(target, 0.0);
        double available = Math.min(requested, Math.max(0, limit - used));
        if (available > 0) {
            batch.impulses.put(target, used + available);
            setDirty();
        }
        return available;
    }

    boolean lightningAvailable(UUID id) {
        var batch = batches.get(id);
        return batch != null && !batch.lightning;
    }

    void recordLightning(UUID id) {
        var batch = batches.get(id);
        if (batch != null) {
            batch.lightning = true;
            setDirty();
        }
    }

    boolean playGhostSound(UUID id, long now, boolean wave) {
        var batch = batches.get(id);
        if (batch == null) return true;
        if (wave) {
            if (now < batch.nextWaveSound) return false;
            batch.nextWaveSound = now + SOUND_INTERVAL;
        } else {
            if (now < batch.nextImpactSound) return false;
            batch.nextImpactSound = now + SOUND_INTERVAL;
        }
        return true;
    }

    void prune(ServerLevel level) {
        long now = level.getGameTime();
        batches.values().removeIf(batch -> {
            if (batch.expiry > now) return false;
            setDirty();
            if (batch.members.stream().anyMatch(id -> level.getEntity(id) != null)) {
                batch.expiry = now + ORPHAN_TIMEOUT;
                return false;
            }
            return true;
        });
    }

    static TridentBatches load(CompoundTag root, HolderLookup.Provider registries) {
        var data = new TridentBatches();
        for (Tag value : root.getList("Batches", Tag.TAG_COMPOUND)) {
            var tag = (CompoundTag) value;
            if (!tag.hasUUID("Id")) continue;
            var batch = new Batch();
            batch.expiry = tag.getLong("Expiry");
            batch.lightning = tag.getBoolean("Lightning");
            for (var member : tag.getList("Members", Tag.TAG_INT_ARRAY)) batch.members.add(NbtUtils.loadUUID(member));
            for (var hit : tag.getList("GhostWaveHits", Tag.TAG_INT_ARRAY)) batch.ghostWaveHits.add(NbtUtils.loadUUID(hit));
            for (Tag entry : tag.getList("Impulses", Tag.TAG_COMPOUND)) {
                var impulse = (CompoundTag) entry;
                if (impulse.hasUUID("Target")) batch.impulses.put(impulse.getUUID("Target"), impulse.getDouble("Used"));
            }
            if (!batch.members.isEmpty()) data.batches.put(tag.getUUID("Id"), batch);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag root, HolderLookup.Provider registries) {
        var list = new ListTag();
        for (var entry : batches.entrySet()) {
            var tag = new CompoundTag();
            var batch = entry.getValue();
            tag.putUUID("Id", entry.getKey());
            tag.putLong("Expiry", batch.expiry);
            tag.putBoolean("Lightning", batch.lightning);
            var members = new ListTag();
            batch.members.forEach(id -> members.add(NbtUtils.createUUID(id)));
            tag.put("Members", members);
            var ghostWaveHits = new ListTag();
            batch.ghostWaveHits.forEach(id -> ghostWaveHits.add(NbtUtils.createUUID(id)));
            tag.put("GhostWaveHits", ghostWaveHits);
            var impulses = new ListTag();
            batch.impulses.forEach((id, used) -> {
                var impulse = new CompoundTag();
                impulse.putUUID("Target", id);
                impulse.putDouble("Used", used);
                impulses.add(impulse);
            });
            tag.put("Impulses", impulses);
            list.add(tag);
        }
        root.put("Batches", list);
        return root;
    }

    private static final class Batch {
        private final Set<UUID> members = new HashSet<>();
        private final Set<UUID> ghostWaveHits = new HashSet<>();
        private final Map<UUID, Double> impulses = new HashMap<>();
        private long expiry;
        private long nextWaveSound;
        private long nextImpactSound;
        private boolean lightning;
    }
}
