package aquaticexpansion.item;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.nbt.Tag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.living.LivingGetProjectileEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class HarpoonCrossbowItem extends CrossbowItem {
    private static final Predicate<ItemStack> HARPOONS = stack -> !stack.isEmpty()
            && stack.getItem() instanceof HarpoonItem item && item == ModItems.harpoon(item.variant());

    public HarpoonCrossbowItem() {
        super(new Properties().durability(668));
    }

    @Override
    public Predicate<ItemStack> getSupportedHeldProjectiles() {
        return HARPOONS;
    }

    @Override
    public Predicate<ItemStack> getAllSupportedProjectiles() {
        return HARPOONS;
    }

    public static int quickChargeLevel(ItemStack crossbow) {
        return Math.min(3, EnchantmentHelper.getItemEnchantmentLevel(Enchantments.QUICK_CHARGE, crossbow));
    }

    @Nullable
    public static HarpoonVariant loadedVariant(ItemStack crossbow) {
        if (!isCharged(crossbow)) return null;
        // Vanilla puts the original round first and any Multishot copies after it.
        var ammunition = crossbow.getTag().getList("ChargedProjectiles", Tag.TAG_COMPOUND);
        ItemStack round = ItemStack.of(ammunition.getCompound(0));
        return HARPOONS.test(round) ? ((HarpoonItem) round.getItem()).variant() : null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void selectProjectile(LivingGetProjectileEvent event) {
        if (!(event.getProjectileWeaponItemStack().getItem() instanceof HarpoonCrossbowItem)
                || HARPOONS.test(event.getProjectileItemStack())) return;

        // Replace vanilla's synthetic creative-mode arrow with the lowest-quality harpoon.
        boolean creative = event.getEntity() instanceof Player player && player.getAbilities().instabuild;
        event.setProjectileItemStack(creative && event.getProjectileItemStack().is(Items.ARROW)
                ? new ItemStack(ModItems.harpoon(HarpoonVariant.BAMBOO)) : ItemStack.EMPTY);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (level.isClientSide) return;
        int duration = CrossbowItem.getChargeDuration(stack);
        int elapsed = getUseDuration(stack) - remaining;
        int quickCharge = quickChargeLevel(stack);
        SoundEvent sound;
        if (elapsed == (duration + 4) / 5) {
            sound = switch (quickCharge) {
                case 1 -> SoundEvents.CROSSBOW_QUICK_CHARGE_1;
                case 2 -> SoundEvents.CROSSBOW_QUICK_CHARGE_2;
                case 3 -> SoundEvents.CROSSBOW_QUICK_CHARGE_3;
                default -> SoundEvents.CROSSBOW_LOADING_START;
            };
        } else if (quickCharge == 0 && elapsed == (duration + 1) / 2) {
            sound = SoundEvents.CROSSBOW_LOADING_MIDDLE;
        } else {
            return;
        }
        level.playSound(null, user.getX(), user.getY(), user.getZ(), sound, SoundSource.PLAYERS, 0.5F, 1.0F);
    }
}
