package aquaticexpansion.worldgen.atlantis;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.flat.*;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Opt-in test server; no commands, overrides or test hooks are registered in the release artifact. */
@Mod.EventBusSubscriber(modid="aquatic_expansion")
public final class SettlementAudit {
    static final ResourceLocation ID = ResourceLocation.parse("aquatic_expansion:atlantis_ruins");
    private static final Path OUT = Path.of(System.getProperty("atlantis.result"));
    static final com.google.gson.Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private static boolean running;

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || running) return;
        String mode = System.getProperty("atlantis.audit");
        if ("multiplayer".equals(mode)) {
            NetworkCheck.tick(event.getServer(),OUT);return;
        }
        if ("loot_photo".equals(mode)) {
            LootPhoto.tick(event.getServer(),OUT);return;
        }
        running = true;
        if ("interactive".equals(mode)) return;
        var level = event.getServer().overworld();
        try {
            Files.createDirectories(OUT);
            switch (mode) {
                case "controlled" -> {
                    ControlledBlocks.verifyDetachedKelp(level);
                    ControlledBlocks.verifyDetachedCoral(level);
                    controlled(level);
                }
                case "discover" -> discover(level);
                case "rise" -> {
                    ControlledBlocks.verifyDetachedKelp(level);
                    ControlledBlocks.verifyDetachedCoral(level);
                    controlled(level);
                    discover(level);
                    LiveSettlementAudit.check(level, "full", OUT);
                }
                case "full", "extra_large_full", "warm_reef", "reverse", "concurrent", "reload" -> LiveSettlementAudit.check(level, mode, OUT);
                case "loot_tables" -> LootAudit.tables(level, OUT);
                case "loot_open" -> LootAudit.natural(level, OUT, false);
                case "loot_reload" -> LootAudit.natural(level, OUT, true);
                default -> throw new IllegalArgumentException(mode);
            }
            LogUtils.getLogger().info("ATLANTIS_AUDIT_PASS {} seed={}", mode, level.getSeed());
        } catch (Throwable failure) {
            LogUtils.getLogger().error("ATLANTIS_AUDIT_FAIL " + mode, failure);
        } finally {
            event.getServer().halt(false);
        }
    }

    static void check(boolean valid, String reason) {
        if (!valid) throw new IllegalStateException(reason);
    }

    static Structure structure(ServerLevel level) {
        return level.registryAccess().registryOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, ID));
    }

    static Structure.GenerationContext context(ServerLevel level, ChunkGenerator generator, ChunkPos pos) {
        return new Structure.GenerationContext(level.registryAccess(), generator, generator.getBiomeSource(),
                level.getChunkSource().randomState(), level.getServer().getStructureManager(), level.getSeed(),
                pos, level, b -> b.is(AtlantisSeabed.BIOMES));
    }

    static JsonArray coords(int... values) {
        var data = new JsonArray();
        for (var v : values) data.add(v);
        return data;
    }

    static JsonObject describe(ServerLevel level, ChunkPos pos, List<StructurePiece> pieces) {
        var ctx = StructurePieceSerializationContext.fromLevel(level);
        var plaza = pieces.get(0).createTag(ctx);
        var report = new JsonObject();
        report.addProperty("scale", plaza.getString("Scale")); report.addProperty("budget", plaza.getInt("Budget"));
        report.addProperty("spent", plaza.getInt("Spent")); report.add("chunk", coords(pos.x, pos.z));
        var items = new JsonArray();
        for (var piece : pieces) {
            var t = (AtlantisPiece)piece;
            var tag = t.createTag(ctx);
            var p = t.templatePosition(); var b = t.template().getBoundingBox(t.placeSettings(), p);
            var item = new JsonObject();
            item.addProperty("id",tag.getString("Template")); item.add("origin",coords(p.getX(),p.getY(),p.getZ()));
            item.addProperty("rotation",t.getRotation().name());
            item.add("bounds",coords(b.minX(),b.minY(),b.minZ(),b.maxX(),b.maxY(),b.maxZ()));
            var loot = new JsonArray();
            for (var chest : AtlantisLoot.load(tag)) {
                var cp=p.offset(chest.local().rotate(t.getRotation()));
                var slot=new JsonObject();
                slot.addProperty("table",chest.table().toString());
                slot.add("pos",coords(cp.getX(),cp.getY(),cp.getZ()));
                loot.add(slot);
            }
            item.add("loot",loot);
            items.add(item);
        }
        report.add("pieces",items);
        checkPlan(report,pos);
        return report;
    }

    static void checkPlan(JsonObject json, ChunkPos start) {
        var catalog = AtlantisCatalog.current();
        var scale = AtlantisPlanner.Scale.valueOf(json.get("scale").getAsString());
        int budget = json.get("budget").getAsInt(), spent = 0, mediums = 0, large = 0, streets = 0, length = 0, buildings = 0;
        var boxes = new ArrayList<BoundingBox>();
        var gates = new ArrayList<AtlantisCatalog.Gate>();
        var counts = new HashMap<AtlantisCatalog.Family,Integer>();
        boolean first = true;
        for (var piece : json.getAsJsonArray("pieces")) {
            var item = piece.getAsJsonObject();
            var m = catalog.module(item.get("id").getAsString().split("atlantis/")[1]);
            var p = item.getAsJsonArray("origin");
            var lot = m.at(new BlockPos(p.get(0).getAsInt(),p.get(1).getAsInt(),p.get(2).getAsInt()),
                    Rotation.valueOf(item.get("rotation").getAsString()));
            var b = lot.box();
            for (var prev : boxes) check(!prev.intersects(b.minX(),b.minZ(),b.maxX(),b.maxZ()),"Overlapping plots " + m.id());
            boxes.add(b);
            check(b.minX()>=start.getMiddleBlockX()-scale.radius && b.maxX()<=start.getMiddleBlockX()+scale.radius &&
                    b.minZ()>=start.getMiddleBlockZ()-scale.radius && b.maxZ()<=start.getMiddleBlockZ()+scale.radius,"city radius");
            if (m.decorative()) {
                check(item.getAsJsonArray("loot").size()==0 && m.sizeCost()==0,"decoration loot/cost");
                continue;
            }
            boolean street = m.category()==AtlantisCatalog.Category.INFRASTRUCTURE;
            var newGates = new ArrayList<AtlantisCatalog.Gate>();
            for (int i=0;i<(street?m.entrances().size():1);i++) newGates.add(lot.gate(i));
            if (!first) {
                boolean linked = newGates.stream().anyMatch(a->gates.stream().anyMatch(old->{
                    var next=old.floor().relative(old.outward());
                    return a.outward()==old.outward().getOpposite() && next.getX()==a.floor().getX()
                            && next.getZ()==a.floor().getZ() && Math.abs(next.getY()-a.floor().getY())<=1;
                }));
                check(linked,"Disconnected entrance: "+m.id());
            }
            if (street) {
                gates.addAll(newGates);
                if (!first) { streets++; length+=Math.max(m.size().getX(),m.size().getZ()); }
            } else {
                var f=catalog.families.stream().filter(family->family.variants().contains(m)).findFirst().orElseThrow();
                check(counts.merge(f,1,Integer::sum)<=scale.familyLimit(f),"family limit");
                spent+=m.sizeCost(); buildings++;
                if (m.category()==AtlantisCatalog.Category.LARGE) large++;
                if (m.category()==AtlantisCatalog.Category.MEDIUM) mediums++;
            }
            first=false;
        }
        check(spent==json.get("spent").getAsInt() && spent<=budget && budget>=scale.minBudget && budget<=scale.maxBudget,"budget");
        check(large>=scale.landmarks && mediums>=scale.mediums && buildings>=2 && buildings<=scale.connections,"mandatory counts");
        check(streets<=scale.roadLimit && length<=scale.lengthLimit,"street limits");
    }

    static StructureStart generate(ServerLevel level, ChunkGeneratorStructureState state, ChunkPos pos) {
        var registry = level.registryAccess();
        var chunk = new ProtoChunk(pos, UpgradeData.EMPTY, level, registry.registryOrThrow(Registries.BIOME), null);
        level.getChunkSource().getGenerator().createStructures(registry,state,level.structureManager(),chunk,level.getServer().getStructureManager());
        return chunk.getStartForStructure(structure(level));
    }

    private static void discover(ServerLevel level) throws Exception {
        long seed = level.getSeed();
        var generator = level.getChunkSource().getGenerator();
        var noise = level.getChunkSource().randomState();
        var set = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).getHolderOrThrow(ResourceKey.create(Registries.STRUCTURE_SET,ID));
        var grid = (RandomSpreadStructurePlacement)set.value().placement();
        var state = ChunkGeneratorStructureState.createForFlat(noise,seed,generator.getBiomeSource(),Stream.of(set));
        var rng = RandomSource.create(seed ^ 8977631L);
        var rows = new JsonArray();
        int scaleCount = AtlantisPlanner.Scale.values().length;
        var eligibleScales = new int[scaleCount]; var successScales = new int[scaleCount]; var biomeNames=new HashSet<String>();
        var distinct=new HashSet<Long>();int acceptedBiomes=0, gridSites=0;
        var ms = new ArrayList<Long>();
        while (acceptedBiomes<150 && gridSites<18000) {
            var pos = grid.getPotentialStructureChunk(seed,(rng.nextInt(165)-82)*grid.spacing(),(rng.nextInt(165)-82)*grid.spacing());
            if (!distinct.add(pos.toLong())) continue;
            gridSites++;
            int x=pos.getMiddleBlockX(), z=pos.getMiddleBlockZ();
            var biome=generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x),QuartPos.fromBlock(generator.getSeaLevel()-1),
                    QuartPos.fromBlock(z),noise.sampler());
            if (!biome.is(AtlantisSeabed.BIOMES)) {
                if (gridSites<=12) check(generate(level,state,pos)==null || !generate(level,state,pos).isValid(),"outside tag");
                continue;
            }
            var draw=noise.getOrCreateRandomFactory(ResourceLocation.parse("aquatic_expansion:atlantis_layout")).at(x,0,z);
            var scale=AtlantisPlanner.Scale.draw(draw); eligibleScales[scale.ordinal()]++; acceptedBiomes++;
            long start=System.nanoTime();
            var built=generate(level,state,pos);
            long elapsed=(System.nanoTime()-start)/1_000_000;ms.add(elapsed);
            if (built!=null && built.isValid()) {
                var row=describe(level,pos,built.getPieces());
                check(row.get("scale").getAsString().equals(scale.name()),"natural scale mismatch");
                var biomeId=biome.unwrapKey().orElseThrow().location().toString(); biomeNames.add(biomeId);
                row.addProperty("biome",biomeId);row.addProperty("planning_ms",elapsed);rows.add(row);
                successScales[scale.ordinal()]++;
                if (successScales[scale.ordinal()]==1) LogUtils.getLogger().info("ATLANTIS_FIRST {} {} {} {}ms",scale,pos,biomeId,elapsed);
            }
            if (acceptedBiomes%10==0) LogUtils.getLogger().info("ATLANTIS_SAMPLE eligible={} ok={} last={}ms",acceptedBiomes,rows.size(),elapsed);
            if (acceptedBiomes>=45 && biomeNames.size()==3 && Arrays.stream(successScales).allMatch(n->n>0)) break;
        }
        var out=new JsonObject();out.addProperty("seed",seed);out.addProperty("grid",gridSites);out.add("eligible",coords(eligibleScales));
        out.add("success",coords(successScales));out.add("planning_ms",JSON.toJsonTree(ms));out.add("settlements",rows);
        Files.writeString(OUT.resolve(seed+"-discovery.json"),JSON.toJson(out));
        check(biomeNames.size()==3 && Arrays.stream(successScales).allMatch(n->n>0),"Missing natural scale/biome "+biomeNames+" "+Arrays.toString(successScales));
        LogUtils.getLogger().info("ATLANTIS_NATURAL seed={} grid={} eligible={} placed={}",seed,gridSites,eligibleScales,successScales);
    }

    static class Ocean extends FlatLevelSource {
        final boolean rolling;
        Ocean(Holder<Biome> biome,boolean rolling) {super(new FlatLevelGeneratorSettings(java.util.Optional.empty(),biome,List.of()));this.rolling=rolling;}
        int bed(int x,int z) {
            if (!rolling) return 28;
            int pocket = Math.floorMod(x,27)<4 && Math.floorMod(z,29)<5 ? 3 : 0;
            return 28+(int)Math.round(2*Math.sin(x/13.0)+2.5*Math.cos(z/22.0))-pocket;
        }
        @Override public int getSeaLevel() {return 63;}
        @Override public int getBaseHeight(int x,int z,Heightmap.Types type,LevelHeightAccessor level,RandomState state) {
            return type==Heightmap.Types.OCEAN_FLOOR_WG ? bed(x,z)+1 : 63;
        }
        @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor level,RandomState state) {
            var blocks=new BlockState[63-level.getMinBuildHeight()];
            Arrays.fill(blocks,Blocks.WATER.defaultBlockState());Arrays.fill(blocks,0,bed(x,z)+1-level.getMinBuildHeight(),Blocks.SAND.defaultBlockState());
            return new NoiseColumn(level.getMinBuildHeight(),blocks);
        }
    }

    private static void controlled(ServerLevel level) throws Exception {
        var below=new BlockPos(0,30,0);
        var settings=new StructurePlaceSettings();
        var doubleSlab=new StructureBlockInfo(below,Blocks.SANDSTONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE,SlabType.DOUBLE),null);
        var flooded=AtlantisPiece.Flooding.INSTANCE.processBlock(level,below,below,doubleSlab,doubleSlab,settings);
        check(!flooded.state().getValue(BlockStateProperties.WATERLOGGED),"double slab waterlogging");
        var dry=new StructureBlockInfo(below.atY(level.getSeaLevel()),Blocks.AIR.defaultBlockState(),null);
        check(AtlantisPiece.Flooding.INSTANCE.processBlock(level,below,below,dry,dry,settings).state().isAir(),"above-sea flooding");
        var wetStair = new StructureBlockInfo(dry.pos(),Blocks.SANDSTONE_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED,true), null);
        check(!AtlantisPiece.Flooding.INSTANCE.processBlock(level,below,below,wetStair,wetStair,settings)
                .state().getValue(BlockStateProperties.WATERLOGGED),"wet stair above sea");
        var air=new StructureBlockInfo(below,Blocks.AIR.defaultBlockState(),null);
        check(AtlantisPiece.Flooding.INSTANCE.processBlock(level,below,below,air,air,settings).state().is(Blocks.WATER),"explicit underwater air");
        var registry=level.registryAccess().registryOrThrow(Registries.BIOME);
        var ocean=new Ocean(registry.getHolderOrThrow(Biomes.DEEP_LUKEWARM_OCEAN),true);
        var records=new JsonArray();
        var extraLarge = AtlantisPlanner.Scale.EXTRA_LARGE;
        check(extraLarge.minBudget == 64 && extraLarge.maxBudget == 96 && extraLarge.landmarks == 3
                && extraLarge.mediums == 4, "Extra-large budget or building quotas");
        int catalogCapacity = AtlantisCatalog.current().families.stream()
                .mapToInt(family -> family.cost() * extraLarge.familyLimit(family)).sum();
        check(catalogCapacity >= extraLarge.maxBudget, "Extra-large family caps prevent spending the maximum budget");
        for (var scale:AtlantisPlanner.Scale.values()) for (int budget:new int[]{scale.minBudget,
                (scale.minBudget + scale.maxBudget) / 2, scale.maxBudget}) {
            boolean ok=false;int largestPair=0, largest=0;
            for (int i=0;i<180 && !ok;i++) {
                var pos=new ChunkPos(i*7+budget,4-i*5);
                var terrain=budget==scale.minBudget || (budget==48 && i%2==0)
                        ? new Ocean(registry.getHolderOrThrow(Biomes.WARM_OCEAN),false) : ocean;
                var ctx=context(level,terrain,pos);
                var result=AtlantisStructure.plan(ctx,scale,budget);
                if (result.isEmpty()) continue;
                var plan=result.get();var ids=plan.lots().stream().map(l->l.module().id().getPath()).toList();
                largest=Math.max(largest,plan.spent());
                if (ids.contains("atlantis/large/palace") && ids.contains("atlantis/large/amphitheatre"))
                    largestPair=Math.max(largestPair,plan.spent());
                if (budget==48 && (!ids.contains("atlantis/large/palace") || !ids.contains("atlantis/large/amphitheatre") || plan.spent()!=48)) continue;
                var pieces=new ArrayList<StructurePiece>();
                for (var lot:plan.lots())
                    pieces.add(new AtlantisPiece(ctx.structureTemplateManager(),lot,pieces.isEmpty()?plan:null,AtlantisCatalog.current().loot,level.getSeed()));
                var row=describe(level,pos,pieces);
                var again=AtlantisStructure.plan(ctx,scale,budget);
                check(again.isPresent() && again.get().equals(plan),"repeat seed plan");
                ControlledBlocks.verify(level,terrain,ctx,pos,pieces,row);
                row.addProperty("terrain",terrain.rolling?"rolling_with_hollows":"flat");records.add(row);
                LogUtils.getLogger().info("ATLANTIS_BUDGET {} {}/{} pieces={}",scale,plan.spent(),budget,pieces.size());ok=true;
            }
            check(ok,"Controlled budget "+budget+" maximum spent="+largest+" with palace+arena="+largestPair);
        }
        for (var biome:List.of(Biomes.OCEAN,Biomes.DEEP_OCEAN,Biomes.COLD_OCEAN,Biomes.DEEP_COLD_OCEAN,
                Biomes.FROZEN_OCEAN,Biomes.DEEP_FROZEN_OCEAN,Biomes.RIVER,Biomes.PLAINS,
                aquaticexpansion.worldgen.PelagicBiomes.PELAGIC_OCEAN,aquaticexpansion.worldgen.PelagicBiomes.MIDNIGHT_ZONE)) {
            var ctx=context(level,new Ocean(registry.getHolderOrThrow(biome),false),new ChunkPos(0,0));
            check(AtlantisStructure.plan(ctx,AtlantisPlanner.Scale.SMALL,8).isEmpty(),"Forbidden "+biome);
        }
        var warm=registry.getHolderOrThrow(Biomes.WARM_OCEAN);
        var cliff=new Ocean(warm,false) {
            @Override int bed(int x,int z) {return Math.floorMod(x,16)<8?15:49;}
        };
        var shallow=new Ocean(warm,false) {
            @Override int bed(int x,int z) {return 60;}
        };
        var dryCeiling=new Ocean(warm,false) {
            @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor level,RandomState state) {
                var column=super.getBaseColumn(x,z,level,state);
                column.setBlock(62,Blocks.AIR.defaultBlockState());return column;
            }
        };
        for (var unsuitable:List.of(cliff,shallow,dryCeiling)) {
            var ctx=context(level,unsuitable,new ChunkPos(0,0));
            check(AtlantisStructure.plan(ctx,AtlantisPlanner.Scale.LARGE,48).isEmpty(),"impossible site was accepted");
        }
        LogUtils.getLogger().info("ATLANTIS_EXCLUSIONS 10 excluded biomes, cliff, shallow sea and disconnected water column rejected");
        Files.writeString(OUT.resolve("controlled.json"),JSON.toJson(records));
        var draws = new int[AtlantisPlanner.Scale.values().length];
        var coins = level.getChunkSource().randomState().getOrCreateRandomFactory(ResourceLocation.parse("aquatic_expansion:atlantis_layout"));
        for (int i=0;i<30000;i++)
            draws[AtlantisPlanner.Scale.draw(coins.at(i*16+8,0,Math.floorMod(i*971,19139)*16+8)).ordinal()]++;
        int[] expectedWeights = {6, 4, 2, 1};
        for (int i=0;i<expectedWeights.length;i++) {
            double expected = 30000.0 * expectedWeights[i] / 13;
            check(Math.abs(draws[i] - expected) < expected * 0.08, "Unexpected scale draws " + Arrays.toString(draws));
        }
        Files.writeString(OUT.resolve("scale-draws.json"),JSON.toJson(draws));
    }
}
