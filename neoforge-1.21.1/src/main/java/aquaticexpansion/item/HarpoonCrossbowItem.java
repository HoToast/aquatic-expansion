package aquaticexpansion.item;

import aquaticexpansion.entity.projectile.HarpoonProjectile;

import net.minecraft.world.item.enchantment.Enchantment;

import net.minecraft.world.item.component.ChargedProjectiles;

import net.minecraft.world.entity.projectile.Projectile;

import net.minecraft.world.InteractionHand;

import net.minecraft.resources.ResourceKey;

import net.minecraft.core.component.DataComponents;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.living.LivingGetProjectileEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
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
        return Math.min(3, enchantmentLevel(crossbow, Enchantments.QUICK_CHARGE));
    }

    private static int enchantmentLevel(ItemStack stack, ResourceKey<Enchantment> key) {
        for (var entry : stack.getEnchantments().entrySet()) {
            if (entry.getKey().is(key)) return entry.getIntValue();
        }
        return 0;
    }

    @Override
    protected Projectile createProjectile(Level level, LivingEntity shooter, ItemStack weapon, ItemStack round, boolean critical) {
        var harpoon = new HarpoonProjectile(level, shooter.getEyePosition().add(0, -0.15, 0), round.copyWithCount(1));
        harpoon.prepareCrossbowShot(shooter, enchantmentLevel(weapon, Enchantments.PIERCING));
        if (round.has(DataComponents.INTANGIBLE_PROJECTILE)) {
            harpoon.pickup = HarpoonProjectile.Pickup.CREATIVE_ONLY;
        }
        return harpoon;
    }

    @Override
    public void performShooting(Level level, LivingEntity shooter, InteractionHand hand, ItemStack weapon,
                                float velocity, float inaccuracy, @Nullable LivingEntity target) {
        var charged = weapon.getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY);
        if (charged.getItems().stream().anyMatch(HARPOONS.negate())) {
            weapon.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(charged.getItems().stream().filter(HARPOONS).toList()));
        }
        super.performShooting(level, shooter, hand, weapon, velocity, inaccuracy, target);
    }

    @Nullable
    public static HarpoonVariant loadedVariant(ItemStack crossbow) {
        if (!isCharged(crossbow)) return null;
        // Vanilla puts the original round first and any Multishot copies after it.
        var ammunition = crossbow.getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY).getItems();
        if (ammunition.isEmpty()) return null;
        ItemStack round = ammunition.getFirst();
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
        int duration = CrossbowItem.getChargeDuration(stack, user);
        int elapsed = getUseDuration(stack, user) - remaining;
        int quickCharge = quickChargeLevel(stack);
        SoundEvent sound;
        if (elapsed == (duration + 4) / 5) {
            sound = switch (quickCharge) {
                case 1 -> SoundEvents.CROSSBOW_QUICK_CHARGE_1.value();
                case 2 -> SoundEvents.CROSSBOW_QUICK_CHARGE_2.value();
                case 3 -> SoundEvents.CROSSBOW_QUICK_CHARGE_3.value();
                default -> SoundEvents.CROSSBOW_LOADING_START.value();
            };
        } else if (quickCharge == 0 && elapsed == (duration + 1) / 2) {
            sound = SoundEvents.CROSSBOW_LOADING_MIDDLE.value();
        } else {
            return;
        }
        level.playSound(null, user.getX(), user.getY(), user.getZ(), sound, SoundSource.PLAYERS, 0.5F, 1.0F);
    }
}
