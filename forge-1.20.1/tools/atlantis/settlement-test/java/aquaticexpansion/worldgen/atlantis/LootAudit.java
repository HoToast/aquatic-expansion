package aquaticexpansion.worldgen.atlantis;

import aquaticexpansion.mixin.StructureTemplateAccess;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;

final class LootAudit {
    private static final String PREFIX="aquatic_expansion:chests/atlantis/";
    private static final String MOD="aquatic_expansion:";
    private static final int SAMPLES=10_000;
    private static final Map<String,Integer> ADVANCED=Map.ofEntries(Map.entry("mending",1),Map.entry("unbreaking",3),
            Map.entry("protection",4),Map.entry("sharpness",5),Map.entry("efficiency",5),Map.entry("fortune",3),
            Map.entry("looting",3),Map.entry("respiration",3),Map.entry("depth_strider",3),Map.entry("aqua_affinity",1),
            Map.entry("impaling",5),Map.entry("loyalty",3),Map.entry("riptide",3),Map.entry("channeling",1));

    static void tables(ServerLevel level,Path out) throws Exception {
        var catalog=AtlantisCatalog.current();
        var server=level.getServer();
        var manager=server.getStructureManager();
        var params=new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN,Vec3.ZERO).create(LootContextParamSets.CHEST);
        var roots=new java.util.TreeSet<String>();
        var fixture=new SettlementAudit.Ocean(level.getBiome(BlockPos.ZERO),false);
        var counts=new JsonObject();
        int buildings=0;
        for (var module:catalog.modules.values().stream().filter(m->m.category()!=AtlantisCatalog.Category.INFRASTRUCTURE)
                .sorted(java.util.Comparator.comparing(m->m.id().toString())).toList()) {
            String name=module.id().getPath().substring("atlantis/".length());
            var template=manager.get(module.id()).orElseThrow();
            var blockInfo=((StructureTemplateAccess)template).aquaticExpansion$getPalettes().get(0).blocks();
            var localSlots=new HashSet<BlockPos>();
            int[] histogram=new int[5];
            for (int i=1;i<=1000;i++) {
                var lot=module.at(new BlockPos(i,28,19*i),Rotation.values()[i%4]);
                var selected=catalog.loot.select(lot,level.getSeed());
                histogram[selected.size()]++;
                var distinct=new HashSet<BlockPos>();
                for (var chest:selected) {
                    SettlementAudit.check(distinct.add(chest.local()),"duplicated chest "+name);
                    roots.add(chest.table().toString());localSlots.add(chest.local());
                }
            }
            counts.add(name,SettlementAudit.coords(histogram));
            int min=name.equals("small/warehouse")?2:name.equals("small/fountain_court")||name.startsWith("small/house_0")&&!name.endsWith("02")?0:1;
            int max=switch(name) {
                case "small/fountain_court" -> 0;
                case "small/warehouse","large/temple","large/amphitheatre" -> 3;
                case "large/library" -> 2;
                case "large/palace" -> 4;
                default -> 1;
            };
            for (int i=0;i<histogram.length;i++) if (i<min || i>max || (name.startsWith("large/") && i!=max))
                SettlementAudit.check(histogram[i]==0,"container quota "+name);
            if (min!=max && !name.startsWith("large/")) SettlementAudit.check(histogram[min]>0 && histogram[max]>0,"missing variable count "+name);
            for (var local:localSlots) {
                var actual=blockInfo.stream().filter(b->b.pos().equals(local)).findFirst().orElseThrow();
                SettlementAudit.check(actual.nbt()!=null && (actual.state().is(Blocks.CHEST)||actual.state().is(Blocks.BARREL)), "planned loot outside a container "+name+" "+local);
                if (actual.state().is(Blocks.CHEST)) {
                    SettlementAudit.check(blockInfo.stream().noneMatch(b->b.pos().equals(local.above())&&b.state().isRedstoneConductor(level,local.above())),
                            "blocked chest lid "+name+" "+local);
                }
            }
            for (var turn:Rotation.values()) {
                var origin=new BlockPos(15,28,15);
                var lot=module.at(origin,turn);
                long seed=level.getSeed();
                for (int i=0;i<50 && catalog.loot.select(lot,seed).size()<max;i++) seed++;
                var ctx=SettlementAudit.context(level,fixture,new ChunkPos(origin));
                var t=new AtlantisPiece(manager,lot,null,catalog.loot,seed);
                var b=lot.box();
                var descriptor=new JsonObject();var bounds=new JsonObject();var pieces=new JsonArray();
                bounds.add("bounds",SettlementAudit.coords(b.minX(),b.minY(),b.minZ(),b.maxX(),b.maxY(),b.maxZ()));
                pieces.add(bounds);descriptor.add("pieces",pieces);
                ControlledBlocks.verify(level,fixture,ctx,new ChunkPos(origin),List.of(t),descriptor);
            }
            buildings++;
        }
        SettlementAudit.check(buildings==17 && roots.size()==20,"unexpected building/table count "+buildings+"/"+roots.size());
        var result=new JsonObject();result.addProperty("samples_per_table",SAMPLES);result.add("container_histograms",counts);
        var metrics=new JsonObject();result.add("tables",metrics);
        for (var root:roots) {
            var id=ResourceLocation.parse(root);
            String name=root.substring(PREFIX.length());
            var table=server.getLootData().getLootTable(id);
            long groups=0, items=0;
            var totals=new TreeMap<String,Long>();
            var seen=new TreeMap<String,Long>();
            for (int i=0;i<SAMPLES;i++) {
                var sample=new ArrayList<ItemStack>();
                var loot=new LootContext.Builder(params).withOptionalRandomSeed(RandomSupport.mixStafford13(i+1L)).create(id);
                table.getRandomItemsRaw(loot,sample::add);
                var row=new TreeMap<String,Long>();
                int advanced=0;
                var potions=new HashSet<String>();
                for (var stack:sample) {
                    if (stack.isEmpty()) continue;
                    String key=BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                    if (stack.is(Items.POTION)) {
                        var potion=PotionUtils.getPotion(stack);
                        var potionId=BuiltInRegistries.POTION.getKey(potion).toString();
                        int duration=switch(potionId) {
                            case "minecraft:water_breathing" -> 3600;
                            case "minecraft:long_water_breathing" -> 9600;
                            case "aquatic_expansion:merfolk" -> 9000;
                            default -> throw new IllegalStateException("invalid potion "+potionId);
                        };
                        SettlementAudit.check(potion.getEffects().size()==1 && potion.getEffects().get(0).getDuration()==duration,"wrong duration "+potionId);
                        key=potionId;
                    }
                    if (key.endsWith("_sword") || key.endsWith("_harpoon") || key.endsWith(":trident")
                            || key.matches("aquatic_expansion:sea_platinum_(pickaxe|axe|shovel)")) {
                        SettlementAudit.check(!stack.isDamaged() && !stack.isEnchanted(),"invalid equipment state "+stack);
                    }
                    if (stack.is(Items.ENCHANTED_BOOK)) {
                        var enchants=EnchantmentHelper.getEnchantments(stack);
                        SettlementAudit.check(enchants.size()==1,"invalid book "+stack.getTag());
                        for (var e:enchants.entrySet()) {
                            SettlementAudit.check(e.getValue()>0 && e.getValue()<=e.getKey().getMaxLevel(),"excess enchantment level");
                            if (ADVANCED.getOrDefault(BuiltInRegistries.ENCHANTMENT.getKey(e.getKey()).getPath(),0).equals(e.getValue())) advanced++;
                        }
                    }
                    row.merge(key,(long)stack.getCount(),Long::sum);items+=stack.getCount();
                    if (!stack.is(Items.POTION) || potions.add(key)) groups++;
                }
                checkSample(name,row,advanced,potions.size());
                row.forEach((k,n)->{totals.merge(k,n,Long::sum);seen.merge(k,1L,Long::sum);});
            }
            SettlementAudit.check(groups>0,"missing loot table "+name);
            if(name.equals("large/palace_core")) {
                long blocks=seen.getOrDefault(MOD+"sea_platinum_block",0L);
                long tridents=seen.getOrDefault("minecraft:trident",0L);
                SettlementAudit.check(blocks>=900 && blocks<=1100 && tridents>=4800 && tridents<=5200,"palace frequencies");
            }
            if(name.equals("medium/thermae")) {
                long bottles=totals.get("minecraft:water_breathing"), boxes=seen.get("minecraft:water_breathing");
                SettlementAudit.check(bottles/(double)boxes>1.9 && bottles/(double)boxes<2.1,"multiple potion bottles were not preserved");
            }
            var record=new JsonObject();
            record.addProperty("mean_groups",groups/(double)SAMPLES);record.addProperty("mean_items",items/(double)SAMPLES);
            record.add("totals",SettlementAudit.JSON.toJsonTree(totals));record.add("boxes_with",SettlementAudit.JSON.toJsonTree(seen));
            metrics.add(name,record);
        }
        Files.writeString(out.resolve("loot-tables.json"),SettlementAudit.JSON.toJson(result));
        LogUtils.getLogger().info("ATLANTIS_LOOT {} tables x {} rolls; {} rotated placements",roots.size(),SAMPLES,buildings*4);
    }

    private static void checkSample(String name,Map<String,Long> row,int advanced,int potions) {
        long hearts=row.getOrDefault("minecraft:heart_of_the_sea",0L);
        long nuggets=row.getOrDefault(MOD+"sea_platinum_nugget",0L);
        long ingots=row.getOrDefault(MOD+"sea_platinum_ingot",0L);
        long blocks=row.getOrDefault(MOD+"sea_platinum_block",0L);
        long cursed=row.getOrDefault(MOD+"cursed_coral_sword",0L);
        long trident=row.getOrDefault("minecraft:trident",0L);
        long coral=row.getOrDefault(MOD+"coral_sword",0L);
        SettlementAudit.check(potions<=1 && hearts<=1 && (nuggets>0?1:0)+(ingots>0?1:0)+(blocks>0?1:0)<=1,"non-exclusive pool "+name);
        if (name.startsWith("small/")) SettlementAudit.check(hearts+coral==0 && !row.containsKey("minecraft:long_water_breathing"),"small tier "+name);
        if (!name.equals("large/temple_core")&&!name.equals("large/palace_core"))
            SettlementAudit.check(cursed+row.getOrDefault(MOD+"merfolk",0L)==0,"wrong core tier "+name);
        if (!name.equals("large/palace_core")) SettlementAudit.check(blocks==0,"platinum block outside palace "+name);
        if (!name.equals("large/temple_core")&&!name.equals("large/palace_core")&&!name.equals("large/amphitheatre_core"))
            SettlementAudit.check(trident==0,"trident outside core "+name);
        if (name.equals("large/palace_core")) {
            SettlementAudit.check(cursed+trident==1 && coral+nuggets==0 && blocks<=1
                    && (ingots==0 || ingots>=4&&ingots<=8),"palace guarantee or platinum");
        }
        if (name.equals("large/library_core")) SettlementAudit.check(advanced>=1,"library guarantee");
    }

    static void natural(ServerLevel level,Path dir,boolean reload) throws Exception {
        long seed=level.getSeed();
        var audit=dir.resolve("loot-open-"+seed+".json");
        JsonArray selected;
        if (reload) selected=JsonParser.parseString(Files.readString(audit)).getAsJsonArray();
        else {
            var document=JsonParser.parseString(Files.readString(dir.resolve(seed+"-discovery.json"))).getAsJsonObject();
            selected=new JsonArray();
            var needs=new HashSet<>(List.of("large/palace","large/library","large/temple","large/amphitheatre","small/warehouse"));
            for (var item:document.getAsJsonArray("settlements")) {
                var row=item.getAsJsonObject();
                for (var raw:row.getAsJsonArray("pieces")) {
                    var p=raw.getAsJsonObject();
                    String template=p.get("id").getAsString().split("atlantis/")[1];
                    if (!needs.remove(template)) continue;
                    var coord=row.getAsJsonArray("chunk");
                    var cp=new ChunkPos(coord.get(0).getAsInt(),coord.get(1).getAsInt());
                    var registry=SettlementAudit.structure(level);
                    var chunk=level.getChunkSource().getChunk(cp.x,cp.z,ChunkStatus.STRUCTURE_STARTS,true);
                    var start=chunk.getStartForStructure(registry);
                    SettlementAudit.check(start!=null&&start.isValid(),"no natural start "+cp);
                    var serialization=StructurePieceSerializationContext.fromLevel(level);
                    for (var container:p.getAsJsonArray("loot")) {
                        var box=container.getAsJsonObject().deepCopy();
                        box.addProperty("template",template);
                        box.add("chunk",coord);
                        selected.add(box);
                    }
                    SettlementAudit.check(start.getPieces().stream().anyMatch(t->t.createTag(serialization).getString("Template").equals(p.get("id").getAsString())),
                            "missing saved building "+template);
                }
                if (needs.isEmpty()) break;
            }
            SettlementAudit.check(needs.isEmpty(),"natural seeds missing "+needs);
        }
        var player=FakePlayerFactory.getMinecraft(level);
        for (int i=0;i<selected.size();i++) {
            var item=selected.get(i).getAsJsonObject();
            var xyz=item.getAsJsonArray("pos");var pos=new BlockPos(xyz.get(0).getAsInt(),xyz.get(1).getAsInt(),xyz.get(2).getAsInt());
            var cp=new ChunkPos(pos);level.getChunkSource().getChunk(cp.x,cp.z,ChunkStatus.FULL,true);
            var be=(RandomizableContainerBlockEntity)level.getBlockEntity(pos);
            SettlementAudit.check(be!=null,"missing natural container "+pos);
            var data=be.saveWithoutMetadata();var table=item.get("table").getAsString();
            SettlementAudit.check(level.getFluidState(pos.above()).is(FluidTags.WATER)
                    || level.getFluidState(pos.north()).is(FluidTags.WATER) || level.getFluidState(pos.south()).is(FluidTags.WATER)
                    || level.getFluidState(pos.east()).is(FluidTags.WATER) || level.getFluidState(pos.west()).is(FluidTags.WATER),"dry container "+pos);
            player.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
            if (!reload) SettlementAudit.check(data.getString("LootTable").equals(table)&&data.getLong("LootTableSeed")!=0
                    && !data.contains("Items"),"not deferred "+pos+" "+data);
            var provider=level.getBlockState(pos).getMenuProvider(level,pos);
            SettlementAudit.check(provider!=null,"blocked natural container "+pos);
            var menu=provider.createMenu(1, player.getInventory(), player);
            SettlementAudit.check(menu!=null,"could not open "+pos);
            var contents=new JsonArray();
            for(int j=0;j<be.getContainerSize();j++) {
                var stack=be.getItem(j);
                if (!stack.isEmpty()) contents.add(j+" "+stack.save(new net.minecraft.nbt.CompoundTag()));
            }
            if (reload) {
                SettlementAudit.check(!data.contains("LootTable") && contents.equals(item.get("expected")), "inventory refreshed "+pos);
            } else {
                SettlementAudit.check(!contents.isEmpty() && !be.saveWithoutMetadata().contains("LootTable"),"loot failed to unpack "+pos);
                item.add("opened",contents);
                if (i%2==0) {
                    for (int j=0;j<be.getContainerSize();j++) be.removeItemNoUpdate(j);
                    be.setChanged();
                }
                item.add("expected",i%2==0?new JsonArray():contents.deepCopy());
            }
            menu.removed(player);
        }
        if (!reload) Files.writeString(audit,SettlementAudit.JSON.toJson(selected));
        LogUtils.getLogger().info("ATLANTIS_LOOT {} {} natural underwater containers",reload?"reopened":"opened",selected.size());
    }
}
