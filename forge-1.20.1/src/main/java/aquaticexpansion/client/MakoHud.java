package aquaticexpansion.client;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.MakoCockpit;
import aquaticexpansion.client.model.MakoCabMotion;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.eventbus.api.EventPriority;
import aquaticexpansion.industry.Supply;
import aquaticexpansion.mako.DriveInput;
import aquaticexpansion.mako.MakoDrive;
import aquaticexpansion.mako.MakoEntity;
import aquaticexpansion.mako.MakoArmItem;
import aquaticexpansion.mako.ArmControl;
import aquaticexpansion.mako.MakoModule.Mount;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
public final class MakoHud {
    static final int GREEN = 0xff70daa0, GOLD = 0xffffbb43, CYAN = 0xff69def4, INK = 0xff12202b;
    private static int clicks, lastButtons, armHeartbeat, inhibited;

    public static void press(int bit) { clicks |= bit; }

    private static void buttons(Minecraft mc, MakoEntity m) {
        int held = (mc.options.keyAttack.isDown() ? 1 : 0) | (mc.options.keyUse.isDown() ? 2 : 0);
        if (mc.screen != null || mc.getOverlay() != null || !mc.isWindowActive()) {
            if (lastButtons != -1) new DriveInput(m.getId(), ArmControl.PAUSE).send();
            lastButtons = -1;
            inhibited = held;
        } else {
            inhibited &= held & ~clicks;
            held &= ~inhibited;
            if (lastButtons != held || clicks != 0 || held != 0 && --armHeartbeat <= 0) {
                new DriveInput(m.getId(), ArmControl.KEYS | held | (clicks << 2)).send();
                lastButtons = held;
                armHeartbeat = 4;
            }
        }
        clicks = 0;
    }

    private static int lastKeys, lastVehicle = -1, heartbeat, previousAlarm, silence;

    private MakoHud() {}

