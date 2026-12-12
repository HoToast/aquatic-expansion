package aquaticexpansion.world;

import aquaticexpansion.worldgen.PelagicBiomes;
import aquaticexpansion.worldgen.PelagicRegion;
import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid="aquatic_expansion")
public final class DeepCallAudit {
    private static final Path OUT=Path.of(System.getProperty("deep_call.results"));
    private static final String MODE=System.getProperty("deep_call.mode");
    private static final String NEXT="aquatic_expansion:deep_call_next_check";
    private static final String A="DeepCallZh", B="DeepCallEn";
    private static boolean initialized, finished;
    private static long stamp, checkAt, hintAt;
    private static int phase, ticks;
    private static BlockPos origin;

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase!=TickEvent.Phase.END || finished) return;
        var server=event.getServer();
        try {
            if (!initialized) {
                initialized=true;
                Files.createDirectories(OUT);
                unit(server.overworld());
                if (MODE.equals("unit")) {
                    finish(server, "DEEP_CALL_PASS unit");
                    return;
                }
            }
            require(++ticks<20*360,"two-player test timed out in phase "+phase);
            network(server);
        } catch (Throwable e) {
            LogUtils.getLogger().error("DEEP_CALL_FAIL",e);finished=true;server.halt(false);
        }
    }

    private static void unit(ServerLevel level) {
        var schedule = new CallOfTheDeep.Schedule(0);
        var alwaysHit=RandomSource.create(hitSeed());
        require(!schedule.roll(100,35_999,alwaysHit),"before threshold");
        require(schedule.roll(101,36_000,alwaysHit),"at threshold");
        require(!schedule.roll(1_300,37_199,alwaysHit),"early recheck");
        alwaysHit.setSeed(hitSeed());
        require(schedule.roll(1_301,37_200,alwaysHit),"recheck interval");
        require(schedule.triggered(1_301)==25_301,"cooldown length");
        require(!schedule.roll(25_300,90_000,alwaysHit),"ending cooldown early");
        require(!schedule.roll(25_301,0,alwaysHit),"rested after cooldown");
        alwaysHit.setSeed(hitSeed());
        require(schedule.roll(25_301,90_000,alwaysHit),"cooldown did not end");
        var test=new CallOfTheDeep.Schedule(0);
        var random=RandomSource.create(40591L);
        int hits=0;
        for (int i=0;i<10000;i++) if(test.roll(i*1200L,36_000,random)) hits++;
        require(hits>920 && hits<1080,"10% roll distribution "+hits);
        int[][] points={{0,-100},{100,-100},{100,0},{100,100},{0,100},{-100,100},{-100,0},{-100,-100}};
        for(int i=0;i<points.length;i++) {
            require(CallOfTheDeep.direction(points[i][0],points[i][1])==CallOfTheDeep.Bearing.values()[i],"octant "+i);
        }
        require(CallOfTheDeep.direction(0,0)==null && CallOfTheDeep.direction(414,-1000)==CallOfTheDeep.Bearing.NORTH
                && CallOfTheDeep.direction(415,-1000)==CallOfTheDeep.Bearing.NORTHEAST,"octant boundary");

        var provider=(PelagicBiomes.Source)level.getChunkSource().getGenerator().getBiomeSource();
        var region=provider.aquaticExpansion$region();
        int loaded=level.getChunkSource().getLoadedChunksCount();
        long start=System.nanoTime();
        origin=new BlockPos(0,170,0);
        ColumnPos target=null;
        for (int x : new int[]{0,8192,-8192,16384,-16384}) {
            origin=new BlockPos(x,170,0);
            if (region.contains(QuartPos.fromBlock(x),0)) continue;
            target=region.closestColumn(origin,6144,-29_999_984,-29_999_984,29_999_983,29_999_983);
            if (target!=null) break;
        }
        require(target!=null,"search missed all test sites");
        long ms=(System.nanoTime()-start)/1_000_000L;
        var chunkSource=level.getChunkSource();
        var noise=chunkSource.getGenerator().getBiomeSource();
        var sampler=chunkSource.randomState().sampler();
        int qx=QuartPos.fromBlock(target.x()), qz=QuartPos.fromBlock(target.z());
        require(noise.getNoiseBiome(qx,0,qz,sampler).is(PelagicBiomes.PELAGIC_OCEAN)
                && noise.getNoiseBiome(qx,-1,qz,sampler).is(PelagicBiomes.MIDNIGHT_ZONE),"unregistered layer returned");
        require(region.closestColumn(new BlockPos(target.x(),-40,target.z()),50,target.x()-1,target.z()-1,
                target.x()+1,target.z()+1).equals(target),"center/layer");
        require(region.closestColumn(origin,0,origin.getX(),origin.getZ(),origin.getX(),origin.getZ())==null,"no target near land");
        int cases=0;
        for(int dx:new int[]{-130,-43,64,109}) for(int dz:new int[]{-70,4,107}) {
            var pos=new BlockPos(target.x()+dx,100,target.z()+dz);
            for (boolean clipped: new boolean[]{false,true}) {
                int minX=pos.getX()+(clipped?-31:-96), minZ=pos.getZ()-96, maxX=pos.getX()+96, maxZ=pos.getZ()+(clipped?43:96);
                int expected=brute(region,pos,96,minX,minZ,maxX,maxZ);
                var found=region.closestColumn(pos,96,minX,minZ,maxX,maxZ);
                if(found!=null) require(found.x()>=minX && found.x()<=maxX && found.z()>=minZ && found.z()<=maxZ
                        && region.contains(QuartPos.fromBlock(found.x()),QuartPos.fromBlock(found.z())),"invalid locator result");
                require((found==null?Integer.MAX_VALUE:squared(pos,found.x(),found.z()))==expected,"not nearest "+pos);
                cases++;
            }
        }
        require(loaded==level.getChunkSource().getLoadedChunksCount(),"locator loaded chunks");
        LogUtils.getLogger().info("DEEP_CALL_UNIT seed={} chance={}/10000 nearest-reference={} loadedBeforeAfter={} searchMs={} offset={}",
                level.getSeed(),hits,cases,loaded,ms,Math.sqrt(squared(origin,target.x(),target.z())));
    }

    private static int brute(PelagicRegion region,BlockPos pos,int radius,int x0,int z0,int x1,int z1) {
        int best=Integer.MAX_VALUE;
        for(int qx=QuartPos.fromBlock(x0);qx<=QuartPos.fromBlock(x1);qx++)
            for(int qz=QuartPos.fromBlock(z0);qz<=QuartPos.fromBlock(z1);qz++) {
                int x=QuartPos.toBlock(qx), z=QuartPos.toBlock(qz);
                int cost=squared(pos,Mth.clamp(pos.getX(),Math.max(x,x0),Math.min(x+3,x1)),
                        Mth.clamp(pos.getZ(),Math.max(z,z0),Math.min(z+3,z1)));
                if(cost<=radius*radius && cost<best && region.contains(qx,qz)) best=cost;
            }
        return best;
    }

    private static int squared(BlockPos p,int x,int z) {
        int dx=x-p.getX(), dz=z-p.getZ();
        return dx*dx+dz*dz;
    }

    private static void network(MinecraftServer server) throws Exception {
        var a=server.getPlayerList().getPlayerByName(A);
        var b=server.getPlayerList().getPlayerByName(B);
        if(a==null || b==null) return;
        var level=server.overworld();
        long now=level.getGameTime();
        switch(phase) {
            case 0 -> {
                prepare(a);prepare(b);
                rest(a,35_980);rest(b,0);
                stamp=now;phase++;
            }
            case 1 -> {
                if(now-stamp<10) return;
                require(session(a)==null && session(b)==null,"below threshold created a session");
                // Force a successful roll inside a border which contains no target biome.
                level.getWorldBorder().setCenter(origin.getX()+.5,origin.getZ()+.5);
                level.getWorldBorder().setSize(2);
                arm(a,now);
                stamp=now;phase++;
            }
            case 2 -> {
                if(now-stamp<8 || field(session(a),"finding")!=null) return;
                require(field(session(a),"hint")==null && saved(a)==checkAt+1200,"no target produced an event");
                level.getWorldBorder().setCenter(0,0);level.getWorldBorder().setSize(59_999_968);
                arm(a,now);phase++;
            }
            case 3 -> {
                if(field(session(a),"hint")==null) return;
                hintAt=(long)field(session(a),"hintAt");
                require(hintAt==now+40 && saved(a)==now+24000 && session(b)==null,"first phase timing or player isolation");
                phase++;
            }
            case 4 -> {
                if(field(session(a),"hint")!=null) return;
                require(now==hintAt,"direction dispatched on wrong tick");
                long previous=saved(a);
                var bed=origin.above();
                level.setBlockAndUpdate(bed,Blocks.RED_BED.defaultBlockState().setValue(BedBlock.OCCUPIED,false));
                a.startSleeping(bed);
                require(a.getStats().getValue(Stats.CUSTOM,Stats.TIME_SINCE_REST)==0 && saved(a)==previous,"sleep did not reset vanilla rest or cleared cooldown");
                a.stopSleepInBed(true,true);
                arm(b,now);phase++;
            }
            case 5 -> {
                if(field(session(b),"hint")==null) return;
                hintAt=(long)field(session(b),"hintAt");
                require(hintAt==now+40 && saved(b)==now+24000,"second player's timer");
                phase++;
            }
            case 6 -> {
                if(field(session(b),"hint")!=null) return;
                require(now==hintAt,"second direction dispatched on wrong tick");
                prepare(a);arm(a,now);phase++;
            }
            case 7 -> {
                if(field(session(a),"hint")==null) return;
                long timer=(long)field(session(a),"hintAt");
                if(now<timer-30) return;
                a.teleportTo(server.getLevel(Level.NETHER),0,105,0,0,0);
                require(session(a)==null && saved(a)==timer-40+24000,"dimension transfer leaked pending state or lost cooldown");
                stamp=now;phase++;
            }
            case 8 -> {
                if(now-stamp<75) return;
                checkClient(A,2,1,true);
                checkClient(B,1,1,false);
                finish(server,"DEEP_CALL_PASS multiplayer 40ticks 24000ticks sleep private bilingual cancellation");
            }
        }
    }

    private static void prepare(ServerPlayer p) {
        p.setGameMode(GameType.CREATIVE);
        p.getAbilities().flying=true;
        p.onUpdateAbilities();
        p.connection.teleport(origin.getX()+.5,origin.getY(),origin.getZ()+.5,0,0);
    }

    private static void checkClient(String player,int call,int direction,boolean zh) throws Exception {
        var lines=Files.readAllLines(OUT.resolve(player+".txt"));
        require(lines.stream().filter(s->s.startsWith("hear ")).count()==call,"private first messages for "+player+" "+lines);
        require(lines.stream().filter(s->s.startsWith("direction ")).count()==direction,"private direction for "+player+" "+lines);
        require(lines.stream().filter(s->s.startsWith("sound NONE true AMBIENT ")).count()==call,"private nonspatial sound for "+player+" "+lines);
        require(lines.stream().filter(s->s.startsWith("source ")).count()==call,"playing audio source for "+player+" "+lines);
        require(lines.stream().anyMatch(s->s.contains(zh?"你听见了来自深海的呼唤......":"You hear a call from the depths......"))
                && lines.stream().anyMatch(s->s.contains(zh?"某种未知的力量正在指引你前往":"An unknown force is guiding you ")), "localization "+player+" "+lines);
        require(lines.stream().anyMatch(s->s.startsWith("window floating focused")),"foreground "+player);
    }

    private static void arm(ServerPlayer player,long now) throws Exception {
        rest(player,36_000);
        var tag=player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        checkAt=now+2;
        tag.putLong(NEXT, checkAt);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG,tag);
        var field=CallOfTheDeep.class.getDeclaredField("SESSIONS");field.setAccessible(true);
        ((Map<?,?>)field.get(null)).remove(player.getUUID());
        // Create the normal session with its saved check two ticks ahead, then seed only the QA roll.
        CallOfTheDeep.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END,player));
        ((RandomSource)field(session(player),"random")).setSeed(hitSeed());
    }

    private static long hitSeed() {
        long seed=0;
        while(RandomSource.create(seed).nextFloat()>=.10F)seed++;
        return seed;
    }

    private static long saved(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getLong(NEXT);
    }

    private static void rest(ServerPlayer player,int count) {
        player.getStats().setValue(player,Stats.CUSTOM.get(Stats.TIME_SINCE_REST),count);
    }

    private static Object session(ServerPlayer player) throws Exception {
        var f=CallOfTheDeep.class.getDeclaredField("SESSIONS");f.setAccessible(true);
        return ((Map<?,?>)f.get(null)).get(player.getUUID());
    }

    private static Object field(Object object,String name) throws Exception {
        require(object!=null,"missing session at phase "+phase);
        var f=object.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(object);
    }

    private static void finish(MinecraftServer server,String message) {
        LogUtils.getLogger().info(message);finished=true;server.halt(false);
    }

    private static void require(boolean value,String message) {
        if(!value) throw new IllegalStateException(message);
    }
}
