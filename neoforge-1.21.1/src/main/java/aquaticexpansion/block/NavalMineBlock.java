package aquaticexpansion.block;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModBlockEntities;
import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class NavalMineBlock extends BaseEntityBlock implements LiquidBlockContainer {
    public static final MapCodec<NavalMineBlock> CODEC = simpleCodec(NavalMineBlock::new);
    public static final EnumProperty<Mode> MODE = EnumProperty.create("mode", Mode.class);
    public static final BooleanProperty LIT = BooleanProperty.create("warning");
    private static final IntegerProperty WATER_LEVEL = LiquidBlock.LEVEL;
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(2, 4.5, 2, 14, 12, 14), Block.box(3.5, 2.5, 3.5, 12.5, 14.25, 12.5),
            Block.box(5.75, 0.125, 6.5, 10.25, 3, 9.5), Block.box(6.25, 14, 6.25, 9.75, 15.875, 9.75));
    private static final List<AABB> CONTACT_BOXES = SHAPE.toAabbs();
    private static final float MIN_TRIGGER_HEALTH = 60.0F;

    public NavalMineBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(MODE, Mode.IDLE).setValue(LIT, false).setValue(WATER_LEVEL, 0));
    }

    @Override
    protected MapCodec<NavalMineBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(MODE, LIT, WATER_LEVEL);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState water = level.getBlockState(pos);
        if (!water.is(Blocks.WATER)) {
            return null;
        }
        return inWater(defaultBlockState(), water).setValue(MODE, hasAnchor(level, pos) ? Mode.ANCHORED : Mode.RISING);
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return containedWater(state).getFluidState();
    }

    static BlockState containedWater(BlockState mine) {
        return Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, mine.getValue(WATER_LEVEL));
    }

    static BlockState inWater(BlockState mine, BlockState water) {
        return mine.setValue(WATER_LEVEL, water.getValue(LiquidBlock.LEVEL));
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean movedByPiston) {
        super.onPlace(state, level, pos, previous, movedByPiston);
        if (level instanceof ServerLevel server && !previous.is(this) && !state.getFluidState().isSource()) {
            // A pending tick from the free-flowing water can replace its block. This water is now contained.
            server.getFluidTicks().clearArea(new BoundingBox(pos));
        }
    }

    @Override
    public boolean canPlaceLiquid(@Nullable Player player, BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
        return false;
    }

    @Override
    public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluid) {
        return false;
    }

    static boolean hasAnchor(BlockGetter level, BlockPos pos) {
        BlockState below = level.getBlockState(pos.below());
        return below.is(Blocks.CHAIN) && below.getValue(ChainBlock.AXIS) == Direction.Axis.Y;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel server && state.getValue(MODE) == Mode.RISING
                && server.getBlockEntity(pos) instanceof NavalMineBlockEntity mine) {
            mine.beginRise(server);
        }
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos fromPos,
                                boolean movedByPiston) {
        if (level instanceof ServerLevel server && fromPos.equals(pos.below()) && state.getValue(MODE) != Mode.WARNING
                && server.getBlockEntity(pos) instanceof NavalMineBlockEntity mine) {
            mine.updateAnchor(server);
        }
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level instanceof ServerLevel server && state.getValue(MODE) != Mode.WARNING && entity.isAlive()
                && !entity.isSpectator() && canTrigger(entity)) {
            AABB contact = entity.getBoundingBox().move(-pos.getX(), -pos.getY(), -pos.getZ()).inflate(1.0E-4);
            if (CONTACT_BOXES.stream().anyMatch(contact::intersects)) {
                trigger(server, pos);
            }
        }
    }

    private static boolean canTrigger(Entity entity) {
        return entity instanceof LivingEntity living ? living.getMaxHealth() >= MIN_TRIGGER_HEALTH
                : entity instanceof NavalMineTrigger trigger && trigger.canTriggerNavalMine();
    }

    @Override
    public void onProjectileHit(Level level, BlockState state, BlockHitResult hit, Projectile projectile) {
        if (level instanceof ServerLevel server) {
            trigger(server, hit.getBlockPos());
        }
    }

    static void trigger(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof NavalMineBlockEntity mine) {
            mine.arm(level);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        BlockState state = event.getState();
        if (!(state.getBlock() instanceof NavalMineBlock) || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Player player = event.getPlayer();
        if (state.getValue(MODE) == Mode.WARNING) {
            event.setCanceled(true);
        } else if (!player.isCreative() && !canRecover(player, state)) {
            event.setCanceled(true);
            trigger(level, event.getPos());
        }
    }

    private static boolean canRecover(Player player, BlockState state) {
        return player.hasCorrectToolForDrops(state)
                && EnchantmentHelper.getItemEnchantmentLevel(player.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                        .getHolderOrThrow(Enchantments.SILK_TOUCH), player.getMainHandItem()) > 0;
    }

    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                       boolean canHarvest, FluidState fluid) {
        if (level.isClientSide && (state.getValue(MODE) == Mode.WARNING
                || !player.isCreative() && !canRecover(player, state))) {
            return false;
        }
        return level.setBlock(pos, containedWater(state), level.isClientSide ? UPDATE_ALL_IMMEDIATE : UPDATE_ALL);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new NavalMineBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        Mode mode = state.getValue(MODE);
        return level instanceof ServerLevel server && (mode == Mode.RISING || mode == Mode.WARNING)
                ? createTickerHelper(type, ModBlockEntities.NAVAL_MINE.get(),
                        (world, pos, current, mine) -> mine.tick(server))
                : null;
    }

    public enum Mode implements StringRepresentable {
        IDLE("idle"), ANCHORED("anchored"), RISING("rising"), WARNING("warning");

        private final String name;

        Mode(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }
}
