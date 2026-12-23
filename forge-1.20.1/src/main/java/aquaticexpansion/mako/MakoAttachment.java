package aquaticexpansion.mako;

import aquaticexpansion.AquaticExpansion;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Powered propulsion and mutually exclusive hull plates. */
public abstract class MakoAttachment extends Item implements MakoModule {
    private final ResourceLocation id;
    private final Mount mount;

    private MakoAttachment(String name, Mount mount) {
        super(new Properties().stacksTo(1));
        this.id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, name);
        this.mount = mount;
    }

    public Mount mount() { return mount; }
    @Override public ResourceLocation type() { return id; }
    @Override public ResourceLocation model() { return id; }
    @Override public boolean accepts(Mount target, ItemStack stack) { return target == mount && stack.is(this); }

    @Override public void appendHoverText(ItemStack stack, net.minecraft.world.level.Level level, List<Component> lines, TooltipFlag flag) {
        String key = getDescriptionId() + ".hint";
        var hint = this instanceof Armor plate
                ? Component.translatable(key, Math.round(plate.armor(stack)), Math.round(plate.toughness(stack)))
                : Component.translatable(key);
        lines.add(hint.withStyle(ChatFormatting.GRAY));
        if (this instanceof Armor plate && plate.fireproof(stack)) {
            lines.add(Component.translatable(getDescriptionId() + ".protection").withStyle(ChatFormatting.GOLD));
        }
    }

    public static final class Turbo extends MakoAttachment implements Thruster {
        public Turbo() { super("turbo_thruster", Mount.THRUSTER); }
        @Override public int fuelFifthsPerTick(ItemStack stack, boolean lava) {
            return lava ? MakoDrive.LAVA_THRUST_FIFTHS : MakoDrive.WATER_THRUST_FIFTHS;
        }
        @Override public boolean available(MakoEntity chassis) { return chassis.bay().canWalk(); }
    }

    public static final class Plating extends MakoAttachment implements Armor {
        public Plating(boolean insulated) {
            super(insulated ? "fireproof_armor_plating" : "armor_plating", insulated ? Mount.FIRE_ARMOR : Mount.ARMOR);
        }
        @Override public float armor(ItemStack stack) { return fireproof(stack) ? 5 : 10; }
        @Override public float toughness(ItemStack stack) { return fireproof(stack) ? 4 : 8; }
        @Override public boolean fireproof(ItemStack stack) { return mount() == Mount.FIRE_ARMOR; }
    }
}
