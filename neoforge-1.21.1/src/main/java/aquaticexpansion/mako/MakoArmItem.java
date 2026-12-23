package aquaticexpansion.mako;

import aquaticexpansion.AquaticExpansion;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;

/** One immutable definition per item. Even identical arms have distinct stack data. */
public class MakoArmItem extends Item implements MakoModule.Arm {
    public static final TagKey<Item> ARMS = TagKey.create(Registries.ITEM, id("mako_arms"));
    private static final String STATE = "MakoArm";
    private final ResourceLocation type;
    private final boolean ammo;
    public final MakoArmAction operation;
    private final Map<String, MakoArmAction> actions = new HashMap<>();

    public MakoArmItem(String name, boolean ammo, MakoArmAction... actions) {
        super(new Properties().stacksTo(1));
        type = id(name + "_arm");
        this.ammo = ammo;
        operation = actions[0];
        for (var action : actions) this.actions.put(action.key, action);
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, name);
    }

    public static Arm installed(Mount side, ItemStack stack) {
        return !stack.isEmpty() && stack.is(ARMS) && stack.getItem() instanceof Arm arm
                && arm.accepts(side, stack) ? arm : null;
    }

    @Override public boolean accepts(Mount side, ItemStack stack) {
        return (side == Mount.LEFT || side == Mount.RIGHT) && stack.is(this);
    }

    @Override public ResourceLocation type() { return type; }
    @Override public ResourceLocation model() { return type; }
    @Override public boolean needsAmmo() { return ammo; }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId() + ".hint").withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    @Override public int fuelCost(Context context) { return 1; }
    @Override public int cooldownTicks(Context context) { return operation.cooldown; }
    @Override public double reach(Context context) { return operation.range; }

    @Override public void use(Context c) {
        var aim = ArmAim.trace(c, reach(c), false, operation == MakoArmAction.INTERACT);
        switch (operation) {
            case PUNCH, SLASH -> ArmCombat.swing(c, aim, operation == MakoArmAction.SLASH);
            case INTERACT -> {
                if (ArmWork.interact(c, aim)) c.chassis().bay().spend(c.chassis());
            }
            default -> { }
        }
    }

    @Override public void heldTick(Context c, int elapsed) {
        if (operation == MakoArmAction.DRILL_START) c.chassis().arms.drill(c);
    }

    @Override public void release(Context c) {
        var stack = c.component();
        var state = state(stack);
        if (operation == MakoArmAction.DRILL_START) {
            var stop = MakoArmAction.DRILL_STOP.begin(state, c.chassis().level().getGameTime());
            writeState(stack, new State(stop.action, stop.started, stop.until, stop.ready, false));
            ArmCombat.sound(c, net.minecraft.sounds.SoundEvents.PISTON_CONTRACT, .45F, 1.25F);
        } else writeState(stack, new State("", 0, 0, state.ready, false));
        c.chassis().bay().setChanged();
    }

    static ItemStack display(ItemStack stack, long socketReady) {
        if (stack.isEmpty() || socketReady == 0) return stack;
        var s = state(stack);
        if (s.ready >= socketReady) return stack;
        var shown = stack.copy();
        writeState(shown, new State(s.action, s.started, s.until, socketReady, s.held));
        return shown;
    }

    static void resetTransient(ItemStack stack) {
        var s = state(stack);
        if (stack.getItem() instanceof MakoArmItem arm && arm.actions.containsKey(s.action))
            writeState(stack, new State("", 0, 0, s.ready, false));
    }

    @Override public ResourceLocation animation(Context context) {
        return animation(state(context.component()), context.chassis().level().getGameTime());
    }

    public record State(String action, long started, long until, long ready, boolean held) {
        public long cooldown(long now) { return Math.max(0, ready - now); }
    }
    private static final State IDLE = new State("", 0, 0, 0, false);

    public static State state(ItemStack stack) {
        if (!stack.has(DataComponents.CUSTOM_DATA)) return IDLE;
        CompoundTag data = stack.get(DataComponents.CUSTOM_DATA).copyTag();
        CompoundTag tag = data.getCompound(STATE);
        if (tag.isEmpty()) return IDLE;
        return new State(tag.getString("Action"), tag.getLong("Start"), tag.getLong("Until"),
                tag.getLong("Ready"), tag.getBoolean("Held"));
    }

    public ResourceLocation animation(State state, long now) {
        var phase = phase(state, now);
        return phase == null ? id("idle") : id(type.getPath() + "/" + phase.key);
    }

    public MakoArmAction phase(State state, long now) {
        var action = actions.get(state.action);
        return action == null ? null : action.phase(state, now);
    }

    /** Server-side visual request on one mounted stack. The caller owns all gameplay decisions. */
    public boolean play(Context context, MakoArmAction action) {
        if (!actions.containsValue(action) || context.chassis().level().isClientSide) return false;
        State before = state(context.component());
        State after = action.begin(before, context.chassis().level().getGameTime());
        return after != before && update(context, after);
    }

    /** Revalidate the pilot and the exact mounted stack. */
    public boolean update(Context context, State state) {
        var hull = context.chassis();
        var stack = context.component();
        if (hull.level().isClientSide || !hull.isAlive() || hull.pilot() != context.pilot()
                || context.pilot() == null || !context.pilot().isAlive()
                || installed(context.side(), stack) != this || hull.bay().arm(context.side()) != stack
                || (!state.action.isEmpty() && !actions.containsKey(state.action))) return false;
        writeState(stack, state);
        hull.bay().setChanged();
        return true;
    }

    private static void writeState(ItemStack stack, State state) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Action", state.action);
        tag.putLong("Start", state.started);
        tag.putLong("Until", state.until);
        tag.putLong("Ready", state.ready);
        tag.putBoolean("Held", state.held);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> data.put(STATE, tag));
    }
}
