package aquaticexpansion.worldgen.atlantis;

import aquaticexpansion.mixin.StructureTemplateAccess;
import aquaticexpansion.registry.ModBlocks;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.*;

final class ControlledBlocks {
    static void verifyDetachedCoral(ServerLevel level) {
        var chunks = new ArrayList<ChunkAccess>();
        for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
            chunks.add(new ProtoChunk(new ChunkPos(x, z), UpgradeData.EMPTY, level,
                    level.registryAccess().registryOrThrow(Registries.BIOME), null));
        }
        var region = new WorldGenRegion(level, chunks, ChunkStatus.FEATURES, 1);
        var catalog = AtlantisCatalog.current();
        var road = catalog.module("infrastructure/roads/straight");
        var template = level.getServer().getStructureManager().getOrCreate(road.id());
        var edge = ((StructureTemplateAccess)template).aquaticExpansion$getPalettes().get(0).blocks().stream()
                .filter(cell -> cell.pos().getY() == 0 && cell.state().blocksMotion())
                .max(java.util.Comparator.comparingInt(cell -> cell.pos().getX())).orElseThrow().pos();
        var origin = new BlockPos(15 - edge.getX(), 32, 4);
        var turn = net.minecraft.world.level.block.Rotation.NONE;
        var piece = new AtlantisPiece(level.getServer().getStructureManager(), road.at(origin, turn),
                null, catalog.loot, level.getSeed());
        var supports = new BlockPos(15, piece.getBoundingBox().maxY(), origin.getZ() + edge.getZ());
        var direction = net.minecraft.core.Direction.EAST;
        var coral = Blocks.BRAIN_CORAL_WALL_FAN.defaultBlockState()
                .setValue(net.minecraft.world.level.block.BaseCoralWallFanBlock.FACING, direction);
        var dryFan = Blocks.DEAD_FIRE_CORAL_FAN.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, false);
        var side = supports.east();
        var above = supports.above();
        var nearby = side.east(2);
        region.setBlock(supports, Blocks.BRAIN_CORAL_BLOCK.defaultBlockState(), 2);
        region.setBlock(side, coral, 2);
        region.setBlock(above, dryFan, 2);
        region.setBlock(nearby.west(), Blocks.BRAIN_CORAL_BLOCK.defaultBlockState(), 2);
        region.setBlock(nearby, coral, 2);
        SettlementAudit.check(coral.canSurvive(region, side) && dryFan.canSurvive(region, above)
                && coral.canSurvive(region, nearby), "coral regression fixture has valid supports");
        var clip = new BoundingBox(0, level.getMinBuildHeight(), 0, 15, level.getMaxBuildHeight() - 1, 15);
        piece.postProcess(region, level.structureManager(), level.getChunkSource().getGenerator(),
                RandomSource.create(42), clip, new ChunkPos(0, 0), origin);
        SettlementAudit.check(region.getBlockState(side).is(Blocks.WATER), "detached wet wall fan across chunk seam");
        SettlementAudit.check(region.getBlockState(above).isAir(), "detached dry floor fan above the module");
        SettlementAudit.check(region.getBlockState(nearby).equals(coral), "supported nearby wall fan changed");
        com.mojang.logging.LogUtils.getLogger().info("ATLANTIS_CORAL seam wall fan, dry floor fan and supported control passed");
    }

    static void verifyDetachedKelp(ServerLevel level) {
        var cp = new ChunkPos(0, 0);
        var chunk = new ProtoChunk(cp, UpgradeData.EMPTY, level, level.registryAccess().registryOrThrow(Registries.BIOME), null);
        var region = new WorldGenRegion(level, List.of(chunk), ChunkStatus.FEATURES, 0);
        var origin = new BlockPos(2, 32, 2);
        var catalog = AtlantisCatalog.current();
        var road = catalog.module("infrastructure/roads/straight");
        var generator = level.getChunkSource().getGenerator();
        var piece = new AtlantisPiece(level.getServer().getStructureManager(), road.at(origin, net.minecraft.world.level.block.Rotation.NONE),
                null, catalog.loot, level.getSeed());
        var root = ((StructureTemplateAccess)piece.template()).aquaticExpansion$getPalettes().get(0).blocks().stream()
                .filter(cell -> cell.pos().getY() == 0 && cell.state().blocksMotion())
                .findFirst().orElseThrow().pos().offset(origin);
        var outside = new BlockPos(15, 32, 15);
        var grass = new BlockPos(3, piece.getBoundingBox().maxY(), 6);
        var lower = Blocks.TALL_SEAGRASS.defaultBlockState();
        var upper = lower.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
        chunk.setBlockState(grass, Blocks.SAND.defaultBlockState(), false);
        chunk.setBlockState(grass.above(), Blocks.SEAGRASS.defaultBlockState(), false);
        for (var base : List.of(grass.east(), grass.east(2), grass.east(3))) {
            chunk.setBlockState(base, Blocks.SAND.defaultBlockState(), false);
            chunk.setBlockState(base.above(), lower, false);
            chunk.setBlockState(base.above(2), upper, false);
        }
        // Let one pair straddle the cleared height, and one stand next to the road.
        chunk.setBlockState(grass.east(2).below(), Blocks.SAND.defaultBlockState(), false);
        chunk.setBlockState(grass.east(2), lower, false);
        chunk.setBlockState(grass.east(2).above(), upper, false);
        chunk.setBlockState(grass.east(2).above(2), Blocks.WATER.defaultBlockState(), false);
        var kept = new BlockPos(7, origin.getY()+1, 8);
        chunk.setBlockState(kept.below(), Blocks.SAND.defaultBlockState(), false);
        chunk.setBlockState(kept, lower, false);
        chunk.setBlockState(kept.above(), upper, false);
        int tip = piece.getBoundingBox().maxY() + 5;
        for (var column : List.of(root, outside)) {
            chunk.setBlockState(column.below(), Blocks.SAND.defaultBlockState(), false);
            for (int y = origin.getY(); y < tip; y++) {
                chunk.setBlockState(column.atY(y), Blocks.KELP_PLANT.defaultBlockState(), false);
            }
            chunk.setBlockState(column.atY(tip), Blocks.KELP.defaultBlockState(), false);
            chunk.setBlockState(column.atY(tip + 1), Blocks.WATER.defaultBlockState(), false);
        }
        SettlementAudit.check(region.getBlockState(root).canSurvive(region, root), "rooted test kelp");
        SettlementAudit.check(!piece.getBoundingBox().isInside(outside), "unrelated kelp must be outside the module");
        var clip = new BoundingBox(0, level.getMinBuildHeight(), 0, 15, level.getMaxBuildHeight() - 1, 15);
        piece.postProcess(region, level.structureManager(), generator, RandomSource.create(42), clip, cp, origin);
        for (var pos : List.of(grass.above(), grass.east().above(), grass.east().above(2), grass.east(2).above()))
            SettlementAudit.check(region.getBlockState(pos).is(Blocks.WATER), "floating grass at " + pos);
        SettlementAudit.check(region.getBlockState(kept).equals(lower) && region.getBlockState(kept.above()).equals(upper),
                "rooted tall grass next to road lost");
        for (int y = piece.getBoundingBox().maxY() + 1; y <= tip; y++) {
            SettlementAudit.check(region.getBlockState(root.atY(y)).is(Blocks.WATER), "detached kelp at " + root.atY(y));
            SettlementAudit.check(region.getBlockState(outside.atY(y)).is(y == tip ? Blocks.KELP : Blocks.KELP_PLANT),
                    "unrelated kelp changed at " + outside.atY(y));
        }
        com.mojang.logging.LogUtils.getLogger().info("ATLANTIS_KELP clipped road leaves source water through Y={}, preserves rooted kelp", tip);
    }

    static List<Long> chunks(JsonObject row) {
        var chunks=new TreeSet<Long>();
        for (var e:row.getAsJsonArray("pieces")) {
            var b=e.getAsJsonObject().getAsJsonArray("bounds");
            for (int x=b.get(0).getAsInt()>>4;x<=b.get(3).getAsInt()>>4;x++)
                for (int z=b.get(2).getAsInt()>>4;z<=b.get(5).getAsInt()>>4;z++) chunks.add(ChunkPos.asLong(x,z));
        }
        return new ArrayList<>(chunks);
    }

    static void verify(ServerLevel level, SettlementAudit.Ocean ocean, Structure.GenerationContext ctx, ChunkPos pos,
                       List<StructurePiece> pieces, JsonObject result) {
        var original=new StructureStart(SettlementAudit.structure(level),pos,0,new PiecesContainer(pieces));
        var serialization=StructurePieceSerializationContext.fromLevel(level);
        var persisted=original.createTag(serialization,pos);
        var loaded=StructureStart.loadStaticStart(serialization,persisted,level.getSeed());
        SettlementAudit.check(loaded!=null && persisted.equals(loaded.createTag(serialization,pos)),"piece NBT round trip");
        var regions=new HashMap<Long,WorldGenRegion>();
        long start=System.nanoTime();
        for (long key:chunks(result)) {
            var cp=new ChunkPos(key);
            var chunk=new ProtoChunk(cp,UpgradeData.EMPTY,level,level.registryAccess().registryOrThrow(Registries.BIOME),null);
            var region=new WorldGenRegion(level,List.of(chunk),ChunkStatus.FEATURES,0);
            var p=new BlockPos.MutableBlockPos();
            for (int x=cp.getMinBlockX();x<=cp.getMaxBlockX();x++) for (int z=cp.getMinBlockZ();z<=cp.getMaxBlockZ();z++) {
                int bed=ocean.bed(x,z);
                for (int y=bed-4;y<=bed;y++) chunk.setBlockState(p.set(x,y,z),Blocks.SAND.defaultBlockState(),false);
                for (int y=bed+1;y<63;y++) chunk.setBlockState(p.set(x,y,z),Blocks.WATER.defaultBlockState(),false);
            }
            var bounds=new BoundingBox(cp.getMinBlockX(),level.getMinBuildHeight(),cp.getMinBlockZ(),cp.getMaxBlockX(),level.getMaxBuildHeight()-1,cp.getMaxBlockZ());
            loaded.placeInChunk(region,level.structureManager(),ocean,RandomSource.create(key),bounds,cp);regions.put(key,region);
        }
        result.addProperty("fixture_and_placement_ms",(System.nanoTime()-start)/1_000_000);
        int blocks=0, waterlogged=0, entities=0, piers=0;
        for (var piece:loaded.getPieces()) {
            var t=(AtlantisPiece)piece;
            var loot=AtlantisLoot.load(t.createTag(serialization));
            for (var cell:((StructureTemplateAccess)t.template()).aquaticExpansion$getPalettes().get(0).blocks()) {
                var at=t.templatePosition().offset(cell.pos().rotate(t.getRotation()));
                var region=regions.get(new ChunkPos(at).toLong());
                var state=region.getBlockState(at);var expected=cell.state().rotate(t.getRotation());
                if (expected.hasProperty(BlockStateProperties.WATERLOGGED)) {
                    boolean wet=at.getY()<63 && (!expected.hasProperty(BlockStateProperties.SLAB_TYPE) || expected.getValue(BlockStateProperties.SLAB_TYPE)!=SlabType.DOUBLE);
                    expected=expected.setValue(BlockStateProperties.WATERLOGGED,wet);
                    if (wet) waterlogged++;
                }
                SettlementAudit.check(state.equals(expected),"Wrong state "+at+" "+state+" / "+expected);
                if (cell.nbt()!=null) {
                    var be=region.getBlockEntity(at);
                    var data=checkContainer(be,loot,cell.pos(),at);
                    SettlementAudit.check(!cell.nbt().contains("sherds") ||
                            data.get("sherds").equals(cell.nbt().get("sherds")),"pot "+at);
                    entities++;
                }
                if (cell.pos().getY()==0 && state.blocksMotion()) {
                    int bed=ocean.bed(at.getX(),at.getZ());
                    for (int y=bed+1;y<at.getY();y++) {
                        SettlementAudit.check(region.getBlockState(at.atY(y)).is(ModBlocks.WHITE_SANDSTONE.get()),"floating "+at);piers++;
                    }
                    SettlementAudit.check(region.getBlockState(at.atY(bed-5)).isAir(),"filled underground cavity "+at);
                }
                blocks++;
            }
            var module=AtlantisCatalog.current().module(t.createTag(serialization).getString("Template").split("atlantis/")[1]);
            for (var door:module.entrances()) {
                var floor=door.transform(t.templatePosition(),t.getRotation()).floor();
                var region=regions.get(new ChunkPos(floor).toLong());
                SettlementAudit.check(region.getBlockState(floor.above()).is(Blocks.WATER) &&
                        region.getBlockState(floor.above(2)).is(Blocks.WATER),"closed door "+floor);
            }
        }
        result.addProperty("blocks",blocks);result.addProperty("waterlogged",waterlogged);
        result.addProperty("block_entities",entities);result.addProperty("footing",piers);
    }

    static net.minecraft.nbt.CompoundTag checkContainer(BlockEntity be,List<AtlantisLoot.Chest> loot,BlockPos local,BlockPos at) {
        SettlementAudit.check(be!=null,"lost container "+at);
        var data=be.saveWithoutMetadata();
        var wanted=loot.stream().filter(chest->chest.local().equals(local)).findFirst().orElse(null);
        if (wanted==null) {
            SettlementAudit.check(!data.contains("LootTable") && (!(be instanceof Container c) || c.isEmpty()),"decoration initialized "+at);
        } else {
            SettlementAudit.check(data.getString("LootTable").equals(wanted.table().toString()) &&
                    data.getLong("LootTableSeed")==wanted.seed() && !data.contains("Items"),"wrong deferred loot "+at+" "+data);
        }
        return data;
    }
}
