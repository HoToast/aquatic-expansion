import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

/** Offline authoring tool. Pass the research_station template directory on the Forge development classpath. */
public final class BuildResearchStationVariants {
    private static final Set<String> SHELL = Set.of("minecraft:glass", "minecraft:light_blue_stained_glass",
            "minecraft:oxidized_copper", "minecraft:waxed_oxidized_cut_copper");
    private static final Set<String> PLANTS = Set.of("minecraft:kelp", "minecraft:kelp_plant",
            "minecraft:seagrass", "minecraft:tall_seagrass");

    // Each pair is an inclusive horizontal run on the existing skin, in template coordinates.
    // Crown rows follow increasing Z on the stepped roof. The opening drifts across two ribs.
    private static final int[][] CROWN = {
            {32,33}, {31,34}, {31,35}, {29,36}, {29,37}, {28,36}, {27,36}, {27,35},
            {25,35}, {26,34}, {26,34}, {27,34}, {28,31}, {28,30}, {29,29}
    };
    // Gallery rows follow increasing X along the western passage.
    private static final int[][] GALLERY_ROOF = {
            {17,17}, {16,17}, {16,17}, {15,17}, {14,17}, {14,17}, {14,17},
            {14,16}, {15,16}, {15,15}
    };
    // Window rows follow increasing Y. The north bay is wider than the two side openings.
    private static final int[][] NORTH_WINDOW = {{24,26},{23,29},{23,31},{24,32},{24,32},{24,31},{24,30}};
    private static final int[][] EAST_WINDOW = {{21,23},{20,24},{20,25},{22,24},{23,24},{23,24},{23,24}};
    private static final int[][] SOUTH_WINDOW = {{27,28},{26,29},{27,30},{29,30}};

    // Slant each opening across the stepped skin. The five centres in each layout are in template coordinates.
    private record Breach(int x, int y, int z, double rx, double ry, double rz, double xPerZ, double zPerY) {
        boolean contains(BlockPos p) {
            int dy = p.getY() - y, dz = p.getZ() - z;
            double across = (p.getX() - x - xPerZ * dz) / rx;
            double up = dy / ry;
            double along = (dz - zPerY * dy) / rz;
            return across * across + up * up + along * along <= 1;
        }
    }

    private static final List<Breach> SHEAR = List.of(
            new Breach(24, 15, 10, 6.7, 4.3, 6.8, 0.50, -0.30),  // northwest dome
            new Breach(35, 14, 22, 5.0, 4.4, 6.0, -0.35, 0.25), // southeast dome
            new Breach(23, 7, 28, 6.4, 5.5, 4.0, 0.48, -0.15),  // south wall
            new Breach(41, 7, 11, 4.3, 5.8, 5.1, -0.10, -0.25), // east wall
            new Breach(8, 4, 15, 5.8, 3.2, 3.4, 0.56, -0.35));  // entrance passage
    private static final List<Breach> RIBCAGE = List.of(
            new Breach(31, 8, 2, 7.6, 5.9, 4.0, -0.40, 0.35),
            new Breach(40, 8, 21, 4.5, 7.0, 7.3, 0.10, -0.23),
            new Breach(26, 8, 28, 7.7, 7.0, 5.3, -0.20, -0.37),
            new Breach(17, 10, 11, 5.0, 7.6, 6.5, -0.40, 0.24),
            new Breach(30, 16, 13, 4.7, 3.1, 4.7, 0.75, 0.40));

    private static boolean insideRun(int row, int firstRow, int value, int[][] rows) {
        int index = row - firstRow;
        return index >= 0 && index < rows.length && value >= rows[index][0] && value <= rows[index][1];
    }

    private static boolean crown(BlockPos p, String block) {
        return p.getY() >= 13 && insideRun(p.getZ(), 6, p.getX(), CROWN)
                && (SHELL.contains(block) || block.equals("minecraft:sea_lantern") || block.equals("minecraft:dark_prismarine"));
    }

