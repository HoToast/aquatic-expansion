package aquaticexpansion.entity.fish;

import net.minecraft.core.HolderLookup;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.entity.fish.WaterFleeGoal.Threat;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

final class SchoolThreats extends SavedData {
    private static final String DATA_ID = AquaticExpansion.MOD_ID + "_school_threats";
    private static final int CLEANUP_INTERVAL = 160;

    private final Map<UUID, Threat> activeThreats = new HashMap<>();
    private long nextCleanup;

    static SchoolThreats get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(SchoolThreats::new, SchoolThreats::load), DATA_ID);
    }

    void alarm(UUID schoolId, Vec3 source, long gameTime, int duration) {
        activeThreats.put(schoolId, new Threat(source, gameTime + duration));
        setDirty();
    }

    @Nullable
    Threat activeThreat(UUID schoolId, long gameTime) {
        if (gameTime >= nextCleanup) {
            nextCleanup = gameTime + CLEANUP_INTERVAL;
            if (activeThreats.values().removeIf(threat -> threat.expiresAt() <= gameTime)) {
                setDirty();
            }
        }
        Threat threat = activeThreats.get(schoolId);
        return threat != null && threat.expiresAt() > gameTime ? threat : null;
    }

    static SchoolThreats load(CompoundTag tag, HolderLookup.Provider registries) {
        SchoolThreats data = new SchoolThreats();
        for (Tag entry : tag.getList("Threats", Tag.TAG_COMPOUND)) {
            CompoundTag threat = (CompoundTag) entry;
            if (threat.hasUUID("School")) {
                Vec3 source = new Vec3(threat.getDouble("X"), threat.getDouble("Y"), threat.getDouble("Z"));
                data.activeThreats.put(threat.getUUID("School"), new Threat(source, threat.getLong("ExpiresAt")));
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag threats = new ListTag();
        activeThreats.forEach((schoolId, threat) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("School", schoolId);
            entry.putDouble("X", threat.source().x);
            entry.putDouble("Y", threat.source().y);
            entry.putDouble("Z", threat.source().z);
            entry.putLong("ExpiresAt", threat.expiresAt());
            threats.add(entry);
        });
        tag.put("Threats", threats);
        return tag;
    }
}
