package aquaticexpansion.qa;

import aquaticexpansion.mixin.StructureTemplateAccess;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

@Mod.EventBusSubscriber(modid="aquatic_expansion")
public final class AtlantisAudit {
    private static final Logger LOG=LogUtils.getLogger();
    private static final BlockPos DRY=new BlockPos(1024,132,1024), WET=DRY.east(64), TIDAL=DRY.east(128);
    private static final List<Rotation> TURNS=List.of(Rotation.NONE,Rotation.CLOCKWISE_90,
            Rotation.CLOCKWISE_180,Rotation.COUNTERCLOCKWISE_90);
    private static JsonArray records;
    private static int index, settle;
    private static boolean stopped;

    private static void require(boolean ok,String problem) {
        if (!ok) throw new IllegalStateException(problem);
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase!=TickEvent.Phase.END || stopped) return;
        var level=event.getServer().overworld();
        try {
            if (records==null) {
                var resource=level.getServer().getResourceManager().getResourceOrThrow(
                        ResourceLocation.parse("aquatic_expansion:atlantis/template_catalog.json"));
                try (var reader=resource.openAsReader()) {
                    records=JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("templates");
                }
                require(records.size()==32,"catalog count");
                for (var base:List.of(DRY,WET,TIDAL)) {
                    for (var p:BlockPos.betweenClosed(base.offset(-3,-1,-3),base.offset(53,35,53))) {
                        boolean border=p.getX()==base.getX()-3 || p.getZ()==base.getZ()-3
                                || p.getX()==base.getX()+53 || p.getZ()==base.getZ()+53;
                        var block=p.getY()<base.getY() || border ? Blocks.SMOOTH_STONE : ambient(base,p);
                        level.setBlock(p,block.defaultBlockState(),18);
                    }
                }
            } else if (index<records.size()) {
                audit(level,records.get(index++).getAsJsonObject());
            } else if (settle++==0) {
                placeCity(level);
            } else if (settle==65) {
                checkGallery(level);
                LOG.info("ATLANTIS_PASS 32 templates, 384 dry/tidal/submerged rotation placements and settled city");
                stopped=true;event.getServer().halt(false);
            }
        } catch (Throwable failure) {
            LOG.error("ATLANTIS_FAIL",failure);stopped=true;event.getServer().halt(false);
        }
    }

    private static BlockPos xyz(JsonArray array) {
        return new BlockPos(array.get(0).getAsInt(),array.get(1).getAsInt(),array.get(2).getAsInt());
    }

    private static net.minecraft.world.level.block.Block ambient(BlockPos base,BlockPos pos) {
        return base.equals(WET) || base.equals(TIDAL) && pos.getY()<=base.getY()+2 ? Blocks.WATER:Blocks.AIR;
    }

    private static void audit(ServerLevel level, JsonObject row) throws Exception {
        var id=ResourceLocation.parse(row.get("id").getAsString());
        var manager=level.getServer().getStructureManager();
        var template=manager.get(id).orElseThrow();
        var size=template.getSize();
        require(xyz(row.getAsJsonArray("size_xyz")).equals(new BlockPos(size)),id+" size");
        var path=id.withPath("structures/"+id.getPath()+".nbt");
        try (var input=level.getServer().getResourceManager().getResourceOrThrow(path).open()) {
            var nbt=NbtIo.readCompressed(input);
            for (var v:nbt.getList("palette",10)) {
                var entry=(net.minecraft.nbt.CompoundTag)v;
                var name=ResourceLocation.parse(entry.getString("Name"));
                require(BuiltInRegistries.BLOCK.containsKey(name),"missing "+name);
                var definition=BuiltInRegistries.BLOCK.get(name).getStateDefinition();
                var props=entry.getCompound("Properties");
                for (var key:props.getAllKeys()) {
                    var prop=definition.getProperty(key);
                    require(prop!=null && prop.getValue(props.getString(key)).isPresent(),id+" invalid "+name+" "+key);
                }
            }
        }
        var blocks=((StructureTemplateAccess)template).aquaticExpansion$getPalettes().get(0).blocks();
        int desired=row.getAsJsonObject("material_counts").entrySet().stream().mapToInt(e->e.getValue().getAsInt()).sum();
        require(blocks.size()==desired,id+" occupied count");
        for (var base:List.of(DRY,TIDAL,WET)) {
            Map<BlockPos,BlockState> reference=new HashMap<>();
            for (Rotation r:TURNS) {
                var settings=new StructurePlaceSettings().setRotation(r);
                var box=template.getBoundingBox(settings,BlockPos.ZERO);
                var origin=base.offset(-box.minX(),0,-box.minZ());
                require(template.placeInWorld(level,origin,origin,settings,RandomSource.create(220),2),id+" failed placement");
                var positions=new java.util.HashSet<BlockPos>();
                for (var cell:blocks) {
                    var pos=origin.offset(cell.pos().rotate(r));
                    positions.add(pos);
                    var actual=level.getBlockState(pos);
                    require(actual.is(cell.state().getBlock()),id+" missing block "+cell.pos()+" "+actual);
                    if (actual.hasProperty(BlockStateProperties.WATERLOGGED)) {
                        require(actual.getValue(BlockStateProperties.WATERLOGGED)==(ambient(base,pos)==Blocks.WATER),
                                id+" waterlogging "+cell.pos()+" "+actual);
                    }
                    if (r==Rotation.NONE) reference.put(cell.pos(),actual);
                    else require(reference.get(cell.pos()).rotate(r).equals(actual),id+" rotated state "+cell.pos()+" "+r+" "+actual);
                    if (cell.nbt()!=null) {
                        var be=level.getBlockEntity(pos);
                        require(be!=null && (!(be instanceof Container c) || c.isEmpty()),id+" missing or filled container "+pos);
                        var saved=be.saveWithoutMetadata();
                        require(!saved.contains("LootTable") && (!cell.nbt().contains("sherds")
                                || cell.nbt().get("sherds").equals(saved.get("sherds"))),id+" changed vessel "+pos);
                    }
                }
                var bounds=template.getBoundingBox(settings,origin);
                for (var pos:BlockPos.betweenClosed(bounds.minX(),bounds.minY(),bounds.minZ(),bounds.maxX(),bounds.maxY(),bounds.maxZ())) {
                    if (!positions.contains(pos)) require(level.getBlockState(pos).is(ambient(base,pos)),id+" displaced ambient at "+pos);
                }
                for (var pos:positions) level.setBlock(pos,ambient(base,pos).defaultBlockState(),18);
            }
        }
        LOG.info("ATLANTIS_TEMPLATE {} size={} cells={} rotations=4 dry+tidal+wet=pass",id,size,blocks.size());
    }

    private static JsonObject scene() throws Exception {
        return JsonParser.parseString(Files.readString(Path.of(System.getProperty("atlantis.scene")))).getAsJsonObject();
    }

    private static BlockPos sceneOrigin(JsonArray plot,JsonObject row,int grade) {
        var s=xyz(row.getAsJsonArray("size_xyz"));
        return new BlockPos(plot.get(1).getAsInt(),grade+plot.get(4).getAsInt()-row.get("street_grade").getAsInt(),
                plot.get(2).getAsInt()).subtract(new BlockPos(s.getX()/2,0,s.getZ()/2).rotate(TURNS.get(plot.get(3).getAsInt())));
    }

    private static JsonObject rowFor(JsonArray plot) {
        String key="aquatic_expansion:atlantis/"+plot.get(0).getAsString();
        for (var row:records) if (row.getAsJsonObject().get("id").getAsString().equals(key)) return row.getAsJsonObject();
        throw new IllegalArgumentException(key);
    }

    private static void placeCity(ServerLevel level) throws Exception {
        var scene=scene(); int grade=scene.get("grade").getAsInt();
        // Hand-set model island in the creative gallery save; the release contains no terrain code.
        var shore=new java.awt.Polygon();
        for (var point:scene.getAsJsonArray("shoreline")) {
            var a=point.getAsJsonArray();
            shore.addPoint(a.get(0).getAsInt(),a.get(1).getAsInt());
        }
        var bounds=shore.getBounds();
        for (int x=bounds.x;x<=bounds.getMaxX();x++) for (int z=bounds.y;z<=bounds.getMaxY();z++) {
            if (!shore.contains(x+.5,z+.5)) continue;
            for (int y=grade-8;y<=grade;y++)
                level.setBlock(new BlockPos(x,y,z),(y==grade?Blocks.SAND:Blocks.SANDSTONE).defaultBlockState(),18);
        }
        var cut=BuiltInRegistries.BLOCK.get(ResourceLocation.parse("aquatic_expansion:cut_white_sandstone")).defaultBlockState();
        for (var v:scene.getAsJsonArray("paving")) {
            var a=v.getAsJsonArray();
            for (var pos:BlockPos.betweenClosed(a.get(0).getAsInt(),grade,a.get(1).getAsInt(),a.get(2).getAsInt(),
                    grade+a.get(4).getAsInt(),a.get(3).getAsInt())) level.setBlock(pos,cut,18);
        }
        for (var v:scene.getAsJsonArray("plots")) {
            var plot=v.getAsJsonArray();var row=rowFor(plot);
            var template=level.getServer().getStructureManager().get(ResourceLocation.parse(row.get("id").getAsString())).orElseThrow();
            var origin=sceneOrigin(plot,row,grade);
            template.placeInWorld(level,origin,origin,new StructurePlaceSettings().setRotation(TURNS.get(plot.get(3).getAsInt())),
                    RandomSource.create(220),2);
        }
        var rules=level.getGameRules();
        for (var rule:List.of(GameRules.RULE_DAYLIGHT,GameRules.RULE_WEATHER_CYCLE,GameRules.RULE_DOMOBSPAWNING))
            rules.getRule(rule).set(false,level.getServer());
        level.setDayTime(3200);level.setWeatherParameters(60000,0,false,false);
        level.setDefaultSpawnPos(new BlockPos(0,grade+1,7),180F);
    }

    private static void checkGallery(ServerLevel level) throws Exception {
        var scene=scene();
        for (var v:scene.getAsJsonArray("plots")) {
            var plot=v.getAsJsonArray(); var row=rowFor(plot);
            var origin=sceneOrigin(plot,row,scene.get("grade").getAsInt());var rotation=TURNS.get(plot.get(3).getAsInt());
            for (var f:row.getAsJsonArray("furnishings")) {
                var item=f.getAsJsonObject();var pos=origin.offset(xyz(item.getAsJsonArray("pos")).rotate(rotation));
                require(BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString().equals(item.get("block").getAsString()),
                        "city fixture lost "+pos);
            }
        }
    }
}