    private static boolean gallery(BlockPos p, String block) {
        if (!SHELL.contains(block)) return false;
        int x = p.getX(), y = p.getY(), z = p.getZ();
        boolean roof = y == 5 && insideRun(x, 4, z, GALLERY_ROOF);
        boolean wall = z == 17 && ((y == 4 && x >= 5 && x <= 11) || (y == 3 && x >= 6 && x <= 10)
                || (y == 2 && x >= 8 && x <= 9));
        boolean shoulder = x >= 15 && x <= 18 && y >= 7 && y <= 10
                && Math.abs(z - 19 - (y - 8)) <= (y == 8 || y == 9 ? 2 : 1);
        return roof || wall || shoulder;
    }

    private static boolean windows(BlockPos p, String block) {
        // The standing copper mullions divide the missing lower panes into several openings.
        if (!SHELL.contains(block) || block.equals("minecraft:oxidized_copper")) return false;
        int x = p.getX(), y = p.getY(), z = p.getZ();
        return (z <= 5 && insideRun(y, 3, x, NORTH_WINDOW))
                || (x >= 39 && x <= 42 && insideRun(y, 3, z, EAST_WINDOW))
                || (z >= 28 && insideRun(y, 3, x, SOUTH_WINDOW));
    }

    private static Map<BlockPos, CompoundTag> blocks(CompoundTag root) {
        Map<BlockPos, CompoundTag> entries = new HashMap<>();
        for (var tag : root.getList("blocks", Tag.TAG_COMPOUND)) {
            var entry = (CompoundTag) tag;
            var p = entry.getList("pos", Tag.TAG_INT);
            entries.put(new BlockPos(p.getInt(0), p.getInt(1), p.getInt(2)), entry);
        }
        return entries;
    }

    private static CompoundTag state(ListTag palette, CompoundTag cell) {
        return palette.getCompound(cell.getInt("state"));
    }

    private static boolean touchesSea(BlockPos pos, Map<BlockPos, CompoundTag> intact, ListTag palette) {
        for (var neighbour : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
            var cell = intact.get(neighbour);
            if (cell == null || state(palette, cell).getString("Name").equals("minecraft:water")) return true;
        }
        return false;
    }

    private static Set<BlockPos> connectedToBase(Set<BlockPos> solids) {
        Set<BlockPos> attached = new HashSet<>();
        var queue = new ArrayDeque<BlockPos>();
        for (var pos : solids) {
            if (pos.getY() <= 1) {
                attached.add(pos);
                queue.add(pos);
            }
        }
        while (!queue.isEmpty()) {
            var pos = queue.removeFirst();
            for (var direction : Direction.values()) {
                var neighbour = pos.relative(direction);
                if (solids.contains(neighbour) && attached.add(neighbour)) queue.add(neighbour);
            }
        }
        return attached;
    }

    private static Set<BlockPos> heavyDamage(Map<BlockPos, String> exterior, Set<BlockPos> attached,
            List<Breach> breaches, BiPredicate<BlockPos, String> protectedPart) {
        Set<BlockPos> openings = new HashSet<>();
        for (var entry : exterior.entrySet()) {
            var pos = entry.getKey();
            var material = entry.getValue();
            if (SHELL.contains(material) && !protectedPart.test(pos, material)
                    && breaches.stream().anyMatch(breach -> breach.contains(pos))) openings.add(pos);
        }
        // Trim just the pieces which lose their last face connection in this particular collapse.
        var remaining = new HashSet<>(attached);
        remaining.removeAll(openings);
        var stillAttached = connectedToBase(remaining);
        remaining.removeAll(stillAttached);
        for (var loose : remaining) {
            String material = exterior.get(loose);
            if (material == null || protectedPart.test(loose, material)) {
                throw new IllegalStateException("Unintended damage to a fixture or support at " + loose);
            }
        }
        openings.addAll(remaining);
        return openings;
    }

