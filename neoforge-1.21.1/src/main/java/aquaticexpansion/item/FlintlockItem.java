package aquaticexpansion.item;

import net.neoforged.neoforge.common.damagesource.DamageContainer;

import net.minecraft.resources.ResourceLocation;

import net.minecraft.core.Holder;

import net.neoforged.bus.api.ICancellableEvent;

import net.minecraft.world.item.component.CustomData;

import net.minecraft.core.component.DataComponents;

import net.minecraft.world.item.component.ItemAttributeModifiers;

import net.minecraft.world.entity.EquipmentSlotGroup;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.FlintlockClient;
import aquaticexpansion.effect.Paralysis;
import aquaticexpansion.entity.projectile.FlintlockCombat;
import aquaticexpansion.entity.projectile.FlintlockCombat.DrowningMode;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModSoundEvents;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.util.thread.EffectiveSide;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class FlintlockItem extends Item {
    public static final int RELOAD_TICKS = 60;
    public static final int RIFLE_RELOAD_TICKS = 80;
    public static final int REGENERATION_TICKS = 120;
    private static final int RIFLE_USE_TICKS = 72000;
    private static final float PISTOL_RELOAD_INTERRUPT_DAMAGE = 5.0F;
    private static final float RIFLE_RELOAD_INTERRUPT_DAMAGE = 3.0F;
    private static final ResourceLocation BAYONET_REACH = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "bayonet_reach");
    private static final String LOADED = "aquatic_expansion:loaded";
    private final FlintlockType type;

    public FlintlockItem(FlintlockType type) {
        super(properties(type));
        this.type = type;
    }

    public FlintlockType type() {
        return type;
    }

    public static boolean isLoaded(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBoolean(LOADED);
    }

    // Transient player data, never written to the held item or copied when upgrading it.
    public interface ReloadState {
        long aquaticExpansion$reloadStart();
        void aquaticExpansion$reloadStart(long tick);
    }

    public static boolean isReloading(LivingEntity entity) {
        ItemStack stack = entity.getUseItem();
        return entity instanceof ReloadState state && state.aquaticExpansion$reloadStart() >= 0
                && entity.isUsingItem() && stack.getItem() instanceof FlintlockItem gun
                && gun.type.ammo() > 0 && !isLoaded(stack)
                && entity.getItemInHand(entity.getUsedItemHand()) == stack;
    }

    public static int reloadProgress(LivingEntity entity) {
        // Aim -> reload can change the action without changing the synchronized active hand.
        if (!(entity instanceof ReloadState state) || state.aquaticExpansion$reloadStart() < 0) return 0;
        return (int) Math.max(0, entity.level().getGameTime() - state.aquaticExpansion$reloadStart());
    }

    public static boolean holdsRifle(LivingEntity entity) {
        return entity.getMainHandItem().getItem() instanceof FlintlockItem gun && gun.type.rifle();
    }

    private static boolean isUsingRifle(LivingEntity entity) {
        return holdsRifle(entity) && entity.isUsingItem() && entity.getUsedItemHand() == InteractionHand.MAIN_HAND
                && ItemStack.isSameItem(entity.getUseItem(), entity.getMainHandItem());
    }

    public static boolean isAiming(LivingEntity entity) {
        return isUsingRifle(entity) && !isReloading(entity) && !underwater(entity);
    }

    public int reloadTicks() {
        return type.rifle() ? RIFLE_RELOAD_TICKS : RELOAD_TICKS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!type.rifle() || player.isUsingItem()) return InteractionResultHolder.pass(stack);
        if (hand != InteractionHand.MAIN_HAND || underwater(player) || Paralysis.isActive(player)) {
            return InteractionResultHolder.fail(stack);
        }
        ((ReloadState) player).aquaticExpansion$reloadStart(-1);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    public static boolean toggleReload(Player player) {
        if (player.level().isClientSide || !player.isAlive() || player.isSpectator() || Paralysis.isActive(player)) return false;
        if (isReloading(player)) {
            player.stopUsingItem();
            return true;
        }
        if (player.isUsingItem() && !isAiming(player)) return false;
        boolean attempted = false;
        for (InteractionHand hand : InteractionHand.values()) {
            if (hand == InteractionHand.OFF_HAND && holdsRifle(player)) break;
            ItemStack stack = player.getItemInHand(hand);
            if (!(stack.getItem() instanceof FlintlockItem gun) || gun.type.ammo() == 0 || isLoaded(stack)
                    || gun.type.rifle() && hand != InteractionHand.MAIN_HAND) continue;
            attempted = true;
            if (underwater(player) || !player.getAbilities().instabuild && gun.ammoCount(player) < gun.type.ammo()) continue;
            if (player.isUsingItem()) player.stopUsingItem();
            player.startUsingItem(hand);
            if (player.getUseItem() != stack) return false;
            ((ReloadState) player).aquaticExpansion$reloadStart(player.level().getGameTime());
            return true;
        }
        if (attempted) failSound(player.level(), player);
        return false;
    }

    public static boolean fireSelected(Player player) {
        if (!(player.level() instanceof ServerLevel server) || player.isUsingItem() && !isAiming(player) || !player.isAlive()
                || player.isSpectator() || Paralysis.isActive(player)) {
            return false;
        }
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        boolean submerged = underwater(player);
        if (holdsRifle(player)) {
            if (tryFire(server, player, InteractionHand.MAIN_HAND, main, submerged)) return true;
            if (misfires(main, submerged)) failSound(server, player);
            return false;
        }
        if (tryFire(server, player, InteractionHand.MAIN_HAND, main, submerged)
                || tryFire(server, player, InteractionHand.OFF_HAND, off, submerged)) {
            return true;
        }
        if (misfires(main, submerged) || off.getItem() instanceof FlintlockItem gun && !gun.type.rifle() && misfires(off, submerged)) {
            failSound(server, player);
        }
        return false;
    }

    private static boolean tryFire(ServerLevel server, Player player, InteractionHand hand, ItemStack stack,
                                   boolean submerged) {
        return stack.getItem() instanceof FlintlockItem gun && !misfires(stack, submerged)
                && (!gun.type.rifle() || hand == InteractionHand.MAIN_HAND)
                && !player.getCooldowns().isOnCooldown(gun) && gun.fire(server, player, hand, stack);
    }

    private static boolean misfires(ItemStack stack, boolean submerged) {
        return stack.getItem() instanceof FlintlockItem gun && gun.type.ammo() > 0 && (submerged || !isLoaded(stack));
    }

    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity entity) {
        if (type != FlintlockType.BAYONET_RIFLE) return true;
        if (isUsingRifle(player)) player.stopUsingItem();
        return false;
    }

    private static Properties properties(FlintlockType type) {
        Properties properties = new Properties().stacksTo(1);
        if (type == FlintlockType.BAYONET_RIFLE) {
            properties.attributes(ItemAttributeModifiers.builder()
                    .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 5, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                    .add(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_ID, -3, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                    .add(Attributes.ENTITY_INTERACTION_RANGE, new AttributeModifier(BAYONET_REACH, 0.5, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                    .build());
        }
        return properties;
    }

    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return false;
    }

    private boolean fire(ServerLevel server, Player player, InteractionHand hand, ItemStack stack) {
        DrowningMode drowning = type == FlintlockType.BARNACLE ? DrowningMode.PER_PELLET : DrowningMode.NONE;
        Vec3 origin = type.rifle() ? player.getEyePosition() : muzzle(player, hand);
        if (!FlintlockCombat.fire(server, player, hand, origin, player.getLookAngle(), type,
                type.damage(), type.pellets(), drowning, UUID.randomUUID())) {
            return false;
        }
        if (type == FlintlockType.BARNACLE) {
            player.getCooldowns().addCooldown(this, REGENERATION_TICKS);
        } else {
            if (type.rifle() && player.isUsingItem()) player.stopUsingItem();
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(LOADED));
            player.getInventory().setChanged();
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        return true;
    }

    private static Vec3 muzzle(Player player, InteractionHand hand) {
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        Vec3 eye = player.getEyePosition();
        Vec3 side = Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F)
                .scale(arm == HumanoidArm.RIGHT ? 0.19 : -0.19);
        Vec3 muzzle = eye.add(side).add(0.0, -0.15, 0.0).add(player.getLookAngle().scale(0.35));
        var trace = new ClipContext(eye, muzzle, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
        return player.level().clip(trace).getType() == HitResult.Type.MISS ? muzzle : eye;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return type.rifle() ? RIFLE_USE_TICKS : type.ammo() > 0 ? RELOAD_TICKS : 0;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public boolean canContinueUsing(ItemStack oldStack, ItemStack newStack) {
        return oldStack == newStack || EffectiveSide.get().isClient() && ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (type.ammo() == 0 || !type.rifle() && isLoaded(stack)) {
            return;
        }
        if (underwater(entity)) {
            failSound(level, entity);
            entity.stopUsingItem();
            return;
        }
        if (!isReloading(entity)) {
            if (type.rifle()) entity.setSprinting(false);
            return;
        }
        int completion = type.rifle() ? RIFLE_USE_TICKS - reloadTicks() + 1 : 1;
        if (remaining == completion && !level.isClientSide && entity instanceof Player player && player.isAlive()) {
            if (!player.getAbilities().instabuild && !consumeAmmo(player, type.ammo())) {
                failSound(level, player);
                entity.stopUsingItem();
                return;
            }
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean(LOADED, true));
            player.getInventory().setChanged();
            // A held use key starts a fresh aim through vanilla input on the next tick.
            player.stopUsingItem();
        }
    }

    @Override
    public boolean useOnRelease(ItemStack stack) {
        // Completion and cancellation are handled explicitly, not by finishUsingItem.
        return type.ammo() > 0;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        // Stop before vanilla's extra use tick on release.
        entity.stopUsingItem();
    }

    private static boolean underwater(LivingEntity entity) {
        double eyeY = entity.getEyeY();
        BlockPos pos = BlockPos.containing(entity.getX(), eyeY, entity.getZ());
        var fluid = entity.level().getFluidState(pos);
        return fluid.is(FluidTags.WATER) && eyeY < pos.getY() + fluid.getHeight(entity.level(), pos);
    }

    private Item ammunition() {
        return type.rifle() ? ModItems.SLUG.get() : ModItems.GRAPESHOT.get();
    }

    private int ammoCount(Player player) {
        return player.getInventory().countItem(ammunition());
    }

    private boolean consumeAmmo(Player player, int required) {
        if (ammoCount(player) < required) {
            return false;
        }
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize() && required > 0; slot++) {
            ItemStack ammo = inventory.getItem(slot);
            if (ammo.is(ammunition())) {
                int consumed = Math.min(ammo.getCount(), required);
                ammo.shrink(consumed);
                required -= consumed;
            }
        }
        return true;
    }

    @SubscribeEvent
    public static void blockRifleOffhandInteraction(PlayerInteractEvent.RightClickBlock event) {
        blockRifleOffhandInteraction((PlayerInteractEvent) event);
    }

    @SubscribeEvent
    public static void blockRifleOffhandInteraction(PlayerInteractEvent.RightClickItem event) {
        blockRifleOffhandInteraction((PlayerInteractEvent) event);
    }

    @SubscribeEvent
    public static void blockRifleOffhandInteraction(PlayerInteractEvent.EntityInteract event) {
        blockRifleOffhandInteraction((PlayerInteractEvent) event);
    }

    @SubscribeEvent
    public static void blockRifleOffhandInteraction(PlayerInteractEvent.EntityInteractSpecific event) {
        blockRifleOffhandInteraction((PlayerInteractEvent) event);
    }

    private static void blockRifleOffhandInteraction(PlayerInteractEvent event) {
        if (event.getHand() == InteractionHand.OFF_HAND && event instanceof ICancellableEvent cancel && holdsRifle(event.getEntity())) {
            cancel.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void blockRifleOffhandUse(LivingEntityUseItemEvent.Start event) {
        var entity = event.getEntity();
        if (holdsRifle(entity) && event.getItem() == entity.getOffhandItem()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void clearFinishedReload(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide && !player.isUsingItem()
                && player instanceof ReloadState state && state.aquaticExpansion$reloadStart() >= 0) {
            state.aquaticExpansion$reloadStart(-1);
        }
    }

    @SubscribeEvent
    public static void interruptOffhandUseWhenEquippingRifle(PlayerTickEvent.Pre event) {
        Player player = event.getEntity();
        if (player.isUsingItem()
                && player.getUsedItemHand() == InteractionHand.OFF_HAND && holdsRifle(player)) {
            player.stopUsingItem();
        }
    }

    private static void failSound(Level level, LivingEntity entity) {
        if (!level.isClientSide) {
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                    ModSoundEvents.FLINTLOCK_MISFIRE.get(), SoundSource.PLAYERS, 0.9F, 1.0F);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEffectiveDamage(LivingDamageEvent.Post event) {
        if (event.getNewDamage() > 0.0F) {
            float postArmor = event.getNewDamage() + event.getReduction(DamageContainer.Reduction.ABSORPTION)
                    + event.getReduction(DamageContainer.Reduction.MOB_EFFECTS)
                    + event.getReduction(DamageContainer.Reduction.ENCHANTMENTS);
            interruptReloadOnDamage(event.getEntity(), postArmor);
        }
    }

    private static void interruptReloadOnDamage(LivingEntity player, float postArmorDamage) {
        if (!player.level().isClientSide && isReloading(player)
                && player.getUseItem().getItem() instanceof FlintlockItem gun) {
            float threshold = gun.type.rifle() ? RIFLE_RELOAD_INTERRUPT_DAMAGE : PISTOL_RELOAD_INTERRUPT_DAMAGE;
            if (postArmorDamage >= threshold) {
                player.stopUsingItem();
            }
        }
    }

    @SubscribeEvent
    public static void forbidAnvilCombination(AnvilUpdateEvent event) {
        if (event.getLeft().getItem() instanceof FlintlockItem && !event.getRight().isEmpty()) {
            event.setCanceled(true);
        }
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return false;
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return false;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(FlintlockClient.ITEM_EXTENSIONS);
    }
}
