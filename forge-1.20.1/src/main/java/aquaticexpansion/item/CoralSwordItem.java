package aquaticexpansion.item;

import aquaticexpansion.entity.projectile.CoralBubbleProjectile;
import aquaticexpansion.entity.projectile.CoralWater;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.fml.util.thread.EffectiveSide;

public final class CoralSwordItem extends SwordItem {
    public static final int CHARGE_TICKS = 20;
    public static final int COOLDOWN_TICKS = 30;
    private final boolean cursed;
    private final float damageModifier;
    private final Multimap<Attribute, AttributeModifier> modifiers;

    public CoralSwordItem(boolean cursed) {
        super(Tiers.IRON, 0, -2.0F, new Properties().durability(cursed ? 567 : 232));
        this.cursed = cursed;
        damageModifier = cursed ? 6.0F : 4.5F;
        modifiers = ImmutableMultimap.of(
                Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_UUID, "Weapon modifier",
                        damageModifier, AttributeModifier.Operation.ADDITION),
                Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_UUID, "Weapon modifier",
                        -2.0, AttributeModifier.Operation.ADDITION));
    }

    public float baseMeleeDamage() {
        return damageModifier + 1.0F;
    }

    @Override
    public float getDamage() {
        return damageModifier;
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        return slot == EquipmentSlot.MAINHAND ? modifiers : super.getDefaultAttributeModifiers(slot);
    }

    @Override
    public boolean canPerformAction(ItemStack stack, ToolAction action) {
        return action != ToolActions.SWORD_SWEEP && super.canPerformAction(stack, action);
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment enchantment) {
        return enchantment != Enchantments.SWEEPING_EDGE && super.canApplyAtEnchantingTable(stack, enchantment);
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return EnchantmentHelper.getEnchantments(book).getOrDefault(Enchantments.SWEEPING_EDGE, 0) == 0
                && super.isBookEnchantable(stack, book);
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack ingredient) {
        // Identical swords use the vanilla equipment-merge branch.
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flags) {
        super.appendHoverText(stack, level, lines, flags);
        if (cursed) {
            lines.add(Component.translatable("tooltip.aquatic_expansion.coral_sword.bubble_column"));
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!cursed || player.isUsingItem() || !canCharge(level, player)) {
            return InteractionResultHolder.pass(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return cursed ? 72_000 : 0;
    }

    @Override
    public boolean canContinueUsing(ItemStack oldStack, ItemStack newStack) {
        return oldStack == newStack || EffectiveSide.get().isClient() && ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (user instanceof Player player && !canCharge(level, player)) player.stopUsingItem();
    }

    private boolean canCharge(Level level, Player player) {
        return player.isAlive() && !player.isSpectator() && !player.getCooldowns().isOnCooldown(this)
                && CoralWater.isWet(level, player.getEyePosition());
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (!cursed || !(level instanceof ServerLevel server) || !(user instanceof Player player)
                || getUseDuration(stack) - remaining < CHARGE_TICKS || !player.isUsingItem()
                || !canCharge(level, player)) {
            return;
        }
        InteractionHand hand = player.getUsedItemHand();
        if (player.getItemInHand(hand) != stack) return;
        var shot = new CoralBubbleProjectile(server, player, hand);
        if (server.addFreshEntity(shot)) {
            stack.hurtAndBreak(1, player, wearer -> wearer.broadcastBreakEvent(hand));
            player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
            server.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE, SoundSource.PLAYERS, 0.75F, 1.15F);
        }
    }
}
