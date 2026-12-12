package aquaticexpansion.worldgen.atlantis;


/** The slots are chosen once per structure start and stored in template coordinates. */

import aquaticexpansion.AquaticExpansion;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

final class AtlantisLoot {
    private static final String SAVED_SLOTS = "AtlantisLoot";
    private static final String TABLES = "chests/atlantis/";

    private record Slots(List<BlockPos> ordinary, int minimum, int chance, BlockPos core) {}
    record Chest(BlockPos local, ResourceLocation table, long seed) {}

    private final Map<ResourceLocation, Slots> slots;

    AtlantisLoot(JsonObject config, Map<String, AtlantisCatalog.Module> modules) {
        var parsed = new HashMap<ResourceLocation, Slots>();
        for (var entry : config.entrySet()) {
            var module = modules.get(entry.getKey());
            if (module == null || module.category() == AtlantisCatalog.Category.INFRASTRUCTURE)
                throw new IllegalArgumentException("Unknown Atlantis loot building: " + entry.getKey());
            var row = entry.getValue().getAsJsonObject();
            var ordinary = new ArrayList<BlockPos>();
            for (var p : row.getAsJsonArray("ordinary")) ordinary.add(position(p.getAsJsonArray(), module));
            BlockPos core = row.has("core") ? position(row.getAsJsonArray("core"), module) : null;
            int min = row.has("min") ? row.get("min").getAsInt() : ordinary.size();
            int chance = row.has("chance") ? row.get("chance").getAsInt() : 100;
            var unique = new HashSet<>(ordinary);
            if (unique.size() != ordinary.size() || (core != null && !unique.add(core))
                    || min < 0 || min > ordinary.size() || chance < 0 || chance > 100)
                throw new IllegalArgumentException("Invalid Atlantis loot slots: " + entry.getKey());
            parsed.put(module.id(), new Slots(List.copyOf(ordinary), min, chance, core));
        }
        slots = Map.copyOf(parsed);
    }

    private static BlockPos position(JsonArray xyz, AtlantisCatalog.Module module) {
        if (xyz.size() != 3) throw new IllegalArgumentException("Invalid loot coordinates in " + module.id());
        var pos = new BlockPos(xyz.get(0).getAsInt(), xyz.get(1).getAsInt(), xyz.get(2).getAsInt());
        var size = module.size();
        if (pos.getX() < 0 || pos.getY() < 0 || pos.getZ() < 0
                || pos.getX() >= size.getX() || pos.getY() >= size.getY() || pos.getZ() >= size.getZ())
            throw new IllegalArgumentException("Loot outside Atlantis template " + module.id() + ": " + pos);
        return pos;
    }

    List<Chest> select(AtlantisCatalog.Lot lot, long worldSeed) {
        var options = slots.get(lot.module().id());
        if (options == null) return List.of();
        String name = lot.module().id().getPath().substring("atlantis/".length());
        var random = RandomSource.create(RandomSupport.mixStafford13(worldSeed ^ lot.origin().asLong() ^ 0x969a6a83bed8214fL));
        var result = new ArrayList<Chest>();
        if (options.core() != null) result.add(chest(lot, worldSeed, options.core(), name + "_core"));
        if (options.chance() == 100 || random.nextInt(100) < options.chance()) {
            var candidates = new ArrayList<>(options.ordinary());
            int count = random.nextIntBetweenInclusive(options.minimum(), candidates.size());
            for (int i = 0; i < count; i++) {
                var local = candidates.remove(count == options.ordinary().size() ? 0 : random.nextInt(candidates.size()));
                result.add(chest(lot, worldSeed, local, name));
            }
        }
        return List.copyOf(result);
    }

    private static Chest chest(AtlantisCatalog.Lot lot, long worldSeed, BlockPos local, String table) {
        var pos = lot.origin().offset(local.rotate(lot.turn()));
        long seed = RandomSupport.mixStafford13(worldSeed ^ pos.asLong() ^ 0x2f2c6f62ecab7d01L);
        return new Chest(local, ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, TABLES + table),
                seed == 0L ? 1L : seed);
    }

    static void save(CompoundTag tag, List<Chest> chests) {
        if (chests.isEmpty()) return;
        var list = new ListTag();
        for (var chest : chests) {
            var entry = new CompoundTag();
            entry.putLong("Pos", chest.local().asLong());
            entry.putString("Table", chest.table().toString());
            entry.putLong("Seed", chest.seed());
            list.add(entry);
        }
        tag.put(SAVED_SLOTS, list);
    }

    static List<Chest> load(CompoundTag tag) {
        var list = tag.getList(SAVED_SLOTS, Tag.TAG_COMPOUND);
        var chests = new ArrayList<Chest>(list.size());
        for (int i = 0; i < list.size(); i++) {
            var entry = list.getCompound(i);
            chests.add(new Chest(BlockPos.of(entry.getLong("Pos")), ResourceLocation.parse(entry.getString("Table")),
                    entry.getLong("Seed")));
        }
        return List.copyOf(chests);
    }

    static void bind(WorldGenLevel level, BoundingBox clip, BlockPos pos, Chest chest) {
        if (clip.isInside(pos) && level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity container) {
            container.setLootTable(ResourceKey.create(Registries.LOOT_TABLE, chest.table()), chest.seed());
            container.setChanged();
        }
    }
}
