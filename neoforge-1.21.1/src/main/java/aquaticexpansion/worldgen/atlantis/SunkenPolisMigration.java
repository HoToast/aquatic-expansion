package aquaticexpansion.worldgen.atlantis;

import aquaticexpansion.AquaticExpansion;
import java.util.stream.LongStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;

/** Translate the old saved structure key before vanilla resolves it against the current registry. */
public final class SunkenPolisMigration {
    private static final String OLD = AquaticExpansion.MOD_ID + ":atlantis_ruins";
    private static final String CURRENT = AquaticExpansion.MOD_ID + ":sunken_polis";

    private SunkenPolisMigration() {}

    public static void upgrade(CompoundTag chunk) {
        if (!(chunk.get("structures") instanceof CompoundTag structures)) return;

        if (structures.get("starts") instanceof CompoundTag starts && starts.get(OLD) instanceof CompoundTag start) {
            // A failed generation attempt stores "INVALID", which must stay invalid.
            if (OLD.equals(start.getString("id"))) start.putString("id", CURRENT);
            if (!starts.contains(CURRENT) || "INVALID".equals(starts.getCompound(CURRENT).getString("id"))) {
                starts.put(CURRENT, start);
            }
            starts.remove(OLD);
        }

        // A neighbouring chunk can have references even when it has no start of its own.
        if (structures.get("References") instanceof CompoundTag refs && refs.get(OLD) instanceof LongArrayTag old) {
            if (refs.get(CURRENT) instanceof LongArrayTag current) {
                refs.putLongArray(CURRENT, LongStream.concat(LongStream.of(current.getAsLongArray()),
                        LongStream.of(old.getAsLongArray())).distinct().toArray());
            } else {
                refs.put(CURRENT, old);
            }
            refs.remove(OLD);
        }
    }
}
