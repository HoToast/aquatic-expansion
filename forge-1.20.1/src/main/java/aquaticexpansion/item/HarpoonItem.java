package aquaticexpansion.item;

import aquaticexpansion.client.renderer.HarpoonItemRenderer;
import aquaticexpansion.entity.projectile.HarpoonProjectile;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModSoundEvents;
import java.util.function.Consumer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.core.BlockSource;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

public final class HarpoonItem extends Item {
    private static final int COOLDOWN_TICKS = 24;
    private final HarpoonVariant variant;

    public HarpoonItem(HarpoonVariant variant) {
        super(new Properties().stacksTo(16));
        this.variant = variant;
    }

    public HarpoonVariant variant() {
        return variant;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return HarpoonItemRenderer.instance();
            }
        });
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // A harpoon in the main hand is ammunition for the crossbow being used in the offhand.
        if (hand == InteractionHand.MAIN_HAND && player.getOffhandItem().getItem() instanceof HarpoonCrossbowItem) {
            return InteractionResultHolder.pass(stack);
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide) {
            HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
            double side = arm == HumanoidArm.RIGHT ? 0.18 : -0.18;
            Vec3 handOffset = Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F).scale(side);
            HarpoonProjectile projectile = new HarpoonProjectile(level,
                    player.getEyePosition().add(handOffset).add(0.0, -0.1, 0.0), stack);
            projectile.launchFromPlayer(player);
            // Preserve the motion inherited from vanilla shootFromRotation.
            Vec3 movement = player.getDeltaMovement();
            projectile.setDeltaMovement(projectile.getDeltaMovement()
                    .add(movement.x, player.onGround() ? 0.0 : movement.y, movement.z));
            if (!level.addFreshEntity(projectile)) {
                return InteractionResultHolder.fail(stack);
            }

            level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSoundEvents.HARPOON_THROW.get(),
                    SoundSource.PLAYERS, 1.0F, 1.0F);
            player.awardStat(Stats.ITEM_USED.get(this));
            for (HarpoonVariant material : HarpoonVariant.values()) {
                player.getCooldowns().addCooldown(ModItems.harpoon(material), COOLDOWN_TICKS);
            }
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    public static void registerDispenserBehaviors() {
        var behavior = new DefaultDispenseItemBehavior() {
            @Override
            protected ItemStack execute(BlockSource source, ItemStack stack) {
                Direction facing = source.getBlockState().getValue(DispenserBlock.FACING);
                Position nozzle = DispenserBlock.getDispensePosition(source);
                HarpoonProjectile projectile = new HarpoonProjectile(source.getLevel(),
                        new Vec3(nozzle.x(), nozzle.y(), nozzle.z()), stack);
                projectile.pickup = AbstractArrow.Pickup.ALLOWED;
                projectile.launch(new Vec3(facing.getStepX(), facing.getStepY() + 0.1, facing.getStepZ()));
                if (source.getLevel().addFreshEntity(projectile)) {
                    stack.shrink(1);
                    source.getLevel().playSound(null, source.getPos(), ModSoundEvents.HARPOON_THROW.get(),
                            SoundSource.BLOCKS, 1.0F, 1.0F);
                }
                return stack;
            }

            @Override
            protected void playSound(BlockSource source) {
                // The throw sound is played when the projectile is added.
            }
        };
        for (HarpoonVariant material : HarpoonVariant.values()) {
            DispenserBlock.registerBehavior(ModItems.harpoon(material), behavior);
        }
    }
}
