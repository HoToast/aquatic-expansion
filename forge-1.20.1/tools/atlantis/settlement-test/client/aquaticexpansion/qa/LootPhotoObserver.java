package aquaticexpansion.qa;

import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid="aquatic_expansion",value=Dist.CLIENT)
public final class LootPhotoObserver {
    private static final Path OUT=Path.of(System.getProperty("atlantis.result"));
    private static boolean focused, joined;
    private static String current;
    private static int frames, ticks;

    @SubscribeEvent public static void render(TickEvent.RenderTickEvent event) throws Exception {
        if (!"AtlantisLoot".equals(System.getProperty("atlantis.peer")) || event.phase!=TickEvent.Phase.END) return;
        var mc=Minecraft.getInstance();
        long window=mc.getWindow().getWindow();
        if (!focused && GLFW.glfwGetWindowAttrib(window,GLFW.GLFW_VISIBLE)!=0) {
            GLFW.glfwSetWindowAttrib(window,GLFW.GLFW_FLOATING,GLFW.GLFW_TRUE);
            GLFW.glfwFocusWindow(window);
            focused=GLFW.glfwGetWindowAttrib(window,GLFW.GLFW_FLOATING)!=0 &&
                    GLFW.glfwGetWindowAttrib(window,GLFW.GLFW_FOCUSED)!=0;
            if(focused) LogUtils.getLogger().info("ATLANTIS_LOOT_WINDOW floating and focused");
        }
        if (!focused || !(mc.screen instanceof ContainerScreen chest)
                || chest.getMenu().slots.subList(0,27).stream().noneMatch(s->s.hasItem())) return;
        var target=OUT.resolve("loot-photo-target.txt");
        if (!Files.isRegularFile(target)) return;
        String name=Files.readString(target);
        if (!name.equals(current)) { current=name;frames=0; }
        if (++frames!=30) return;
        Screenshot.grab(mc.gameDirectory,name+".png",mc.getMainRenderTarget(),message->{
            try {
                if (Files.isRegularFile(mc.gameDirectory.toPath().resolve("screenshots").resolve(name+".png")))
                    Files.writeString(OUT.resolve(name+".done"),"window floating and focused");
            } catch (Exception error) {
                LogUtils.getLogger().error("Saving loot screenshot "+name,error);
            }
        });
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (!"AtlantisLoot".equals(System.getProperty("atlantis.peer")) || event.phase!=TickEvent.Phase.END) return;
        var mc=Minecraft.getInstance();
        mc.options.pauseOnLostFocus=false;
        if(mc.level!=null) joined=true;
        if (++ticks>20*360 || joined && mc.level==null) mc.stop();
    }
}
