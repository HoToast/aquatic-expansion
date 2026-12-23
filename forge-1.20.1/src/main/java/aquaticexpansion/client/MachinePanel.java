package aquaticexpansion.client;

import aquaticexpansion.industry.MachineEntity;
import aquaticexpansion.industry.Supply;

/** Pixel geometry shared by the in-game screen and the offline artwork preview. */
public final class MachinePanel {
    public static final int WIDTH = 176, HEIGHT = 183;
    public static final int METER_TOP = 31, METER_HEIGHT = 44;
    private static final int INK = 0xff18232d, EDGE = 0xff728794, LIGHT = 0xffe0eaeb;

    @FunctionalInterface
    public interface Canvas {
        void fill(int x, int y, int width, int height, int color);
    }

    private MachinePanel() {}

    private static void panel(Canvas g, int x, int y, int w, int h, int light, int body, int dark) {
        g.fill(x, y, w, h, dark);
        g.fill(x, y, w - 1, h - 1, light);
        g.fill(x + 1, y + 1, w - 2, h - 2, body);
    }

    private static void slot(Canvas g, int x, int y) {
        panel(g, x - 1, y - 1, 18, 18, 0xff394854, 0xff7c8990, LIGHT);
    }

    private static void meter(Canvas g, int x, int width, int amount, int max, boolean oil) {
        panel(g, x - 2, 29, width + 4, 48, INK, 0xff283a47, EDGE);
        int height = METER_HEIGHT * amount / max;
        if (height > 0) {
            int top = METER_TOP + METER_HEIGHT - height;
            g.fill(x, top, width, height, oil ? 0xffe4ab4e : 0xff329bba);
            g.fill(x + 1, top, width - 3, height, oil ? 0xfff2c862 : 0xff52c9de);
            g.fill(x + 1, top, 1, height, oil ? 0xffffe698 : 0xff89edf8);
            g.fill(x, top, width, 1, oil ? 0xfffff0a5 : 0xffb4f5ff);
        }
        for (int i = 1; i <= 3; i++) g.fill(x + width - 2, 31 + 11 * i, 2, 1, 0xff51616b);
    }

    public static void paint(Canvas g, boolean refinery, boolean powered, boolean intake, int oil,
                             int progress, int first, int second, int third) {
        g.fill(0, 0, WIDTH, HEIGHT, INK);
        panel(g, 1, 1, 174, 181, LIGHT, 0xffaebec5, 0xff566878);
        panel(g, 4, 4, 168, 17, EDGE, 0xff344654, INK);
        int accent = refinery ? 0xffffbd4e : 0xff79e3f4;
        g.fill(6, 7, 2, 11, accent);
        panel(g, 5, 23, 166, 60, 0xff53636d, 0xff455866, LIGHT);
        for (int x : new int[]{8, 165}) for (int y : new int[]{26, 77}) {
            g.fill(x, y, 2, 2, INK);
            g.fill(x, y, 1, 1, EDGE);
        }
        panel(g, 155, 7, 12, 11, INK, 0xff23313a, EDGE);
        int red = powered ? 0xffff5842 : 0xff794044;
        g.fill(160, 9, 2, 3, red);
        g.fill(158, 11, 6, 3, red);
        g.fill(159, 14, 4, 1, red);
        if (powered) g.fill(159, 11, 2, 1, 0xffffc5a9);
        if (refinery) {
            slot(g, 19, 45);
            // Fill the arrow from left to right, including the stepped tip.
            for (int i = 0; i < 24; i++) {
                int half = i < 16 ? 2 : 23 - i;
                g.fill(42 + i, 53 - half, 1, 2 * half + 1, i * MachineEntity.PROCESS_TICKS < progress * 24 ? accent : 0xff283945);
            }
            meter(g, 75, 20, oil, MachineEntity.CAPACITY, true);
            panel(g, 98, 50, 26, 6, EDGE, 0xff97aab2, INK);
            for (int x : new int[]{100, 118}) panel(g, x, 48, 4, 10, LIGHT, EDGE, INK);
            slot(g, 128, 45);
            meter(g, 152, 7, first, Supply.FUEL.capacity, true);
        } else {
            panel(g, 139, 7, 13, 11, INK, 0xff23313a, EDGE);
            for (int i = 0; i < 3; i++) g.fill(142 + i, 10 + 2 * i, 6, 1, intake ? accent : 0xff899198);
            if (!intake) for (int i = 0; i < 7; i++) g.fill(142 + i, 15 - i, 2, 1, 0xffff6d4d);
            for (int i = 0; i < 3; i++) {
                int x = 26 + 52 * i;
                g.fill(x, 36, 16, 2, 0xff76b8c9);
                slot(g, x, 45);
                meter(g, x + 22, 8, i == 0 ? first : i == 1 ? second : third, Supply.OXYGEN.capacity, false);
            }
        }
        for (int i = 0; i < 27; i++) slot(g, 8 + i % 9 * 18, 101 + i / 9 * 18);
        for (int i = 0; i < 9; i++) slot(g, 8 + i * 18, 159);
    }
}
