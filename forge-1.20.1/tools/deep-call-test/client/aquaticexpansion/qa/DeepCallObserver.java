package aquaticexpansion.qa;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.client.event.sound.PlaySoundSourceEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid="aquatic_expansion",value=Dist.CLIENT)
public final class DeepCallObserver {
    private static final String PEER=System.getProperty("deep_call.peer");
    private static final Path OUT=Path.of(System.getProperty("deep_call.results"));
    private static final String ID="aquatic_expansion:event.call_of_the_deep";
    private static final String KEY="event.aquatic_expansion.call_of_the_deep.";
    private static boolean focused, joined, capture;
    private static int frames, ticks;

    @SubscribeEvent public static void render(TickEvent.RenderTickEvent event) {
        if(event.phase!=TickEvent.Phase.END) return;
        var mc=Minecraft.getInstance();
        long window=mc.getWindow().getWindow();
        if (!focused && GLFW.glfwGetWindowAttrib(window,GLFW.GLFW_VISIBLE)!=0) {
            GLFW.glfwSetWindowAttrib(window,GLFW.GLFW_FLOATING,GLFW.GLFW_TRUE);
            GLFW.glfwFocusWindow(window);
            focused=GLFW.glfwGetWindowAttrib(window,GLFW.GLFW_FLOATING)!=0 &&
                    GLFW.glfwGetWindowAttrib(window,GLFW.GLFW_FOCUSED)!=0;
            if(focused) write("window floating focused");
        }
        if (capture && ++frames>=15) {
            capture=false;
            Screenshot.grab(mc.gameDirectory,PEER+".png",mc.getMainRenderTarget(),msg->write("screenshot "+PEER));
        }
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase!=TickEvent.Phase.END) return;
        var mc=Minecraft.getInstance();
        mc.options.pauseOnLostFocus=false;
        if(mc.level!=null) joined=true;
        if (++ticks>20*360 || joined && mc.level==null) mc.stop();
    }

    @SubscribeEvent public static void chat(ClientChatReceivedEvent.System event) {
        var message=event.getMessage();
        if (!(message.getContents() instanceof TranslatableContents contents) || !contents.getKey().startsWith(KEY)) return;
        String suffix=contents.getKey().substring(KEY.length());
        var style=message.getStyle().getColor();
        if (event.isOverlay() || style==null || style.getValue()!=(suffix.equals("hear")?0xB39DDB:0x80B4D0))
            throw new IllegalStateException("Invalid Call of the Deep chat style");
        if (suffix.equals("direction")) {
            for(String dir:new String[]{"north","northeast","east","southeast","south","southwest","west","northwest"})
                if (!I18n.exists(KEY+dir)) throw new IllegalStateException("Missing localization "+dir);
            capture=true;frames=0;
        }
        String messageText=message.getString();
        if (messageText.codePoints().anyMatch(Character::isDigit)) throw new IllegalStateException("Coordinates or distance leaked");
        write(suffix+" "+ticks+" "+messageText);
    }

    @SubscribeEvent public static void sound(PlaySoundEvent event) {
        var sound=event.getSound();
        if (sound!=null && sound.getLocation().toString().equals(ID))
            write("sound "+sound.getAttenuation()+" "+sound.isRelative()+" "+sound.getSource()+" "+ticks);
    }

    @SubscribeEvent public static void source(PlaySoundSourceEvent event) {
        if (event.getSound().getLocation().toString().equals(ID)) write("source "+ticks);
    }

    private static synchronized void write(String line) {
        try {
            Files.writeString(OUT.resolve(PEER+".txt"),line+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
