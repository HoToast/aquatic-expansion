package aquaticexpansion.block;

import aquaticexpansion.block.NavalMineBlock.Mode;
import aquaticexpansion.registry.ModBlockEntities;
import aquaticexpansion.registry.ModSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import static aquaticexpansion.block.NavalMineBlock.LIT;
import static aquaticexpansion.block.NavalMineBlock.MODE;

public final class NavalMineBlockEntity extends BlockEntity {
    private static final int MAX_RISE = 15;
    private static final int RISE_INTERVAL = 5;
    private static final int WARNING_DURATION = 20;
    private static final int FLASH_INTERVAL = 5;
    private static final int MOVE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private int riseRemaining;
    private int ticksUntilRise;
    private int warningRemaining;
    private long lastActiveTick = Long.MIN_VALUE;

    public NavalMineBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.NAVAL_MINE.get(), pos, state);
    }

    void beginRise(ServerLevel level) {
        riseRemaining = level.getRandom().nextInt(MAX_RISE) + 1;
        ticksUntilRise = RISE_INTERVAL;
        lastActiveTick = level.getGameTime();
        changeMode(level, Mode.RISING, false);
    }

    void updateAnchor(ServerLevel level) {
        Mode mode = getBlockState().getValue(MODE);
        if (NavalMineBlock.hasAnchor(level, worldPosition)) {
            if (mode != Mode.ANCHORED) {
                riseRemaining = 0;
                ticksUntilRise = 0;
                changeMode(level, Mode.ANCHORED, false);
            }
        } else if (mode == Mode.ANCHORED) {
            beginRise(level);
        }
    }

    void arm(ServerLevel level) {
        if (isRemoved() || getBlockState().getValue(MODE) == Mode.WARNING) {
            return;
        }
        riseRemaining = 0;
        ticksUntilRise = 0;
        warningRemaining = WARNING_DURATION;
        lastActiveTick = level.getGameTime();
        changeMode(level, Mode.WARNING, true);
        level.playSound(null, worldPosition, ModSoundEvents.NAVAL_MINE_WARNING.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    void tick(ServerLevel level) {
        // An impact or another mine can arm this mine before its ticker runs in the same tick.
        if (lastActiveTick == level.getGameTime()) {
            return;
        }
        lastActiveTick = level.getGameTime();
        switch (getBlockState().getValue(MODE)) {
            case RISING -> {
                if (riseRemaining == 0) {
                    changeMode(level, Mode.IDLE, false);
                } else if (--ticksUntilRise <= 0) {
                    rise(level);
                } else {
                    setChanged();
                }
            }
            case WARNING -> {
                if (--warningRemaining <= 0) {
                    if (level.setBlockAndUpdate(worldPosition, NavalMineBlock.containedWater(getBlockState()))) {
                        NavalMineBlast.explode(level, worldPosition);
                    }
                } else if (warningRemaining % FLASH_INTERVAL == 0) {
                    changeMode(level, Mode.WARNING, !getBlockState().getValue(LIT));
                } else {
                    setChanged();
                }
            }
            default -> { }
        }
    }

    private void rise(ServerLevel level) {
        BlockPos next = worldPosition.above();
        BlockState water = level.getBlockState(next);
        if (level.isOutsideBuildHeight(next) || !water.is(Blocks.WATER)) {
            stopRising(level);
            return;
        }

        int remaining = riseRemaining - 1;
        BlockState originWater = NavalMineBlock.containedWater(getBlockState());
        BlockState destination = NavalMineBlock.inWater(getBlockState(), water)
                .setValue(MODE, remaining > 0 ? Mode.RISING : Mode.IDLE);
        // Transfer state before notifying neighbors so there is only one completed move to observe.
        if (!level.setBlock(next, destination, MOVE_FLAGS)) {
            stopRising(level);
            return;
        }
        if (!(level.getBlockEntity(next) instanceof NavalMineBlockEntity moved)
                || !level.setBlock(worldPosition, originWater, MOVE_FLAGS)) {
            level.setBlockAndUpdate(next, water);
            stopRising(level);
            return;
        }
        moved.riseRemaining = remaining;
        moved.ticksUntilRise = remaining > 0 ? RISE_INTERVAL : 0;
        moved.lastActiveTick = lastActiveTick;
        moved.setChanged();
        level.updateNeighborsAt(worldPosition, Blocks.WATER);
        level.updateNeighborsAt(next, destination.getBlock());
    }

    private void stopRising(ServerLevel level) {
        riseRemaining = 0;
        ticksUntilRise = 0;
        changeMode(level, Mode.IDLE, false);
    }

    private void changeMode(ServerLevel level, Mode mode, boolean lit) {
        setChanged();
        BlockState state = getBlockState();
        level.setBlock(worldPosition, state.setValue(MODE, mode).setValue(LIT, lit), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("RiseRemaining", riseRemaining);
        tag.putInt("TicksUntilRise", ticksUntilRise);
        tag.putInt("WarningRemaining", warningRemaining);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        riseRemaining = Mth.clamp(tag.getInt("RiseRemaining"), 0, MAX_RISE);
        ticksUntilRise = Mth.clamp(tag.getInt("TicksUntilRise"), 0, RISE_INTERVAL);
        warningRemaining = Mth.clamp(tag.getInt("WarningRemaining"), 0, WARNING_DURATION);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
