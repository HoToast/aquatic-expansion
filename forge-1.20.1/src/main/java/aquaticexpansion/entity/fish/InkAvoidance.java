package aquaticexpansion.entity.fish;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

final class InkAvoidance {
    private static final String TAG = "CuttlefishInkAvoidance";
    private static final int AVOIDANCE_TICKS = 300;
    private final Map<UUID, Long> expiresBySource = new HashMap<>();

    void avoid(UUID source, long now) {
        expiresBySource.values().removeIf(expiry -> now >= expiry);
        expiresBySource.put(source, now + AVOIDANCE_TICKS);
    }

    boolean isAvoided(UUID source, long now) {
        Long expiry = expiresBySource.get(source);
        if (expiry == null) {
            return false;
        }
        if (now < expiry) {
            return true;
        }
        expiresBySource.remove(source);
        return false;
    }

    void save(CompoundTag tag, long now) {
        ListTag list = new ListTag();
        expiresBySource.forEach((source, expiry) -> {
            if (now < expiry) {
                CompoundTag entry = new CompoundTag();
                entry.putUUID("Source", source);
                entry.putLong("Until", expiry);
                list.add(entry);
            }
        });
        if (!list.isEmpty()) {
            tag.put(TAG, list);
        }
    }

    void load(CompoundTag tag, long now) {
        expiresBySource.clear();
        ListTag list = tag.getList(TAG, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            long expiry = entry.getLong("Until");
            if (entry.hasUUID("Source") && now < expiry) {
                expiresBySource.put(entry.getUUID("Source"), expiry);
            }
        }
    }
}
