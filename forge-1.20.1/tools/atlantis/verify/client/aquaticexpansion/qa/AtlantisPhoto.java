package aquaticexpansion.qa;

import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.util.List;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/** Preview-only client; this source root is never part of the distributed mod. */
@Mod.EventBusSubscriber(modid="aquatic_expansion",value=Dist.CLIENT)
public final class AtlantisPhoto {
    record Shot(String name,double x,double y,double z,double tx,double ty,double tz,int fov) {}
    private static final List<Shot> SHOTS=List.of(
            new Shot("harbour-aerial",104,147,114,6,65,0,62),
            new Shot("harbour-panorama",55,168,78,5,65,0,68),
            new Shot("processional-street",-12,76,23,0,72,-54,69),
            new Shot("domus-roof",-6,83,33,-24,69,16,59),
            new Shot("warehouse-roof",70,80,61,55,68,45,55),
            new Shot("sea-temple",-27,88,-12,0,72,-60,53),
            new Shot("temple-altar",-.5,70.2,-55,0,71.5,-71,78),
            new Shot("library-hall",32,69,-19.6,17,70,-19.7,78),
            new Shot("library-windows",25,74,-45,24,72,-22,67),
            new Shot("arena-arcades",108,88,-34,81,68,0,62),
            new Shot("palace-audience",0,70,60,0,71,75,78),
            new Shot("port-houses",-57,80,38,-40,67,60,60),
            new Shot("potters-windows",-65,70,43,-52,67,55,55),
            new Shot("bath-windows",-38,72,36,-60,68,22,60),
            new Shot("submerged-baths",236,70.5,25.4,236,67.1,37,75))
            .stream().filter(s->System.getProperty("atlantis.photos","").isBlank() ||
                    List.of(System.getProperty("atlantis.photos").split(",")).contains(s.name())).toList();
    private static boolean foreground,waiting,staged,done;
    private static int index,ticks,frames;

    @SubscribeEvent public static void render(TickEvent.RenderTickEvent e) {
        if (e.phase!=TickEvent.Phase.END) return;
        var mc=Minecraft.getInstance();
        if (!foreground) {
            var win=mc.getWindow();long h=win.getWindow();
            GLFW.glfwSetWindowAttrib(h,GLFW.GLFW_FLOATING,1);
            GLFW.glfwShowWindow(h);GLFW.glfwFocusWindow(h);
            foreground=GLFW.glfwGetWindowAttrib(h,GLFW.GLFW_FLOATING)==1 && GLFW.glfwGetWindowAttrib(h,GLFW.GLFW_FOCUSED)==1
                    && GLFW.glfwGetWindowAttrib(h,GLFW.GLFW_VISIBLE)==1;
            if (foreground)LogUtils.getLogger().info("ATLANTIS_VISIBLE topmost + foreground verified");
        }
        if (!waiting || mc.player==null || mc.level==null || mc.screen!=null || ticks<(index==0?100:40)) return;
        var s=SHOTS.get(index);var cam=mc.gameRenderer.getMainCamera();
        if (s.name().equals("harbour-panorama") && (ticks<180 ||
                !mc.level.hasChunkAt(new BlockPos(-86,64,-46)) || !mc.level.hasChunkAt(new BlockPos(22,64,-85)) ||
                !mc.level.hasChunkAt(new BlockPos(-55,64,88)) || !mc.level.hasChunkAt(new BlockPos(105,64,22)))) return;
        if (cam.getPosition().distanceToSqr(s.x,s.y,s.z)>.4
                || Math.abs(net.minecraft.util.Mth.wrapDegrees(cam.getYRot()-yaw(s)))>1
                || Math.abs(cam.getXRot()-pitch(s))>1
                || !mc.level.hasChunkAt(BlockPos.containing(s.tx,s.ty,s.tz))) {frames=0;return;}
        if (++frames<15) return;
        Screenshot.grab(mc.gameDirectory,s.name()+".png",mc.getMainRenderTarget(),m->LogUtils.getLogger().info(m.getString()));
        LogUtils.getLogger().info("ATLANTIS_SHOT {} camera={}",s.name(),cam.getPosition());
        index++;waiting=false;ticks=0;frames=0;
    }

