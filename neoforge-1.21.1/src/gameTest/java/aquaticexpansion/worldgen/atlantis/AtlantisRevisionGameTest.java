package aquaticexpansion.worldgen.atlantis;

import aquaticexpansion.AquaticExpansion;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureCheck;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AtlantisRevisionGameTest {
    private static final String KEY = "AETemplateRevision";
    private static final Map<String, Integer> OLD = Map.of("medium/stoa", 10, "medium/bouleuterion", 13,
            "large/temple", 22, "large/palace", 14, "large/amphitheatre", 11);

    private static CompoundTag beforeRevisions(CompoundTag saved, int height) {
        var tag = saved.copy();
        tag.remove(KEY);
        int[] bounds = tag.getIntArray("BB");
        bounds[4] = tag.getInt("TPY") + height - 1;
        tag.putIntArray("BB", bounds);
        return tag;
    }

    @GameTest(template = "sea_platinum_test", batch = "atlantis_revisions")
    public static void templateRevisionRoundTrip(GameTestHelper test) throws Exception {
        var level = test.getLevel();
        var manager = level.getStructureManager();
        var context = StructurePieceSerializationContext.fromLevel(level);
        var catalog = AtlantisCatalog.current();
        // Produced by the 2.2.1 release sources, before the height change or the revision field.
        var samples = new java.util.HashMap<String, CompoundTag>();
        var fixture = ResourceLocation.parse("aquatic_expansion:qa/atlantis_221.snbt");
        try (var stream = level.getServer().getResourceManager().getResourceOrThrow(fixture).open()) {
            var root = TagParser.parseTag(new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            for (var element : root.getList("Pieces", Tag.TAG_COMPOUND)) {
                var old = (CompoundTag) element;
                samples.put(old.getString("Template") + "/" + old.getString("Rot"), old);
            }
        }
        int checked = 0, legacy = 0;
        for (var entry : catalog.modules.entrySet()) for (var rotation : Rotation.values()) {
            String name = entry.getKey();
            var module = entry.getValue();
            var lot = module.at(new BlockPos(-21, 37, 93), rotation);
            var plan = new AtlantisPlanner.Plan(AtlantisPlanner.Scale.LARGE, 40, 37, List.of(lot));
            var piece = new AtlantisPiece(manager, lot, plan, catalog.loot, 42);
            var tag = piece.createTag(context);
            int revision = OLD.containsKey(name) ? 2 : 1;
            test.assertTrue(tag.getInt(KEY) == revision && piece.template().getSize().equals(module.size()),
                    "Wrong current template " + name);
            if (rotation == Rotation.NONE) System.out.println("AE_TEMPLATE|" + name + "|" + tag.getInt(KEY));
            var baseline = tag.copy();
            baseline.remove(KEY);
            for (var source : List.of(tag, baseline)) {
                var restored = new AtlantisPiece(manager, source);
                test.assertTrue(restored.available() && restored.template() == piece.template()
                        && restored.createTag(context).equals(tag), "Current round trip " + name + rotation);
            }
            checked++;
            if (revision == 1) continue;
            var archive = manager.get(ResourceLocation.parse("aquatic_expansion:atlantis_history/r1/" + name)).orElseThrow();
            var original = samples.remove(module.id() + "/" + rotation.name());
            test.assertTrue(original != null && !original.contains(KEY), "Missing original tag " + name + rotation);
            var expected = original.copy();
            expected.putInt(KEY, 1);
            var restored = new AtlantisPiece(manager, original.copy());
            test.assertTrue(restored.template() == archive && archive.getSize().getY() == OLD.get(name)
                    && restored.createTag(context).equals(expected), "Legacy round trip " + name + rotation);
            var tagged = tag.copy();
            tagged.putInt(KEY, 1);
            test.assertTrue(new AtlantisPiece(manager, tagged).template() == archive, "Explicit revision must win");
            if (name.equals("medium/stoa") && rotation == Rotation.NONE) {
                var future = tag.copy();
                future.putInt(KEY, 999);
                var missing = new AtlantisPiece(manager, future);
                test.assertTrue(!missing.available() && missing.createTag(context).equals(future), "Unknown revision overwritten");
            }
            if (legacy == 0) checkSavedStructureId(test, restored);
            legacy++;
        }
        test.assertTrue(legacy == 20 && samples.isEmpty(), "Missing historic building");
        System.out.println("AE_REVISIONS current=" + checked + " legacy=" + legacy);
        test.succeed();
    }

    private static void checkSavedStructureId(GameTestHelper test, AtlantisPiece piece) {
        var level = test.getLevel();
        var access = level.registryAccess();
        var id = ResourceLocation.parse("aquatic_expansion:sunken_polis");
        String legacy = "aquatic_expansion:atlantis_ruins";
        var registry = access.registryOrThrow(Registries.STRUCTURE);
        var structure = registry.get(id);
        var set = access.registryOrThrow(Registries.STRUCTURE_SET).get(id);
        test.assertTrue(structure instanceof AtlantisStructure && registry.get(ResourceLocation.parse(legacy)) == null
                && id.equals(BuiltInRegistries.STRUCTURE_TYPE.getKey(structure.type()))
                && set != null && set.structures().size() == 1 && set.structures().get(0).structure().value() == structure,
                "Wrong Sunken Polis registry or placement");

        // Serialize an isolated protochunk with an archived piece, then reproduce the old on-disk keys.
        var pos = new ChunkPos(piece.getBoundingBox().getCenter());
        var chunk = new ProtoChunk(pos, UpgradeData.EMPTY, level, access.registryOrThrow(Registries.BIOME), null);
        chunk.setStartForStructure(structure, new StructureStart(structure, pos, 1, new PiecesContainer(List.of(piece))));
        chunk.addReferenceForStructure(structure, pos.toLong());
        var original = ChunkSerializer.write(level, chunk);
        var sample = original.copy();
        var starts = sample.getCompound("structures").getCompound("starts");
        var refs = sample.getCompound("structures").getCompound("References");
        var start = starts.getCompound(id.toString());
        start.putString("id", legacy);
        starts.put(legacy, start);
        starts.remove(id.toString());
        refs.putLongArray(legacy, refs.getLongArray(id.toString()));
        refs.remove(id.toString());

        // Exercise the partial NBT scan used by /locate without loading or generating a world chunk.
        var generator = level.getChunkSource().getGenerator();
        var check = new StructureCheck((where, visitor) -> {
            sample.copy().acceptAsRoot(visitor);
            return CompletableFuture.completedFuture(null);
        }, access, level.getStructureManager(), level.dimension(), generator, level.getChunkSource().randomState(),
                level, generator.getBiomeSource(), level.getSeed(), level.getServer().getFixerUpper());
        test.assertTrue(check.checkStart(pos, structure, set.placement(), false) == StructureCheckResult.START_PRESENT,
                "Unloaded legacy start not found");

        var storage = new RegionStorageInfo("test", level.dimension(), "chunk");
        var loaded = ChunkSerializer.read(level, level.getPoiManager(), storage, pos, sample);
        var saved = ChunkSerializer.write(level, loaded);
        test.assertTrue(original.getCompound("structures").equals(saved.getCompound("structures")),
                "Structure key migration changed the saved pieces or references");
        var reloaded = ChunkSerializer.read(level, level.getPoiManager(), storage, pos, saved);
        test.assertTrue(reloaded.getStartForStructure(structure).isValid()
                && reloaded.getReferencesForStructure(structure).contains(pos.toLong()), "Lost Sunken Polis on reload");
        System.out.println("AE_SUNKEN_POLIS registry, index, chunk migration and reload passed");
    }

    @GameTest(template = "sea_platinum_test", batch = "atlantis_slices", timeoutTicks = 200)
    public static void reloadBetweenRealChunkSlices(GameTestHelper test) {
        var level = test.getLevel();
        var manager = level.getStructureManager();
        var context = StructurePieceSerializationContext.fromLevel(level);
        var catalog = AtlantisCatalog.current();
        int boundary = new ChunkPos(test.absolutePos(BlockPos.ZERO)).getMiddleBlockX() + 8;
        int z = test.absolutePos(BlockPos.ZERO).getZ();
        // A flat test world and a terrain world have different rock heights. Use an empty
        // slice above both, then remove the test blocks before the next building.
        int y = level.getMaxBuildHeight() - 42;
        for (var entry : OLD.entrySet()) {
            var module = catalog.module(entry.getKey());
            var origin = new BlockPos(boundary - module.size().getX() / 2, y, z);
            var lot = module.at(origin, Rotation.NONE);
            var current = new AtlantisPiece(manager, lot, null, catalog.loot, 42);
            var saved = beforeRevisions(current.createTag(context), entry.getValue());
            var first = new AtlantisPiece(manager, saved);
            var box = first.getBoundingBox();
            var end = origin.offset(module.size()).offset(-1, -1, -1);
            for (var pos : BlockPos.betweenClosed(origin, end)) {
                if (!level.getBlockState(pos).isAir()) test.fail("Occupied test site " + pos);
            }
            try {
                var restored = first;
                int left = 0, right = 0, upper = 0;
                for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
                    if (x == (boundary >> 4)) restored = new AtlantisPiece(manager, first.createTag(context));
                    for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                        var chunk = new ChunkPos(x, cz);
                        level.getChunk(x, cz);
                        var clip = new BoundingBox(chunk.getMinBlockX(), y - 8, chunk.getMinBlockZ(),
                                chunk.getMaxBlockX(), y + module.size().getY(), chunk.getMaxBlockZ());
                        restored.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(),
                                RandomSource.create(chunk.toLong()), clip, chunk, origin);
                    }
                }
                for (var pos : BlockPos.betweenClosed(origin, end)) {
                    if (!level.getBlockState(pos).blocksMotion()) continue;
                    if (pos.getY() >= y + entry.getValue()) upper++;
                    if (pos.getX() < boundary) left++; else right++;
                }
                test.assertTrue(left > 0 && right > 0 && upper == 0 && restored != first
                        && restored.template() == first.template(), "Changed roof across chunk edge: " + entry.getKey());
                System.out.println("AE_SLICES " + entry.getKey() + " left=" + left + " right=" + right + " aboveOldRoof=" + upper);
            } finally {
                for (var pos : BlockPos.betweenClosed(origin, end)) {
                    if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18);
                }
            }
        }
        test.succeed();
    }
}
