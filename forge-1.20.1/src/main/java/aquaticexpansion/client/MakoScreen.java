package aquaticexpansion.client;

import aquaticexpansion.client.model.MakoModel;
import aquaticexpansion.industry.Supply;
import aquaticexpansion.mako.MakoBay;
import aquaticexpansion.mako.MakoEntity;
import aquaticexpansion.mako.MakoMenu;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import static aquaticexpansion.client.MakoHud.*;

public final class MakoScreen extends AbstractContainerScreen<MakoMenu> {
    private static final String[] LABELS = {"fuel", "oxygen", "material", "left", "right", "thruster", "armor", "ammo"};
    private static final String[] MARKS = {"", "", "", "L", "R", "T", "A"};
    private final MakoModel preview = new MakoModel();

    public MakoScreen(MakoMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 248;
        imageHeight = 222;
    }

    private static void plate(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xff18252e);
        g.fill(x, y, x + w, y + h, color);
        g.fill(x, y, x + w, y + 1, 0x60e2f2ff);
        g.fill(x, y + h - 1, x + w, y + h, 0x67060910);
    }

    private MakoEntity vehicle() {
        return minecraft.level.getEntity(menu.entityId()) instanceof MakoEntity m ? m : null;
    }

    private int fuel() { return Supply.FUEL.amount(menu.getSlot(0).getItem()); }
    private int oxygen() { return Supply.OXYGEN.amount(menu.getSlot(1).getItem()); }

    private static int button(int x, int y) {
        if (x >= 132 && x < 237 && y >= 87 && y < 103) return 1;
        return x >= 110 && x < 237 && y >= 109 && y < 125 ? 2 : 0;
    }

    @Override public boolean mouseClicked(double x, double y, int key) {
        int btn = button((int)x - leftPos, (int)y - topPos);
        if (key == 0 && btn != 0) {
            int action = btn == 1 ? (menu.repairing() ? MakoMenu.PAUSE : MakoMenu.START)
                    : menu.remaining() > 0 ? MakoMenu.CANCEL : MakoMenu.RECOVER;
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
            return true;
        }
        return super.mouseClicked(x, y, key);
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        var p = g.pose();
        p.pushPose();
        p.translate(leftPos, topPos, 0);
        plate(g, 1, 1, 246, 220, 0xffaebdc4);
        plate(g, 5, 5, 238, 15, 0xff314451);
        plate(g, 5, 24, 99, 104, INK);
        plate(g, 107, 24, 136, 104, 0xff30414e);
        plate(g, 39, 135, 170, 82, 0xff647680);
        for (int x = 0; x < 4; x++) g.fill(9 + x * 4, 9, 11 + x * 4, 16, GOLD);
        for (int x = 14; x < 100; x += 10) g.fill(x, 26, x + 1, 127, 0x28486877);
        for (int y = 32; y < 126; y += 10) g.fill(6, y, 103, y + 1, 0x28486877);
        g.fill(6, 25, 103, 34, INK);
        var entity = vehicle();
        if (entity != null) {
            g.flush();
            p.pushPose();
            p.translate(54, 76, 98);
            p.scale(-16.5F, 16.5F, 16.5F);
            p.mulPose(Axis.XP.rotationDegrees(-9));
            p.mulPose(Axis.YP.rotationDegrees(153 + net.minecraft.util.Mth.clamp((mx - leftPos - 54) * .18F, -25F, 45F)));
            Lighting.setupForEntityInInventory();
            preview.draw(entity, partial, p, g.bufferSource(), LightTexture.FULL_BRIGHT);
            g.flush();
            Lighting.setupFor3DItems();
            p.popPose();
        }
        for (int i = 0; i < menu.slots.size(); i++) {
            var slot = menu.getSlot(i);
            plate(g, slot.x, slot.y, 16, 16, 0xff83949e);
            if (!slot.hasItem() && i >= MakoBay.AMMO && i < MakoBay.SIZE) {
                // Harpoon silhouette in all four empty magazine slots.
                for (int k = 3; k <= 12; k++)
                    g.fill(slot.x + k, slot.y + 15 - k, slot.x + k + 2, slot.y + 17 - k, 0xff47616f);
                g.fill(slot.x + 9, slot.y + 3, slot.x + 14, slot.y + 4, 0xff47616f);
                g.fill(slot.x + 13, slot.y + 3, slot.x + 14, slot.y + 8, 0xff47616f);
            } else if (!slot.hasItem() && i >= MakoBay.LEFT && i <= MakoBay.ARMOR) {
                g.drawCenteredString(font, MARKS[i], slot.x + 8, slot.y + 4, 0xffccedf1);
            }
        }
        gauge(g, 111, 26, 126, menu.hp(), 120, GREEN, "HP");
        gauge(g, 132, 44, 105, fuel(), 10000, GOLD, "FU");
        gauge(g, 132, 66, 105, oxygen(), 12000, CYAN, "OU");
        int hovered = button(mx - leftPos, my - topPos);
        plate(g, 132, 87, 105, 16, hovered == 1 ? 0xff347989 : 0xff38616b);
        plate(g, 110, 109, 127, 16, hovered == 2 ? 0xff94612d : 0xff65503b);
        g.fill(132, 100, 132 + 105 * menu.progress() / 100, 103, CYAN);
        g.fill(110, 122, 110 + 127 * menu.remaining() / 100, 125, GOLD);
        for (int x : new int[]{11, 230}) for (int y : new int[]{142, 206}) {
            plate(g, x, y, 6, 6, 0xff637883);
            g.fill(x + 1, y + 2, x + 5, y + 3, INK);
        }
        p.popPose();
    }

    // Leave the equipment slots and preview in place even with long translations.
    private void fit(GuiGraphics g, Component text, int x, int y, int width, int color) {
        float scale = Math.min(1F, (float)width / Math.max(1, font.width(text)));
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y + (1 - scale) * 4, 0);
        pose.scale(scale, scale, 1);
        g.drawString(font, text, 0, 0, color, false);
        pose.popPose();
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        var chassis = vehicle();
        if (chassis == null) {
            g.drawString(font, title, 30, 9, 0xffedf6f6, false);
        } else {
            Component label = state(chassis);
            int right = 237 - font.width(label);
            g.drawString(font, label, right, 9, GOLD, false);
            var plate = chassis.installedPlating();
            Component type = plate.isEmpty() ? Component.translatable("mako.armor.none")
                    : plate.getItem().getDescription();
            fit(g, title.copy().append("  /  ").append(type), 30, 9, right - 35, 0xffedf6f6);
            fit(g, Component.translatable("mako.armor.stats", Math.round(chassis.armor()),
                    Math.round(chassis.toughness())), 10, 26, 89, 0xffc1d3d8);
            if (chassis.fireproof()) heatShield(g, 170, 26, "mako.armor.immune");
        }
        g.drawCenteredString(font, Component.translatable(menu.repairing() ? "mako.stop" : "mako.start"),
                184, 90, 0xffefffff);
        Component recover = menu.remaining() == 0 ? Component.translatable("mako.recover")
                : Component.translatable("mako.cancel", (menu.remaining() + 19) / 20);
        g.drawCenteredString(font, recover, 173, 112, 0xffffefd1);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        super.render(g, mx, my, partial);
        renderTooltip(g, mx, my);
        int x = mx - leftPos, y = my - topPos;
        Component hint = null;
        for (int i = 0; i < MakoBay.SIZE; i++) {
            var slot = menu.getSlot(i);
            if (!slot.hasItem() && x >= slot.x && x < slot.x + 16 && y >= slot.y && y < slot.y + 16)
                hint = Component.translatable("mako." + LABELS[Math.min(i, MakoBay.AMMO)]);
        }
        if (x >= 110 && x <= 237 && y >= 25 && y < 42) hint = Component.literal(menu.hp() + " / 120 HP");
        if (x >= 132 && x <= 237 && y >= 43 && y < 60) hint = Component.literal(fuel() + " / 10000 FU");
        if (x >= 132 && x <= 237 && y >= 65 && y < 82) hint = Component.literal(oxygen() + " / 12000 OU");
        if (button(x, y) == 1) hint = Component.translatable("mako.progress", menu.progress());
        if (button(x, y) == 2) hint = Component.translatable("mako.pack_hint");
        if (hint != null) g.renderTooltip(font, hint, mx, my);
    }
}