    private static float yaw(Shot s) {return (float)Math.toDegrees(Math.atan2(s.x-s.tx,s.tz-s.z));}
    private static float pitch(Shot s) {return (float)-Math.toDegrees(Math.atan2(s.ty-s.y,Math.hypot(s.tx-s.x,s.tz-s.z)));}

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        var mc=Minecraft.getInstance();
        mc.options.pauseOnLostFocus=false;
        if (done || e.phase!=TickEvent.Phase.END || !foreground || mc.player==null || mc.level==null
                || mc.getSingleplayerServer()==null || mc.screen!=null) return;
        if (index>=SHOTS.size()) {
            if (++ticks>35 && SHOTS.stream().allMatch(s->Files.isRegularFile(mc.gameDirectory.toPath()
                    .resolve("screenshots").resolve(s.name()+".png")))) {
                done=true;LogUtils.getLogger().info("ATLANTIS_PHOTOS {} files",SHOTS.size());mc.stop();
            }
            return;
        }
        var s=SHOTS.get(index);
        if (!waiting) {
            waiting=true;ticks=0;mc.options.hideGui=true;mc.options.fov().set(s.fov());
            mc.options.cloudStatus().set(CloudStatus.OFF);
            mc.options.renderDistance().set(s.name().equals("harbour-panorama")?16:10);mc.options.simulationDistance().set(5);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.options.entityShadows().set(true);
            var server=mc.getSingleplayerServer();
            server.execute(()->{
                var level=server.overworld();var player=server.getPlayerList().getPlayers().get(0);
                player.setGameMode(GameType.SPECTATOR);player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,20000,0,false,false));
                if (s.name().equals("submerged-baths") && !staged) {tank(level);staged=true;}
                level.getChunkAt(BlockPos.containing(s.tx,s.ty,s.tz));
                player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                player.connection.teleport(s.x,s.y-player.getEyeHeight(),s.z,yaw(s),pitch(s));
            });
        }
        ticks++;
        // Hold the isolated photo camera still across server corrections and spectator momentum.
        mc.player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        mc.player.setPos(s.x,s.y-mc.player.getEyeHeight(),s.z);
        if (ticks%60==0) {
            var server=mc.getSingleplayerServer();
            server.execute(()->{
                var player=server.getPlayerList().getPlayers().get(0);
                if (player.distanceToSqr(s.x,s.y-player.getEyeHeight(),s.z)>1)
                    player.connection.teleport(s.x,s.y-player.getEyeHeight(),s.z,yaw(s),pitch(s));
            });
        }
        mc.player.setYRot(yaw(s));mc.player.yRotO=yaw(s);
        mc.player.setXRot(pitch(s));mc.player.xRotO=pitch(s);
        if (ticks%400==0) LogUtils.getLogger().info("ATLANTIS_WAIT {} position={} camera={} chunks={}",s.name(),
                mc.player.position(),mc.gameRenderer.getMainCamera().getPosition(),mc.level.hasChunkAt(BlockPos.containing(s.tx,s.ty,s.tz)));
    }

    private static void tank(ServerLevel level) {
        for (var p:BlockPos.betweenClosed(215,64,7,260,85,53)) {
            boolean edge=p.getX()==215 || p.getX()==260 || p.getZ()==7 || p.getZ()==53;
            level.setBlock(p,(edge?Blocks.BARRIER:Blocks.WATER).defaultBlockState(),18);
        }
        var origin=new BlockPos(224,64,16);
        level.getServer().getStructureManager().get(ResourceLocation.parse("aquatic_expansion:atlantis/medium/thermae"))
                .orElseThrow().placeInWorld(level,origin,origin,new StructurePlaceSettings(),RandomSource.create(220),2);
    }
}