    private static void write(File directory, String name, CompoundTag restored, BiPredicate<BlockPos, String> damage)
            throws IOException {
        var root = restored.copy();
        var palette = root.getList("palette", Tag.TAG_COMPOUND);
        var cells = blocks(root);
        int water = -1;
        for (int i = 0; i < palette.size(); i++) {
            var s = palette.getCompound(i);
            if (s.getString("Name").equals("minecraft:water") && s.getCompound("Properties").getString("level").equals("0")) water = i;
        }
        if (water < 0) throw new IllegalStateException("Missing source water");
        Set<BlockPos> opened = new HashSet<>();
        for (var entry : cells.entrySet()) {
            var cell = entry.getValue();
            if (damage.test(entry.getKey(), state(palette, cell).getString("Name"))) {
                if (cell.contains("nbt") || entry.getKey().getY() <= 1) throw new IllegalStateException("Cut crossed the base or a block entity");
                cell.putInt("state", water);
                opened.add(entry.getKey());
            }
        }
        // A removed roof ledge can support a complete kelp stalk or both halves of tall grass.
        for (var hole : opened) {
            for (var p = hole.above(); cells.containsKey(p) && PLANTS.contains(state(palette, cells.get(p)).getString("Name")); p = p.above()) {
                cells.get(p).putInt("state", water);
            }
        }
        if (opened.isEmpty()) throw new IllegalStateException("Empty damage layout " + name);
        NbtIo.writeCompressed(root, new File(directory, name + ".nbt"));
        System.out.printf("%s: %d shell blocks opened%n", name, opened.size());
    }

    public static void main(String[] args) throws IOException {
        var dir = new File(args[0]);
        var intact = NbtIo.readCompressed(new File(dir, "intact.nbt"));
        var restored = NbtIo.readCompressed(new File(dir, "abandoned.nbt"));
        var intactPalette = intact.getList("palette", Tag.TAG_COMPOUND);
        var ruinPalette = restored.getList("palette", Tag.TAG_COMPOUND);
        var intactCells = blocks(intact);
        var ruinCells = blocks(restored);
        // Reclose the original four breaches before authoring alternatives. Keep the flooded rooms,
        // personal edits, sediment, fixtures and vegetation from the approved abandoned structure.
        for (var entry : intactCells.entrySet()) {
            var original = state(intactPalette, entry.getValue());
            var ruin = ruinCells.get(entry.getKey());
            if (ruin == null || !SHELL.contains(original.getString("Name"))
                    || !state(ruinPalette, ruin).getString("Name").equals("minecraft:water")) continue;
            int index = ruinPalette.indexOf(original);
            if (index < 0) throw new IllegalStateException("Missing shell state " + original);
            ruin.putInt("state", index);
        }
        write(dir, "abandoned_crown", restored, BuildResearchStationVariants::crown);
        write(dir, "abandoned_gallery", restored, BuildResearchStationVariants::gallery);
        write(dir, "abandoned_windows", restored, BuildResearchStationVariants::windows);
        Map<BlockPos, String> exterior = new HashMap<>();
        Set<BlockPos> solids = new HashSet<>();
        for (var entry : ruinCells.entrySet()) {
            var pos = entry.getKey();
            String block = state(ruinPalette, entry.getValue()).getString("Name");
            if (block.equals("minecraft:water") || block.equals("minecraft:air") || PLANTS.contains(block)) continue;
            solids.add(pos);
            if (pos.getY() >= 2 && (SHELL.contains(block) || block.equals("minecraft:sea_lantern"))
                    && touchesSea(pos, intactCells, intactPalette)) exterior.put(pos, block);
        }
        var attached = connectedToBase(solids);
        // Leave the south lamp on its short copper pier. In the stripped layout all main copper ribs survive.
        var shear = heavyDamage(exterior, attached, SHEAR, (p, block) -> p.getX() == 19 && p.getZ() == 27 && p.getY() <= 3);
        var ribcage = heavyDamage(exterior, attached, RIBCAGE, (p, block) -> block.equals("minecraft:oxidized_copper"));
        write(dir, "abandoned_shear", restored, (p, block) -> shear.contains(p));
        write(dir, "abandoned_ribcage", restored, (p, block) -> ribcage.contains(p));
    }
}
