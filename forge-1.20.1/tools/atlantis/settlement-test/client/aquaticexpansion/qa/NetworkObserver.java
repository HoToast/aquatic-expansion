package aquaticexpansion.qa;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid="aquatic_expansion",value=Dist.CLIENT)
public final class NetworkObserver {
    private static final String PEER=System.getProperty("atlantis.peer");
    private static final Path OUT=Path.of(System.getProperty("atlantis.result"));
    private static JsonObject view;
    private static boolean floating,focused,shot,done;
    private static int ticks,frames;

    @SubscribeEvent public static void render(TickEvent.RenderTickEvent event) throws Exception {
        if ("AtlantisLoot".equals(PEER)) return;
        if (event.phase!=TickEvent.Phase.END) return;
        var mc=Minecraft.getInstance();var window=mc.getWindow();long handle=window.getWindow();
        if (!floating && GLFW.glfwGetWindowAttrib(handle,GLFW.GLFW_VISIBLE)!=0) {
            GLFW.glfwSetWindowAttrib(handle,GLFW.GLFW_FLOATING,GLFW.GLFW_TRUE);
            GLFW.glfwFocusWindow(handle);
            floating=GLFW.glfwGetWindowAttrib(handle,GLFW.GLFW_FLOATING)!=0;
        }
        if (!focused && floating && GLFW.glfwGetWindowAttrib(handle,GLFW.GLFW_FOCUSED)!=0) {
            focused=true;LogUtils.getLogger().info("ATLANTIS_NETWORK_WINDOW {} floating and focused",PEER);
        }
        if (view==null || shot || mc.level==null || mc.player==null || mc.screen!=null) return;
        var marker=new BlockPos(view.get("x").getAsInt(),view.get("y").getAsInt(),view.get("z").getAsInt());
        if (!mc.level.hasChunkAt(marker) || mc.player.distanceToSqr(marker.getX(),marker.getY(),marker.getZ())>2500
                || !BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(marker).getBlock()).toString().equals(view.get("block").getAsString())
                || mc.getConnection().getOnlinePlayers().size()<2 || ++frames<45) return;
        Screenshot.grab(mc.gameDirectory,PEER+"-"+view.get("run").getAsString()+".png",mc.getMainRenderTarget(),m->LogUtils.getLogger().info(m.getString()));
        shot=true;
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) throws Exception {
        if ("AtlantisLoot".equals(PEER)) return;
        if (event.phase!=TickEvent.Phase.END) return;
        var mc=Minecraft.getInstance();mc.options.pauseOnLostFocus=false;
        if (++ticks>20*600 || (done && mc.level==null)) {mc.stop();return;}
        if (mc.level==null || mc.player==null || done) return;
        mc.options.hideGui=true;
        if (!shot && ticks%10==0 && Files.isRegularFile(OUT.resolve(PEER+"-view.json"))) {
            var updated=JsonParser.parseString(Files.readString(OUT.resolve(PEER+"-view.json"))).getAsJsonObject();
            if (view==null || !view.get("run").equals(updated.get("run"))) {view=updated;frames=0;}
        }
        if (!shot || !floating || !focused) return;
        var photo=mc.gameDirectory.toPath().resolve("screenshots").resolve(PEER+"-"+view.get("run").getAsString()+".png");
        if (!Files.isRegularFile(photo)) return;
        var receipt=view.deepCopy();
        receipt.addProperty("player",PEER);receipt.addProperty("peers",mc.getConnection().getOnlinePlayers().size());
        receipt.addProperty("screenshot",photo.getFileName().toString());receipt.addProperty("floating_and_focused",true);
        Files.writeString(OUT.resolve(PEER+"-seen.json"),receipt.toString());
        done=true;LogUtils.getLogger().info("ATLANTIS_NETWORK_READBACK {} {}",PEER,receipt.get("block"));
    }
}
