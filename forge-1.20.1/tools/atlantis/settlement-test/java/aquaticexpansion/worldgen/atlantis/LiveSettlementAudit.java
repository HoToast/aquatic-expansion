package aquaticexpansion.worldgen.atlantis;

import aquaticexpansion.mixin.StructureTemplateAccess;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.Vec3;

final class LiveSettlementAudit {
    private static List<Long> requestFromEdge(ServerLevel level,List<Long> approach) {
        var times=new ArrayList<Long>();
        for (int i=0;i<approach.size();i+=4) {
            var requests=new ArrayList<CompletableFuture<Long>>();
            for (long key:approach.subList(i,Math.min(i+4,approach.size()))) {
                var pos=new ChunkPos(key);long start=System.nanoTime();
                requests.add(level.getChunkSource().getChunkFuture(pos.x,pos.z,ChunkStatus.FULL,true).thenApply(result->{
                    SettlementAudit.check(result.left().isPresent(),"chunk request failed "+pos);
                    return (System.nanoTime()-start)/1_000_000;
                }));
            }
            for (var request:requests) times.add(request.join());
        }
        return times;
    }

    private static void twoApproaches(ServerLevel level,List<Long> chunks,JsonArray times) {
        var west=new ArrayList<>(chunks);
        west.sort(Comparator.<Long>comparingInt(k->new ChunkPos(k).x).thenComparingInt(k->new ChunkPos(k).z));
        var east=new ArrayList<>(west);Collections.reverse(east);
        int n=Math.min(west.size(),(west.size()+1)/2+2);
        var first=CompletableFuture.supplyAsync(()->requestFromEdge(level,west.subList(0,n)));
        var second=CompletableFuture.supplyAsync(()->requestFromEdge(level,east.subList(0,n)));
        var both=CompletableFuture.allOf(first,second);
        // We run inside the test tick. After its time budget expires the server loop no longer
        // polls chunk work, so pump the chunk executor itself, as a synchronous vanilla load does.
        long deadline=System.nanoTime()+180_000_000_000L;
        while (!both.isDone()) {
            SettlementAudit.check(System.nanoTime()<deadline,"Two exploration paths timed out");
            if (!level.getChunkSource().pollTask()) java.util.concurrent.locks.LockSupport.parkNanos(100_000L);
        }
        both.join();
        first.join().forEach(times::add);second.join().forEach(times::add);
    }

    private static List<JsonObject> examples(JsonArray rows) {
        var buckets=new ArrayList<List<JsonObject>>();
        for (var scale:AtlantisPlanner.Scale.values()) {
            var bucket=new ArrayList<JsonObject>();
            for (var v:rows) if (v.getAsJsonObject().get("scale").getAsString().equals(scale.name())) bucket.add(v.getAsJsonObject());
            buckets.add(bucket);
        }
        var extraLarge = largestExtraLarge(rows);
        List<JsonObject> best=List.of();int score=-1;
        for (var a:buckets.get(0)) for (var b:buckets.get(1)) for (var c:buckets.get(2)) {
            var group=List.of(a,b,c,extraLarge);
            int value=(int)group.stream().map(j->j.get("biome").getAsString()).distinct().count()*100+c.get("spent").getAsInt();
            if (value>score) {score=value;best=group;}
        }
        return best;
    }

    private static JsonObject largestExtraLarge(JsonArray rows) {
        JsonObject best = null;
        for (var value : rows) {
            var row = value.getAsJsonObject();
            if (row.get("scale").getAsString().equals(AtlantisPlanner.Scale.EXTRA_LARGE.name())
                    && (best == null || row.get("spent").getAsInt() > best.get("spent").getAsInt())) best = row;
        }
        SettlementAudit.check(best != null, "No natural extra-large settlement in discovery results");
        return best;
    }

