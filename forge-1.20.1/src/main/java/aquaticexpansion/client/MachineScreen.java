package aquaticexpansion.client;

import aquaticexpansion.industry.MachineEntity;
import aquaticexpansion.industry.MachineMenu;
import aquaticexpansion.industry.Supply;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class MachineScreen extends AbstractContainerScreen<MachineMenu> {
    public MachineScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = MachinePanel.WIDTH;
        imageHeight = MachinePanel.HEIGHT;
    }

    private int amount(int i) {
        return menu.refinery ? Supply.FUEL.amount(menu.getSlot(1).getItem())
                : Supply.OXYGEN.amount(menu.getSlot(i).getItem());
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int x, int y) {
        MachinePanel.paint((a, b, w, h, color) ->
                g.fill(leftPos + a, topPos + b, leftPos + a + w, topPos + b + h, color),
                menu.refinery, menu.powered(), menu.intake(), menu.oil(), menu.progress(),
                amount(0), menu.refinery ? 0 : amount(1), menu.refinery ? 0 : amount(2));
    }

    @Override
    protected void renderLabels(GuiGraphics g, int x, int y) {
        g.drawString(font, title, 12, 8, 0xfff3f8fc, false);
        g.drawString(font, playerInventoryTitle, 8, 88, 0xff243746, false);
        if (!menu.refinery) {
            for (int i = 0; i < 3; i++) {
                g.drawCenteredString(font, Integer.toString(i + 1), 34 + 52 * i, 65, 0xffbaecf6);
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int x, int y, float partial) {
        renderBackground(g);
        super.render(g, x, y, partial);
        renderTooltip(g, x, y);
        int u = x - leftPos, v = y - topPos;
        String key = "gui.aquatic_expansion.";
        if (v >= 6 && v <= 18 && u >= 154 && u <= 167) {
            g.renderTooltip(font, Component.translatable(key + (menu.powered() ? "powered" : "unpowered")), x, y);
        } else if (!menu.refinery && v >= 6 && v <= 18 && u >= 138 && u <= 152) {
            g.renderTooltip(font, Component.translatable(key + (menu.intake() ? "air" : "blocked")), x, y);
        } else if (menu.refinery && u >= 41 && u <= 66 && v >= 45 && v <= 61) {
            g.renderTooltip(font, Component.translatable(key + "progress", menu.progress(), MachineEntity.PROCESS_TICKS), x, y);
        } else if (v >= 29 && v <= 76) {
            if (menu.refinery && u >= 73 && u <= 96) {
                g.renderComponentTooltip(font, List.of(Component.translatable(key + "oil"),
                        Component.literal(menu.oil() + " / " + MachineEntity.CAPACITY + " FU"),
                        Component.literal(String.format(Locale.ROOT, "%.1f%%", 100.0 * menu.oil() / MachineEntity.CAPACITY))), x, y);
            } else if (menu.refinery && u >= 150 && u <= 160) {
                g.renderTooltip(font, Component.translatable(Supply.FUEL.label, amount(0), Supply.FUEL.capacity), x, y);
            } else if (!menu.refinery) {
                for (int i = 0; i < 3; i++) {
                    if (Math.abs(u - 52 - i * 52) <= 6) {
                        g.renderTooltip(font, Component.translatable(Supply.OXYGEN.label, amount(i), Supply.OXYGEN.capacity), x, y);
                    }
                }
            }
        }
    }
}
