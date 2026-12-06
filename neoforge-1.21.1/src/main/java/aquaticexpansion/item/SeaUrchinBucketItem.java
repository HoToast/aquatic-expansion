package aquaticexpansion.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.world.item.component.CustomData;
import aquaticexpansion.entity.fish.SeaUrchin;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;

public final class SeaUrchinBucketItem extends Item {
    public static final int CAPACITY = 8;
    private static final String CONTENTS = "SeaUrchins";
    private static final String TOOLTIP = "item.aquatic_expansion.sea_urchin_bucket.fill";
    private static final int STAGE_WATER = Block.UPDATE_KNOWN_SHAPE;
    private static final double RELEASE_RADIUS = 0.10;

    public SeaUrchinBucketItem(Properties properties) {
        super(properties);
    }

    public static int count(ItemStack stack) {
        return contents(stack).size();
    }

    public static float fillFraction(ItemStack stack) {
        return count(stack) / (float) CAPACITY;
    }

    private static ListTag contents(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.BUCKET_ENTITY_DATA, CustomData.EMPTY).copyTag();
        ListTag entries = tag.getList(CONTENTS, Tag.TAG_COMPOUND);
        return entries.size() <= CAPACITY ? entries : new ListTag();
    }

    @Override
    public ItemStack getDefaultInstance() {
        return filledWith(1);
    }

    public ItemStack filledWith(int occupants) {
        if (occupants < 1 || occupants > CAPACITY) {
            throw new IllegalArgumentException("Sea urchin bucket requires 1 to " + CAPACITY + " occupants");
        }
        var stack = new ItemStack(this);
        var entries = new ListTag();
        for (int i = 0; i < occupants; i++) {
            entries.add(new CompoundTag());
        }
        setContents(stack, entries);
        return stack;
    }

    public static ItemStack filledBucket(SeaUrchin urchin) {
        ItemStack stack = new ItemStack(ModItems.SEA_URCHIN_BUCKET.get());
        var entries = new ListTag();
        entries.add(snapshot(urchin));
        setContents(stack, entries);
        return stack;
    }

    private static void setContents(ItemStack stack, ListTag entries) {
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, stack, tag -> tag.put(CONTENTS, entries));
    }

    private static CompoundTag snapshot(SeaUrchin urchin) {
        var dataCarrier = new ItemStack(Items.WATER_BUCKET);
        urchin.saveToBucketTag(dataCarrier);
        CompoundTag saved = dataCarrier.getOrDefault(DataComponents.BUCKET_ENTITY_DATA, CustomData.EMPTY).copyTag();
        Component name = dataCarrier.get(DataComponents.CUSTOM_NAME);
        if (name != null) {
            var ops = urchin.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            ComponentSerialization.CODEC.encodeStart(ops, name).result()
                    .ifPresent(encoded -> saved.put("CustomName", encoded));
        }
        return saved;
    }

    public static InteractionResult capture(SeaUrchin urchin, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        boolean first = held.is(Items.WATER_BUCKET);
        int count = count(held);
        if (!urchin.isAlive() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (!first && (!held.is(ModItems.SEA_URCHIN_BUCKET.get()) || held.getCount() != 1
                || count < 1 || count >= CAPACITY)) {
            // Consume the entity interaction to keep a full bucket from pouring behind the target.
            return InteractionResult.sidedSuccess(urchin.level().isClientSide);
        }
        if (urchin.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }

        ItemStack filled = first ? filledBucket(urchin) : held.copy();
        if (!first) {
            ListTag entries = contents(filled);
            entries.add(snapshot(urchin));
            setContents(filled, entries);
        }
        if (first && held.getCount() > 1) {
            held.shrink(1);
            if (!player.getInventory().add(filled)) {
                player.drop(filled, false);
            }
        } else {
            player.setItemInHand(hand, filled);
        }
        urchin.level().playSound(null, urchin.blockPosition(), SoundEvents.BUCKET_FILL_FISH, SoundSource.PLAYERS,
                1.0F, 1.0F);
        urchin.discard();
        if (player instanceof ServerPlayer serverPlayer) {
            CriteriaTriggers.FILLED_BUCKET.trigger(serverPlayer, filled);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
        if (hit.getType() != HitResult.Type.BLOCK || stack.getCount() != 1 || count(stack) == 0
                || player.isSpectator()) {
            return InteractionResultHolder.fail(stack);
        }

        BlockPos center = hit.getBlockPos();
        if (!level.getFluidState(center).is(FluidTags.WATER)) {
            center = center.relative(hit.getDirection());
        }
        boolean existingWater = level.getFluidState(center).is(FluidTags.WATER);
        if (!level.mayInteract(player, hit.getBlockPos()) || !player.mayUseItemAt(center, hit.getDirection(), stack)
                || (!existingWater && (level.dimensionType().ultraWarm() || !canStageWater(level, center)))) {
            return InteractionResultHolder.fail(stack);
        }
        if (level instanceof ServerLevel server) {
            if (!releaseInWater(server, player, hand, center, existingWater ? null : hit.getDirection())) {
                return InteractionResultHolder.fail(stack);
            }
            return InteractionResultHolder.consume(player.getItemInHand(hand));
        }
        return InteractionResultHolder.success(stack);
    }

    boolean releaseInWater(ServerLevel level, Player player, InteractionHand hand, BlockPos center) {
        return releaseInWater(level, player, hand, center, null);
    }

    private boolean releaseInWater(ServerLevel level, Player player, InteractionHand hand, BlockPos center,
                                   @Nullable Direction placementFace) {
        ItemStack stack = player.getItemInHand(hand);
        ListTag entries = contents(stack);
        if (!stack.is(this) || stack.getCount() != 1 || entries.isEmpty() || player.isSpectator()
                || !level.hasChunkAt(center) || !level.getWorldBorder().isWithinBounds(center)
                || !level.mayInteract(player, center)) {
            return false;
        }
        boolean placeWater = placementFace != null;
        if (placeWater ? !canStageWater(level, center) : !level.getFluidState(center).is(FluidTags.WATER)) {
            return false;
        }

        List<SeaUrchin> prepared = new ArrayList<>(entries.size());
        Vec3 feet = Vec3.atBottomCenterOf(center);
        double radius = entries.size() > 1 ? RELEASE_RADIUS : 0.0;
        // Plan the whole group before adding any entities so they can share the target water block.
        for (int i = 0; i < entries.size(); i++) {
            SeaUrchin urchin = ModEntityTypes.SEA_URCHIN.get().create(level);
            if (urchin == null) {
                return false;
            }
            CompoundTag saved = entries.getCompound(i);
            urchin.loadFromBucketTag(saved);
            if (!urchin.isAlive()) {
                return false;
            }
            if (saved.contains("CustomName")) {
                var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
                ComponentSerialization.CODEC.parse(ops, saved.get("CustomName")).result().ifPresent(urchin::setCustomName);
            }
            double angle = i * (2.0 * Math.PI / entries.size());
            urchin.moveTo(feet.x + Math.cos(angle) * radius, feet.y, feet.z + Math.sin(angle) * radius,
                    player.getYRot(), 0.0F);
            urchin.setFromBucket(true);
            var bounds = urchin.getBoundingBox();
            if (!level.noCollision(urchin, bounds)
                    || !level.getEntitiesOfClass(LivingEntity.class, bounds,
                            other -> other.isAlive() && !other.isSpectator()).isEmpty()) {
                return false;
            }
            prepared.add(urchin);
        }

        BlockSnapshot waterPlacement = null;
        if (placeWater) {
            waterPlacement = BlockSnapshot.create(level.dimension(), level, center, STAGE_WATER);
            var source = Fluids.WATER.getSource(false).createLegacyBlock();
            if (!level.setBlock(center, source, STAGE_WATER)) {
                return false;
            }
            if (EventHooks.onBlockPlace(player, waterPlacement, placementFace)
                    || player.getItemInHand(hand) != stack || !level.getBlockState(center).equals(source)) {
                rollbackRelease(level, waterPlacement, prepared);
                return false;
            }
        }

        for (SeaUrchin urchin : prepared) {
            if (!level.addFreshEntity(urchin) || !urchin.isAlive()) {
                rollbackRelease(level, waterPlacement, prepared);
                return false;
            }
        }
        var fluid = level.getFluidState(center);
        if (player.getItemInHand(hand) != stack || !fluid.is(FluidTags.WATER) || (placeWater && !fluid.isSource())
                || prepared.stream().anyMatch(urchin -> !urchin.isAlive() || !urchin.blockPosition().equals(center))) {
            rollbackRelease(level, waterPlacement, prepared);
            return false;
        }
        if (!player.getAbilities().instabuild) {
            player.setItemInHand(hand, new ItemStack(Items.BUCKET));
        }
        if (waterPlacement != null) {
            var water = level.getBlockState(center);
            level.sendBlockUpdated(center, waterPlacement.getState(), water, Block.UPDATE_CLIENTS);
            level.updateNeighborsAt(center, water.getBlock());
            level.gameEvent(player, GameEvent.FLUID_PLACE, center);
        }
        level.playSound(null, center, SoundEvents.BUCKET_EMPTY_FISH, SoundSource.PLAYERS, 1.0F, 1.0F);
        level.gameEvent(player, GameEvent.ENTITY_PLACE, center);
        return true;
    }

    private static boolean canStageWater(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getFluidState().isEmpty() && state.canBeReplaced(Fluids.WATER) && !state.hasBlockEntity()
                && state.getCollisionShape(level, pos).isEmpty();
    }

    private static void rollbackRelease(ServerLevel level, @Nullable BlockSnapshot waterPlacement,
                                        List<SeaUrchin> prepared) {
        prepared.forEach(SeaUrchin::discard);
        if (waterPlacement != null) {
            level.setBlock(waterPlacement.getPos(), waterPlacement.getState(), STAGE_WATER);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flags) {
        tooltip.add(Component.translatable(TOOLTIP, count(stack), CAPACITY));
    }
}