    static void check(ServerLevel level,String mode,Path dir) throws Exception {
        long seed=level.getSeed();
        var discovery=JsonParser.parseString(Files.readString(dir.resolve(seed+"-discovery.json"))).getAsJsonObject();
        var rows = discovery.getAsJsonArray("settlements");
        var selected = switch (mode) {
            case "extra_large_full" -> List.of(largestExtraLarge(rows));
            case "warm_reef" -> List.of(java.util.stream.StreamSupport.stream(rows.spliterator(), false)
                    .map(element -> element.getAsJsonObject())
                    .filter(row -> row.get("biome").getAsString().equals("minecraft:warm_ocean"))
                    .findFirst().orElseThrow());
            default -> examples(rows);
        };
        var registry=SettlementAudit.structure(level);
        var serialization=StructurePieceSerializationContext.fromLevel(level);
        var names=new HashMap<String,JsonObject>();
        var id=ResourceLocation.parse("aquatic_expansion:atlantis/template_catalog.json");
        try (var reader=level.getServer().getResourceManager().getResourceOrThrow(id).openAsReader()) {
            for (var r:JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("templates")) {
                var row=r.getAsJsonObject();names.put(row.get("id").getAsString(),row);
            }
        }
        var checks=new JsonArray();
        for (var expected:selected) {
            var coord=expected.getAsJsonArray("chunk");var at=new ChunkPos(coord.get(0).getAsInt(),coord.get(1).getAsInt());
            var chunks=ControlledBlocks.chunks(expected);
            if (mode.equals("reverse")) Collections.reverse(chunks);
            long start=System.nanoTime();
            var times=new JsonArray();
            if (mode.equals("concurrent")) twoApproaches(level,chunks,times);
            else for (long packed:chunks) {
                long before=System.nanoTime();var cp=new ChunkPos(packed);
                level.getChunkSource().getChunk(cp.x,cp.z,ChunkStatus.FULL,true);
                times.add((System.nanoTime()-before)/1_000_000);
            }
            long total=(System.nanoTime()-start)/1_000_000;
            var built=level.getChunk(at.x,at.z).getStartForStructure(registry);
            SettlementAudit.check(built!=null && built.isValid(),"Normal world has no start at "+at);
            var row=SettlementAudit.describe(level,at,built.getPieces());
            SettlementAudit.check(row.get("pieces").equals(expected.get("pieces")),"Natural structure changed: "+at);
            var digest=MessageDigest.getInstance("SHA-256");
            int grass=0,above=0,ornaments=0,ornamentFeet=0,ornamentGaps=0;
            int examined=0,waterlogged=0,fixtures=0,wetMarkers=0,bridged=0,feet=0,vegetatedWater=0,kelpSegments=0,coralPlants=0;
            var decoration=new HashSet<String>();
            for (var piece:built.getPieces()) {
                var t=(AtlantisPiece)piece; var tag=t.createTag(serialization);
                grass += verifyGrass(level, piece.getBoundingBox());
                kelpSegments += verifyKelp(level, piece.getBoundingBox());
                if (mode.equals("warm_reef")) coralPlants += verifyCoral(level, piece.getBoundingBox());
                var loot=AtlantisLoot.load(tag);
                var data=names.get(tag.getString("Template"));
                if (t.isDecoration()) {
                    ornaments++;
                    SettlementAudit.check(loot.isEmpty(), "extra loot in decorative plot");
                }
                for (var cell:((StructureTemplateAccess)t.template()).aquaticExpansion$getPalettes().get(0).blocks()) {
                    var pos=t.templatePosition().offset(cell.pos().rotate(t.getRotation()));
                    SettlementAudit.check(piece.getBoundingBox().isInside(pos), "outside structure bounds " + pos);
                    if (pos.getY()>=level.getSeaLevel()) above++;
                    var actual=level.getBlockState(pos);var want=cell.state().rotate(t.getRotation());
                    if (want.is(Blocks.WATER) && pos.getY()>=level.getSeaLevel()) want=Blocks.AIR.defaultBlockState();
                    // Neighbouring vanilla decorators can grow seagrass in authored source-water
                    // cells. It preserves both the fluid and the swimmer's passage.
                    boolean plantInWater=want.is(Blocks.WATER) && actual.getFluidState().is(FluidTags.WATER)
                            && actual.getFluidState().isSource() && !actual.is(Blocks.WATER)
                            && actual.getCollisionShape(level,pos).isEmpty();
                    SettlementAudit.check((actual.is(want.getBlock()) || plantInWater) && (pos.getY()<level.getSeaLevel() || actual.getFluidState().isEmpty()),
                            "Natural block "+tag.getString("Template")+" "+pos+" "+actual+" expected "+want);
                    if (plantInWater) vegetatedWater++;
                    if (want.hasProperty(BlockStateProperties.WATERLOGGED)) {
                        boolean wet=pos.getY()<level.getSeaLevel() && (!want.hasProperty(BlockStateProperties.SLAB_TYPE) || want.getValue(BlockStateProperties.SLAB_TYPE)!=SlabType.DOUBLE);
                        SettlementAudit.check(actual.getValue(BlockStateProperties.WATERLOGGED)==wet,"incorrect waterlogging "+pos);
                        if (wet) waterlogged++;
                    }
                    digest.update((plantInWater?want:actual).toString().getBytes(StandardCharsets.UTF_8));
                    if (cell.nbt()!=null) {
                        var saved=ControlledBlocks.checkContainer(level.getBlockEntity(pos),loot,cell.pos(),pos);
                        SettlementAudit.check(!cell.nbt().contains("sherds") ||
                                cell.nbt().get("sherds").equals(saved.get("sherds")),"changed pot "+pos);
                        digest.update(saved.toString().getBytes(StandardCharsets.UTF_8));fixtures++;
                    }
                    if (cell.pos().getY()==0 && want.blocksMotion()) {
                        if (t.isDecoration()) ornamentFeet++;
                        if (!level.getBlockState(pos.below()).blocksMotion()) {
                            bridged++;
                            if (t.isDecoration()) ornamentGaps++;
                        }
                        feet++;
                        if ((pos.getX()&3)==0 && (pos.getZ()&3)==0)
                            SettlementAudit.check(level.getBiome(pos).is(AtlantisSeabed.BIOMES),"wrong live biome "+pos);
                    }
                    examined++;
                }
                for (var lm:data.getAsJsonArray("landmarks")) {
                    var loc=lm.getAsJsonObject().getAsJsonArray("feet");
                    var p=t.templatePosition().offset(new BlockPos(loc.get(0).getAsInt(),loc.get(1).getAsInt(),loc.get(2).getAsInt()).rotate(t.getRotation()));
                    SettlementAudit.check(p.getY()<level.getSeaLevel() ? level.getBlockState(p).getFluidState().is(FluidTags.WATER) : level.getBlockState(p).isAir(),
                            "dry/buried "+tag.getString("Template")+" "+p+" "+level.getBlockState(p));
                    wetMarkers++;
                }
                var module=AtlantisCatalog.current().module(tag.getString("Template").split("atlantis/")[1]);
                var door=module.entrances().get(0).transform(t.templatePosition(),t.getRotation()).floor();
                var lower = level.getBlockState(door.above());
                var upper = level.getBlockState(door.above(2));
                SettlementAudit.check(lower.getFluidState().is(FluidTags.WATER) && upper.getFluidState().is(FluidTags.WATER),
                        "blocked front door " + module.id() + " " + door + " " + lower + " / " + upper);
            }
            com.mojang.logging.LogUtils.getLogger().info("ATLANTIS_KELP natural site {} supported kelp blocks={}", at, kelpSegments);
            if (mode.equals("warm_reef")) {
                com.mojang.logging.LogUtils.getLogger().info("ATLANTIS_CORAL natural site {} supported attachments={} detached=0", at, coralPlants);
            }
            // Count surviving reef near the occupied plots as a witness for the warm-ocean case.
            var bounds=built.getBoundingBox();
            if (expected.get("biome").getAsString().equals("minecraft:warm_ocean")) {
                for (long packed:chunks) {
                    var cp=new ChunkPos(packed);
                    for (int x=cp.getMinBlockX();x<=cp.getMaxBlockX();x+=2) for (int z=cp.getMinBlockZ();z<=cp.getMaxBlockZ();z+=2) {
                        for (int y=20;y<level.getSeaLevel();y++) {
                            var state=level.getBlockState(new BlockPos(x,y,z));
                            if (state.is(BlockTags.CORAL_BLOCKS)||state.is(BlockTags.CORALS)) decoration.add(state.getBlock().toString());
                        }
                    }
                }
            }
            var source=level.getServer().createCommandSourceStack().withPosition(Vec3.atCenterOf(at.getWorldPosition()));
            level.getServer().getCommands().getDispatcher().execute("locate structure aquatic_expansion:atlantis_ruins",source);
            row.addProperty("biome",expected.get("biome").getAsString());row.addProperty("chunks",chunks.size());
            row.addProperty("full_chunk_ms",total);row.add("chunk_ms",times);row.addProperty("examined_blocks",examined);
            row.addProperty("waterlogged",waterlogged);row.addProperty("block_entities",fixtures);row.addProperty("wet_landmarks",wetMarkers);
            row.addProperty("vegetated_source_water",vegetatedWater);
            row.addProperty("supported_grass",grass);
            LogUtils.getLogger().info("ATLANTIS_GRASS {} supported={} detached=0",at,grass);
            row.addProperty("above_sea",above);
            row.addProperty("ornaments",ornaments);
            row.addProperty("ornament_feet",ornamentFeet);
            row.addProperty("ornament_gaps",ornamentGaps);
            com.mojang.logging.LogUtils.getLogger().info("ATLANTIS_HEIGHT {} dry={} ornaments={} footings={} gaps={}",at,above,ornaments,ornamentFeet,ornamentGaps);
            row.addProperty("foundation_columns",feet);row.addProperty("open_under_floor",bridged);
            row.addProperty("sha256",HexFormat.of().formatHex(digest.digest()));row.add("reef_blocks",SettlementAudit.JSON.toJsonTree(decoration));
            checks.add(row);
            if (mode.equals("reverse") || mode.equals("concurrent") || mode.equals("reload")) {
                var prior=JsonParser.parseString(Files.readString(dir.resolve(seed+"-full.json"))).getAsJsonArray();
                var old=prior.get(checks.size()-1).getAsJsonObject();
                SettlementAudit.check(row.get("sha256").equals(old.get("sha256")) && row.get("pieces").equals(old.get("pieces")),"Persistence/order mismatch "+at);
            }
            LogUtils.getLogger().info("ATLANTIS_LIVE {} seed={} {} {} chunks={} ms={} blocks={} bridged={}/{}",mode,seed,at,row.get("scale"),chunks.size(),total,examined,bridged,feet);
        }
        Files.writeString(dir.resolve(seed+"-"+mode+".json"),SettlementAudit.JSON.toJson(checks));
    }

