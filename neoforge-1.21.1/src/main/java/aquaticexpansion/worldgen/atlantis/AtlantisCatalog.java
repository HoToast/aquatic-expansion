package aquaticexpansion.worldgen.atlantis;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.bus.api.SubscribeEvent;

/** One immutable catalog per server data reload. A start retains the same snapshot for its entire plan. */
@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class AtlantisCatalog {
    private static volatile AtlantisCatalog current;
    final Map<String, Module> modules;
    final List<Family> families;
    final AtlantisLoot loot;

    enum Category { SMALL, MEDIUM, LARGE, INFRASTRUCTURE }

    record Gate(BlockPos floor, Direction outward, int width) {
        Gate transform(BlockPos origin, Rotation turn) {
            return new Gate(origin.offset(floor.rotate(turn)), turn.rotate(outward), width);
        }
    }

    record Module(ResourceLocation id, Category category, int sizeCost, BlockPos size, int setback,
                  List<Gate> entrances) {
        boolean decorative() { return id.getPath().startsWith("atlantis/infrastructure/decorations/"); }

        Lot at(BlockPos origin, Rotation turn) {
            var last = size.offset(-1, -1, -1).rotate(turn);
            return new Lot(this, origin, turn, BoundingBox.fromCorners(origin, origin.offset(last)));
        }

        Lot connect(Gate from, int incoming) {
            var door = entrances.get(incoming);
            for (var turn : Rotation.values()) {
                if (turn.rotate(door.outward()) == from.outward().getOpposite()) {
                    var floor = from.floor().relative(from.outward());
                    return at(floor.subtract(door.floor().rotate(turn)), turn);
                }
            }
            throw new IllegalStateException("Vertical street entrance in " + id);
        }
    }

    record Lot(Module module, BlockPos origin, Rotation turn, BoundingBox box) {
        Gate gate(int index) { return module.entrances().get(index).transform(origin, turn); }
        Lot atY(int y) { return module.at(origin.atY(y), turn); }
    }

    record Family(String name, List<Module> variants, int weight, int maximum) {
        Category category() { return variants.get(0).category(); }
        int cost() { return variants.get(0).sizeCost(); }
    }

    static AtlantisCatalog current() {
        return Objects.requireNonNull(current, "Atlantis datapack has not loaded");
    }

    @SubscribeEvent
    public static void registerReload(AddReloadListenerEvent event) {
        event.addListener((ResourceManagerReloadListener) manager -> current = new AtlantisCatalog(manager));
    }

    private AtlantisCatalog(ResourceManager manager) {
        Map<String, Module> index = new HashMap<>();
        for (var element : read(manager, "template_catalog").getAsJsonArray("templates")) {
            var row = element.getAsJsonObject();
            var id = ResourceLocation.parse(row.get("id").getAsString());
            var category = Category.valueOf(row.get("category").getAsString().toUpperCase(Locale.ROOT));
            var gates = new ArrayList<Gate>();
            for (var value : row.getAsJsonArray("entrances")) {
                var door = value.getAsJsonObject();
                var direction = Direction.byName(door.get("direction").getAsString());
                if (direction == null || direction.getAxis().isVertical()) throw new IllegalArgumentException("Invalid gate in " + id);
                gates.add(new Gate(xyz(door.getAsJsonArray("surface")), direction, door.get("width").getAsInt()));
            }
            var size = xyz(row.getAsJsonArray("size_xyz"));
            int cost = row.get("cost").getAsInt(), margin = row.get("clearance_xz").getAsInt();
            if (gates.isEmpty() || size.getX() < 1 || size.getY() < 1 || size.getZ() < 1 || margin < 0
                    || (category == Category.INFRASTRUCTURE ? cost != 0 : cost <= 0) || !id.getPath().startsWith("atlantis/"))
                throw new IllegalArgumentException("Invalid dimensions, entrances or cost for " + id);
            if (index.put(id.getPath().substring("atlantis/".length()), new Module(id, category, cost, size, margin, List.copyOf(gates))) != null)
                throw new IllegalArgumentException("Duplicate Atlantis template " + id);
        }
        modules = Map.copyOf(index);
        loot = new AtlantisLoot(read(manager, "loot_slots"), modules);
        var pool = new ArrayList<Family>();
        var assigned = new HashSet<Module>();
        for (var entry : read(manager, "settlement_pool").entrySet()) {
            var row = entry.getValue().getAsJsonObject();
            var variants = new ArrayList<Module>();
            for (var id : row.getAsJsonArray("templates")) {
                var module = module(id.getAsString());
                if (!assigned.add(module) || module.category() == Category.INFRASTRUCTURE || (!variants.isEmpty()
                        && (module.category() != variants.get(0).category() || module.sizeCost() != variants.get(0).sizeCost())))
                    throw new IllegalArgumentException("Invalid building family for " + module.id());
                variants.add(module);
            }
            int weight = row.get("weight").getAsInt(), limit = row.get("max_per_settlement").getAsInt();
            if (variants.isEmpty() || weight <= 0 || limit <= 0) throw new IllegalArgumentException("Invalid family " + entry.getKey());
            pool.add(new Family(entry.getKey(), List.copyOf(variants), weight, limit));
        }
        families = List.copyOf(pool);
    }

    Module module(String path) { return Objects.requireNonNull(modules.get(path), path); }

    private static BlockPos xyz(JsonArray a) {
        return new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
    }

    private static JsonObject read(ResourceManager manager, String name) {
        var id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "atlantis/" + name + ".json");
        try (var reader = manager.getResourceOrThrow(id).openAsReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException error) {
            throw new UncheckedIOException("Reading " + id, error);
        }
    }
}
