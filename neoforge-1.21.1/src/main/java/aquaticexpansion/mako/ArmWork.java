package aquaticexpansion.mako;

import aquaticexpansion.advancement.OceanAdvancements;
import aquaticexpansion.mako.MakoModule.Arm.Context;
import aquaticexpansion.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

/** One crack progress per chassis. Independent drills never advance the same block twice in a tick. */
final class ArmWork {
    private BlockPos pos;
    private BlockState state;
    private int ticks, lastStage;
    private long worked = Long.MIN_VALUE;

    static boolean interact(Context c, ArmAim aim) {
        if (!aim.direct()) return false;
        var p = c.pilot();
        var level = p.serverLevel();
        var hand = InteractionHand.MAIN_HAND;
        return ArmHands.with(p, ItemStack.EMPTY, () -> {
            if (aim.hit() instanceof BlockHitResult block) {
                var at = block.getBlockPos();
                if (!level.mayInteract(p, at) || !level.getWorldBorder().isWithinBounds(at)) return false;
                return p.gameMode.useItemOn(p, level, ItemStack.EMPTY, hand, block).consumesAction() && !ArmHands.denied();
            }
            if (!(aim.hit() instanceof EntityHitResult e)) return false;
            var entity = e.getEntity();
            if (!level.getWorldBorder().isWithinBounds(entity.blockPosition()) || !level.mayInteract(p, entity.blockPosition())) return false;
            Vec3 local = e.getLocation().subtract(entity.position());
            var hook = net.neoforged.neoforge.common.CommonHooks.onInteractEntityAt(p, entity, local, hand);
            if (hook != null) return false;
            var result = entity.interactAt(p, local, hand);
            if (result == InteractionResult.PASS) result = p.interactOn(entity, hand);
            return result.consumesAction() && !ArmHands.denied();
        });
    }

    void clear(MakoEntity m) {
        if (pos != null) m.level().destroyBlockProgress(m.getId(), pos, -1);
        pos = null;
        state = null;
        ticks = 0;
        lastStage = -1;
    }

    void endTick(MakoEntity m, long now) {
        if (pos != null && worked != now) clear(m);
    }

    static ItemStack tool(BlockState state) {
        if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) return new ItemStack(ModItems.SEA_PLATINUM_PICKAXE.get());
        if (state.is(BlockTags.MINEABLE_WITH_AXE)) return new ItemStack(ModItems.SEA_PLATINUM_AXE.get());
        return ItemStack.EMPTY;
    }

    static float speed(BlockState state) {
        if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) return new ItemStack(Items.DIAMOND_PICKAXE).getDestroySpeed(state);
        if (state.is(BlockTags.MINEABLE_WITH_AXE)) return new ItemStack(Items.DIAMOND_AXE).getDestroySpeed(state);
        return 1;
    }

    void drill(Context c, ArmAim aim, boolean pulse, long now) {
        if (!aim.direct()) return;
        var p = c.pilot();
        if (aim.hit() instanceof EntityHitResult e) {
            if (pulse && e.getEntity() instanceof LivingEntity target && ArmCombat.hit(p, p, target, ArmCombat.DRILL, 2, 0))
                ArmCombat.sound(c, SoundEvents.PLAYER_ATTACK_STRONG, .38F, 1.2F);
            return;
        }
        if (worked == now || !(aim.hit() instanceof BlockHitResult block)) return;
        worked = now;
        var level = p.serverLevel();
        var at = block.getBlockPos();
        var current = level.getBlockState(at);
        if (!at.equals(pos) || current != state) clear(c.chassis());
        float hardness = current.getDestroySpeed(level, at);
        var tool = tool(current);
        if (current.isAir() || hardness < 0 || !level.mayInteract(p, at) || !level.getWorldBorder().isWithinBounds(at)
                || current.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(current)) {
            clear(c.chassis());
            return;
        }
        ArmHands.with(p, tool, () -> {
            if (p.blockActionRestricted(level, at, p.gameMode.getGameModeForPlayer())) {
                clear(c.chassis());
                return false;
            }
            if (pos == null) {
                var event = net.neoforged.neoforge.common.CommonHooks.onLeftClickBlock(p, at, block.getDirection(), ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
                if (event.isCanceled() || event.getUseBlock().name().equals("DENY") || event.getUseItem().name().equals("DENY")) return false;
                pos = at;
                state = current;
            }
            float fraction = ++ticks * speed(current) / (30 * hardness);
            if (fraction >= 1) {
                clear(c.chassis());
                // Re-enters Forge/NeoForge's break event, harvest checks, XP and standard world drops.
                if (level.getBlockState(at) == current && p.gameMode.destroyBlock(at) && level.getBlockState(at) != current) {
                    level.levelEvent(2001, at, net.minecraft.world.level.block.Block.getId(current));
                    if (c.chassis().pilot() == p) OceanAdvancements.makoDrilled(p, current);
                }
            } else {
                int stage = (int)(fraction * 10);
                if (stage != lastStage) level.destroyBlockProgress(c.chassis().getId(), at, lastStage = stage);
                if (ticks % 4 == 1) {
                    var material = current.getSoundType(level, at, p);
                    level.playSound(null, at, material.getHitSound(), SoundSource.BLOCKS, .35F, .8F);
                }
            }
            return true;
        });
    }
}