    private static int verifyGrass(ServerLevel level, net.minecraft.world.level.levelgen.structure.BoundingBox box) {
        int count = 0;
        var pos = new BlockPos.MutableBlockPos();
        for (int x=box.minX(); x<=box.maxX(); x++) for (int z=box.minZ(); z<=box.maxZ(); z++)
            for (int y=box.minY(); y<level.getSeaLevel(); y++) {
                var state=level.getBlockState(pos.set(x,y,z));
                if (!state.is(Blocks.SEAGRASS) && !state.is(Blocks.TALL_SEAGRASS)) continue;
                SettlementAudit.check(state.canSurvive(level,pos),"floating grass " + pos + " " + state);
                if (state.is(Blocks.TALL_SEAGRASS) && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)
                        == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) {
                    var top=level.getBlockState(pos.above());
                    SettlementAudit.check(top.is(Blocks.TALL_SEAGRASS) && top.canSurvive(level,pos.above()),
                            "broken tall grass at " + pos);
                }
                count++;
            }
        return count;
    }

    private static int verifyKelp(ServerLevel level, net.minecraft.world.level.levelgen.structure.BoundingBox box) {
        var pos = new BlockPos.MutableBlockPos();
        int checked = 0;
        for (int x = box.minX(); x <= box.maxX(); x++) for (int z = box.minZ(); z <= box.maxZ(); z++) {
            for (int y = Math.max(box.minY(), level.getMinBuildHeight() + 1); y < level.getSeaLevel(); y++) {
                var plant = level.getBlockState(pos.set(x, y, z));
                if (!plant.is(Blocks.KELP) && !plant.is(Blocks.KELP_PLANT)) continue;
                SettlementAudit.check(plant.canSurvive(level, pos), "detached natural kelp at " + pos);
                checked++;
            }
        }
        return checked;
    }

    private static int verifyCoral(ServerLevel level, net.minecraft.world.level.levelgen.structure.BoundingBox box) {
        var pos = new BlockPos.MutableBlockPos();
        int checked = 0;
        for (int x = box.minX() - 1; x <= box.maxX() + 1; x++) {
            for (int z = box.minZ() - 1; z <= box.maxZ() + 1; z++) {
                for (int y = box.minY(); y <= Math.min(box.maxY() + 1, level.getSeaLevel() - 1); y++) {
                    var plant = level.getBlockState(pos.set(x, y, z));
                    if (!(plant.getBlock() instanceof net.minecraft.world.level.block.BaseCoralPlantTypeBlock)) continue;
                    var support = plant.getBlock() instanceof net.minecraft.world.level.block.BaseCoralWallFanBlock
                            ? pos.relative(plant.getValue(net.minecraft.world.level.block.BaseCoralWallFanBlock.FACING).getOpposite())
                            : pos.below();
                    if (!box.isInside(support)) continue;
                    SettlementAudit.check(plant.canSurvive(level, pos), "detached natural coral " + plant + " at " + pos);
                    checked++;
                }
            }
        }
        return checked;
    }
}
