package aquaticexpansion.mako;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Components describe behavior. Mutable data belongs to the installed stack. */
public interface MakoModule {
    enum Mount {
        LEFT("mount_arm_left"), RIGHT("mount_arm_right"), THRUSTER("mount_thruster"),
        ARMOR("mount_armor_left", "mount_armor_right"), FIRE_ARMOR("mount_fire_left", "mount_fire_right");
        public final java.util.List<String> bones;
        Mount(String... bones) { this.bones = java.util.List.of(bones); }
    }

    ResourceLocation type();
    ResourceLocation model();
    boolean accepts(Mount mount, ItemStack stack);

    interface Arm extends MakoModule {
        record Context(MakoEntity chassis, ServerPlayer pilot, Mount side, ItemStack component) {}
        default boolean needsAmmo() { return false; }
        default boolean acceptsAmmo(ItemStack stack) { return needsAmmo() && MakoBay.isAmmo(stack); }
        int fuelCost(Context context);
        int cooldownTicks(Context context);
        double reach(Context context);
        void use(Context context);
        void heldTick(Context context, int elapsed);
        void release(Context context);
        ResourceLocation animation(Context context);
    }

    interface Thruster extends MakoModule {
        int fuelFifthsPerTick(ItemStack stack, boolean lava);
        boolean available(MakoEntity chassis);
    }

    interface Armor extends MakoModule {
        float armor(ItemStack stack);
        float toughness(ItemStack stack);
        boolean fireproof(ItemStack stack);
    }
}
