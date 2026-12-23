package aquaticexpansion.mako;

import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Scope only the real pilot's hand queries during a synchronous server operation. */
public final class ArmHands {
    private static final class View {
        final ServerPlayer player;
        final ItemStack hand;
        boolean denied;

        View(ServerPlayer player, ItemStack hand) {
            this.player = player;
            this.hand = hand;
        }
    }
    private static final ThreadLocal<View> CURRENT = new ThreadLocal<>();
    private ArmHands() {}

    public static boolean active(Player player) {
        var view = CURRENT.get();
        return view != null && view.player == player;
    }

    static void markDenied(Player p) {
        if (active(p)) CURRENT.get().denied = true;
    }

    static boolean denied() { return CURRENT.get() != null && CURRENT.get().denied; }

    public static ItemStack lookup(Player player, EquipmentSlot slot) {
        if (!active(player)) return null;
        return switch (slot) {
            case MAINHAND -> CURRENT.get().hand;
            case OFFHAND -> ItemStack.EMPTY;
            default -> null;
        };
    }

    static <T> T with(ServerPlayer player, ItemStack hand, Supplier<T> operation) {
        var previous = CURRENT.get();
        CURRENT.set(new View(player, hand));
        try {
            return operation.get();
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
        }
    }
}
