package aquaticexpansion.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;

import aquaticexpansion.entity.fish.AbstractBreedableMarineFish;
import java.util.List;
import java.util.function.Supplier;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.TooltipFlag;

import net.minecraft.world.level.material.Fluids;

public final class ReefFishBucketItem extends MobBucketItem {
    private final List<String> variants;

    public ReefFishBucketItem(Supplier<? extends EntityType<? extends AbstractBreedableMarineFish>> type,
                              List<String> variants, Properties properties) {
        super(type.get(), Fluids.WATER, SoundEvents.BUCKET_EMPTY_FISH, properties);
        this.variants = variants;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        String variant = AbstractBreedableMarineFish.getStoredVariant(stack.getOrDefault(DataComponents.BUCKET_ENTITY_DATA, CustomData.EMPTY).copyTag(), variants);
        if (variant != null) {
            tooltip.add(Component.translatable(getDescriptionId() + ".variant." + variant)
                    .withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY));
        }
    }
}

