package aquaticexpansion.mako;

import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.gameevent.GameEvent;

public final class ChassisItem extends Item {
    private static final String STATE = "MakoHull";

    public ChassisItem() { super(new Properties().stacksTo(1)); }

    static ItemStack pack(MakoEntity chassis, boolean destroyed) {
        ItemStack result = new ItemStack(ModItems.MAKO_CHASSIS.get());
        var tag = new CompoundTag();
        tag.putFloat("HP", destroyed ? 1 : chassis.hp());
        chassis.bay().writeMeters(tag);
        CustomData.update(DataComponents.CUSTOM_DATA, result, data -> data.put(STATE, tag));
        return result;
    }

    static CompoundTag state(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(STATE);
    }

    static float hp(CompoundTag tag) {
        float hp = tag.getFloat("HP");
        return tag.contains("HP") && Float.isFinite(hp) ? Mth.clamp(hp, .01F, MakoEntity.MAX_HP) : MakoEntity.MAX_HP;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.literal(Mth.ceil(hp(state(stack))) + " / 120 HP"));
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        var level = ctx.getLevel();
        var player = ctx.getPlayer();
        var stack = ctx.getItemInHand();
        var pos = ctx.getClickedPos().relative(ctx.getClickedFace());
        if (player == null || stack.isEmpty() || !player.mayUseItemAt(pos, ctx.getClickedFace(), stack)) return InteractionResult.FAIL;
        var chassis = new MakoEntity(ModEntityTypes.MAKO.get(), level);
        chassis.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, player.getYRot(), 0);
        var box = chassis.getBoundingBox();
        if (box.minY < level.getMinBuildHeight() || box.maxY > level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(box) || !level.noCollision(chassis, box)
                || !level.getEntities(chassis, box, entity -> entity.isAlive() && !entity.isSpectator()
                        && entity.isPickable()).isEmpty()) return InteractionResult.FAIL;
        if (level instanceof ServerLevel server) {
            chassis.unpack(state(stack));
            if (!server.addFreshEntity(chassis)) return InteractionResult.FAIL;
            if (!player.getAbilities().instabuild) stack.shrink(1);
            level.gameEvent(player, GameEvent.ENTITY_PLACE, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