    private static MakoEntity riding() {
        var p = Minecraft.getInstance().player;
        return p != null && p.getVehicle() instanceof MakoEntity chassis ? chassis : null;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        var m = riding();
        if (m == null || !mc.options.getCameraType().isFirstPerson()) MakoCabMotion.reset();
        if (m == null) {
            clicks = lastButtons = inhibited = 0;
            lastVehicle = -1;
            previousAlarm = silence = 0;
            return;
        }
        var options = mc.options;
        buttons(mc, m);
        int keys = 0;
        if (mc.screen == null && mc.getOverlay() == null && mc.isWindowActive()) {
            if (options.keyUp.isDown()) keys |= MakoDrive.FORWARD;
            if (options.keyDown.isDown()) keys |= MakoDrive.BACK;
            if (options.keyLeft.isDown()) keys |= MakoDrive.LEFT;
            if (options.keyRight.isDown()) keys |= MakoDrive.RIGHT;
            if (options.keyJump.isDown()) keys |= MakoDrive.LIFT;
            if (options.keySprint.isDown() && keys != 0) keys |= MakoDrive.BOOST;
        }
        if (keys != lastKeys || lastVehicle != m.getId() || keys != 0 && --heartbeat <= 0) {
            new DriveInput(m.getId(), keys).send();
            lastKeys = keys;
            lastVehicle = m.getId();
            heartbeat = 5;
        }
        int alarm = Math.max(warning(m.hp(), 120), Math.max(warning(m.fuel(), 10000), warning(m.oxygen(), 12000)));
        if (silence > 0) silence--;
        if (alarm > previousAlarm || alarm == 2 && silence == 0) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(),
                    alarm == 2 ? .65F : .92F, .38F));
            silence = 200;
        }
        previousAlarm = alarm;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void cockpit(RenderHandEvent event) {
        var mc = Minecraft.getInstance();
        var m = riding();
        if (m == null || mc.getCameraEntity() != mc.player || !mc.player.isAlive()
                || !mc.options.getCameraType().isFirstPerson()) return;
        event.setCanceled(true);
        if (event.getHand() == InteractionHand.MAIN_HAND) {
            MakoCockpit.render(m, event.getPartialTick(), event.getPackedLight());
        }
    }

    static int warning(float value, int max) { return value * 10 < max ? 2 : value * 5 < max ? 1 : 0; }

    static void gauge(GuiGraphics g, int x, int y, int width, float value, int max, int color, String title) {
        gauge(g, x, y, width, value, max, color, title, false);
    }

    private static void gauge(GuiGraphics g, int x, int y, int width, float value, int max, int color, String title,
                              boolean transparent) {
        int alarm = warning(value, max);
        int tint = alarm == 2 ? 0xffff624d : alarm == 1 ? GOLD : color;
        if (!transparent) g.fill(x, y + 10, x + width, y + 15, 0xff071019);
        int fillEnd = x + 1 + (int)((width - 2) * value / max);
        g.fill(x + 1, y + 11, fillEnd, y + 14, tint);
        for (int i = 1; i < 10; i++) {
            int mark = x + width * i / 10;
            if (transparent && mark >= fillEnd) break;
            g.fill(mark, y + 11, mark + 1, y + 14, 0x66212c34);
        }
        var font = Minecraft.getInstance().font;
        g.drawString(font, title, x, y, color, transparent);
        String amount = (alarm == 0 ? "" : alarm == 1 ? "! " : "!! ") + (int)Math.ceil(value);
        g.drawString(font, amount, x + width - font.width(amount), y, alarm > 0 ? tint : 0xffedf6f6, transparent);
    }

    // Reuse the gap between the HP label and its reading, including low-HP warnings.
    static void heatShield(GuiGraphics g, int center, int y, String key) {
        var font = Minecraft.getInstance().font;
        var label = Component.translatable(key);
        int x = center - (font.width(label) + 10) / 2;
        g.fill(x, y, x + 7, y + 5, GOLD);
        g.fill(x + 1, y + 5, x + 6, y + 6, GOLD);
        g.fill(x + 2, y + 6, x + 5, y + 7, GOLD);
        g.fill(x + 3, y + 7, x + 4, y + 8, GOLD);
        g.fill(x + 1, y + 1, x + 6, y + 4, INK);
        g.fill(x + 2, y + 4, x + 5, y + 5, INK);
        g.drawString(font, label, x + 10, y, GOLD, false);
    }

    static Component state(MakoEntity m) {
        String status = m.status() == 3 ? "packing" : m.status() == 2 ? "repairing" : m.hp() < 20 && !m.isVehicle()
                ? "offline" : !m.isVehicle() ? "idle" : m.fuel() == 0 ? "dry"
                : (m.motion() & MakoDrive.AIRBORNE) != 0 ? "air" : (m.motion() & MakoDrive.LANDING) != 0 ? "land"
                : (m.motion() & MakoDrive.SWIM) != 0 ? ((m.motion() & MakoDrive.LAVA) != 0 ? "lava" : "swim")
                : (m.motion() & MakoDrive.SPRINT) != 0 ? "run"
                : (m.motion() & MakoDrive.RISING) != 0 ? "rise" : (m.motion() & MakoDrive.SINKING) != 0 ? "sink"
                : (m.motion() & MakoDrive.WALKING) != 0 ? "walk" : "ready";
        return Component.translatable("mako." + status);
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        var m = riding();
        if (m == null || mc.options.hideGui || mc.screen != null) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();
        int panelBottom = firstPerson ? 29 : 87;
        g.fill(13, 13, 120, panelBottom, 0xdf101f29);
        g.fill(13, 13, 15, panelBottom, GOLD);
        g.drawString(mc.font, "MAKO-01", 20, 18, GOLD, false);
        Component status = state(m);
        g.drawString(mc.font, status, 114 - mc.font.width(status), 18, 0xffc1d3d8, false);
        gauge(g, 20, 31, 94, m.hp(), 120, GREEN, "HP", firstPerson);
        if (m.fireproof()) heatShield(g, 63, 31, "mako.armor.shield");
        gauge(g, 20, 49, 94, m.fuel(), Supply.FUEL.capacity, GOLD, "FU", firstPerson);
        gauge(g, 20, 67, 94, m.oxygen(), Supply.OXYGEN.capacity, CYAN, "OU", firstPerson);
        int x = w - 125;
        g.fill(x, 13, w - 13, 73, 0xdb101f29);
        g.fill(w - 15, 13, w - 13, 73, CYAN);
        arm(g, m, Mount.LEFT, x + 5, 16);
        arm(g, m, Mount.RIGHT, x + 5, 37);
        int thrust = m.motion() & MakoDrive.TURBINE;
        boolean lava = thrust == MakoDrive.SWIM && (m.motion() & MakoDrive.LAVA) != 0;
        String jet = m.installedThruster().isEmpty() ? "mako.jet" : m.fuel() == 0 ? "mako.jet.dry"
                : lava ? "mako.jet.lava" : thrust == MakoDrive.SPRINT ? "mako.jet.run"
                : thrust == MakoDrive.SWIM ? "mako.jet.swim"
                : thrust == MakoDrive.LAUNCH ? "mako.jet.jump" : "mako.jet.idle";
        g.drawString(mc.font, Component.translatable(jet), x + 5, 60,
                lava ? GOLD : thrust != 0 ? CYAN : 0xff8da6ae, false);
    }

    private static void arm(GuiGraphics g, MakoEntity m, Mount side, int x, int y) {
        var stack = m.installedArm(side);
        var module = MakoArmItem.installed(side, stack);
        var font = Minecraft.getInstance().font;
        g.drawString(font, side == Mount.LEFT ? "L" : "R", x, y + 4, CYAN, false);
        g.fill(x + 10, y, x + 26, y + 16, 0xff253946);
        if (module == null) {
            g.drawString(font, Component.translatable("mako.empty"), x + 31, y + 4, 0xff8da6ae, false);
            return;
        }
        g.renderItem(stack, x + 10, y);
        var label = Component.translatable(stack.getItem().getDescriptionId() + ".short");
        g.drawString(font, label, x + 31, y + 4, 0xffedf6f6, false);
        var state = MakoArmItem.state(stack);
        long now = m.level().getGameTime();
        long wait = state.cooldown(now);
        boolean low = m.fuel() == 0 || module.needsAmmo() && m.ammoCount() == 0;
        String hint = m.fuel() == 0 ? "0 FU" : module.needsAmmo() ? Integer.toString(m.ammoCount())
                : state.held() ? Component.translatable("mako.drilling").getString()
                : wait > 0 ? wait + "t" : "";
        g.drawString(font, hint, x + 99 - font.width(hint), y + 4, low ? 0xffff624d : GOLD, false);
        int period = module instanceof MakoArmItem arm ? Math.max(1, arm.operation.cooldown) : 1;
        int width = Math.max(0, 68 - (int)(68 * wait / period));
        g.fill(x + 31, y + 15, x + 99, y + 17, 0xff355361);
        g.fill(x + 31, y + 15, x + 31 + width, y + 17, low ? 0xffff624d : state.held() ? GOLD : CYAN);
    }
}
